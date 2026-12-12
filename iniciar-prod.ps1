[CmdletBinding(DefaultParameterSetName = 'Normal')]
param(
    [Parameter(ParameterSetName = 'Normal')]
    [switch]$Biblioteca,
    [Parameter(ParameterSetName = 'Carga')]
    [switch]$Aprovisionar,
    [Parameter(ParameterSetName = 'Consulta')]
    [switch]$VerificarCarga,
    [Parameter(ParameterSetName = 'Carga')]
    [Parameter(ParameterSetName = 'Consulta')]
    [string]$RutaPsql,
    [string]$Certificado = $env:MISIONIA_PG_CERTIFICADO
)

$ErrorActionPreference = 'Stop'

if ($Aprovisionar) {
    Write-Host 'Modo aprovisionamiento: comprobando el puerto 8081, el certificado y psql.'
}

$puerto = 8081
$puertoDb = 5432
$base = 'postgres'
$esquema = 'misionia'
$perfil = if ($Aprovisionar) { 'prod,aprovisionar-prod' } elseif ($Biblioteca) { 'prod,biblioteca' } else { 'prod' }
$pooler = $env:MISIONIA_PG_POOLER
$usuario = $env:MISIONIA_PG_USUARIO
$mongoHost = $env:MISIONIA_ATLAS_HOST
$mongoUsuario = $env:MISIONIA_ATLAS_USUARIO
$maven = Join-Path $PSScriptRoot 'mvnw.cmd'

if ([uri]::CheckHostName($pooler) -ne [UriHostNameType]::Dns -or $usuario -notmatch '^[a-zA-Z0-9._-]+$') {
    throw 'Configura MISIONIA_PG_POOLER y MISIONIA_PG_USUARIO con los datos del usuario de aplicación de Supabase.'
}
if ($Biblioteca -and ([uri]::CheckHostName($mongoHost) -ne [UriHostNameType]::Dns -or
        [string]::IsNullOrWhiteSpace($mongoUsuario))) {
    throw 'Configura MISIONIA_ATLAS_HOST y MISIONIA_ATLAS_USUARIO para la Biblioteca.'
}
if ([string]::IsNullOrWhiteSpace($certificado) -or -not (Test-Path -LiteralPath $certificado -PathType Leaf)) {
    throw 'Indica un certificado CA existente mediante -Certificado o MISIONIA_PG_CERTIFICADO.'
}
$certificado = (Resolve-Path -LiteralPath $certificado).ProviderPath
if (-not (Test-Path -LiteralPath $maven -PathType Leaf)) {
    throw 'No se encontró mvnw.cmd en la raíz de EVA 3.'
}
$escuchas = [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()
if (-not $VerificarCarga -and $escuchas.Port -contains $puerto) {
    throw "El puerto $puerto está ocupado. Identifica la instancia antes de continuar."
}

$ca = [Uri]::EscapeDataString($certificado)
$jdbc = "jdbc:postgresql://$($pooler):$puertoDb/${base}?sslmode=verify-full&sslrootcert=$ca&currentSchema=$esquema"
$inicio = New-Object System.Diagnostics.ProcessStartInfo
$inicio.FileName = Join-Path ([Environment]::SystemDirectory) 'cmd.exe'
$inicio.WorkingDirectory = $PSScriptRoot
$inicio.UseShellExecute = $false
$inicio.RedirectStandardOutput = $true
$inicio.Arguments = '/d /c mvnw.cmd -e -Dspring-boot.run.profiles={0} "-Dspring-boot.run.jvmArguments=-Dspring.devtools.restart.enabled=false" "-Dspring-boot.run.arguments=--server.address=127.0.0.1 --server.port=8081 --spring.jpa.hibernate.ddl-auto=validate --spring.sql.init.mode=never --spring.h2.console.enabled=false" spring-boot:run 2>&1' -f $perfil

# Las variables se entregan al proceso hijo sin modificar el entorno de PowerShell.
$entorno = $inicio.EnvironmentVariables
foreach ($variable in @('SPRING_APPLICATION_JSON', 'SPRING_PROFILES_ACTIVE', 'SPRING_PROFILES_INCLUDE',
        'MISIONIA_DOCENTE_CORREO', 'MISIONIA_DOCENTE_CLAVE', 'MISIONIA_MONGO_PROD_URI')) {
    $entorno.Remove($variable)
}
$entorno['SPRING_DATASOURCE_URL'] = $jdbc
$entorno['SPRING_DATASOURCE_USERNAME'] = $usuario

if ($Aprovisionar -or $VerificarCarga) {
    if (-not $RutaPsql) {
        $comandoPsql = Get-Command psql.exe -CommandType Application -ErrorAction SilentlyContinue
        if (-not $comandoPsql) { throw 'Indica la ruta de psql.exe con -RutaPsql.' }
        $RutaPsql = $comandoPsql.Source
    }
    $RutaPsql = (Resolve-Path -LiteralPath $RutaPsql).Path
    if ([IO.Path]::GetFileName($RutaPsql) -ine 'psql.exe' -or
            -not (Test-Path -LiteralPath $RutaPsql -PathType Leaf)) {
        throw 'La ruta debe apuntar al ejecutable psql.exe.'
    }
}

function Consultar-Recuentos([string]$claveDb) {
    $consulta = "SELECT (SELECT count(*) FROM $esquema.desafio), (SELECT count(*) FROM $esquema.desafio WHERE activo AND publicado_diagnostico), (SELECT count(*) FROM $esquema.actividad_fortalecimiento WHERE activo), (SELECT count(*) FROM $esquema.actividad_fortalecimiento WHERE NOT activo), (SELECT count(*) FROM $esquema.usuario WHERE rol = 'DOCENTE');"
    $cliente = New-Object Diagnostics.ProcessStartInfo
    $cliente.FileName = $RutaPsql
    $cliente.Arguments = '-X -w -A -t -v ON_ERROR_STOP=1 -c "' + $consulta + '"'
    $cliente.UseShellExecute = $false
    $cliente.RedirectStandardOutput = $true
    $cliente.RedirectStandardError = $true
    $variables = $cliente.EnvironmentVariables
    $variables.Remove('PGSERVICE')
    $variables.Remove('PGSERVICEFILE')
    $variables.Remove('PGOPTIONS')
    $variables['PGHOST'] = $pooler
    $variables['PGPORT'] = [string]$puertoDb
    $variables['PGDATABASE'] = $base
    $variables['PGUSER'] = $usuario
    $variables['PGSSLMODE'] = 'verify-full'
    $variables['PGSSLROOTCERT'] = $certificado
    $variables['PGCONNECT_TIMEOUT'] = '10'
    $variables['PGPASSWORD'] = $claveDb

    $consultaProceso = $null
    try {
        $consultaProceso = [Diagnostics.Process]::Start($cliente)
        $variables.Remove('PGPASSWORD')
        $errores = $consultaProceso.StandardError.ReadToEndAsync()
        $salida = $consultaProceso.StandardOutput.ReadToEnd().Trim()
        $consultaProceso.WaitForExit()
        if ($consultaProceso.ExitCode -ne 0 -or $salida -notmatch '^\d+\|\d+\|\d+\|\d+\|\d+$') {
            $detalle = $errores.GetAwaiter().GetResult().Trim().Replace($claveDb, '[oculto]').Replace($usuario, '[usuario oculto]')
            throw "Falló la consulta de recuentos con psql. $detalle"
        }
        return $salida
    } finally {
        $variables.Remove('PGPASSWORD')
        if ($consultaProceso) { $consultaProceso.Dispose() }
    }
}

function Codificar-ComponenteMongo([string]$valor) {
    $codificado = [Uri]::EscapeDataString($valor)
    return [regex]::Replace($codificado, "[!'()*]", {
        param($caracter)
        '%{0:X2}' -f [int][char]$caracter.Value
    })
}

function Ocultar-Datos([string]$texto) {
    $texto = $texto -replace '\x1B\[[0-?]*[ -/]*[@-~]', ''
    foreach ($valor in @($clave, $claveDocente, $usuario, $correo, $pooler, $certificado, $jdbc, $mongoUri, $mongoUsuario, $mongoClave, $mongoUsuarioCodificado, $mongoClaveCodificada, $mongoHost)) {
        if ($valor) {
            $texto = $texto.Replace($valor, '[oculto]')
            $texto = $texto.Replace([Uri]::EscapeDataString($valor), '[oculto]')
        }
    }
    $texto = $texto -replace '(?i)(?:jdbc:)?postgres(?:ql)?://[^\s\]]+', '[URL PostgreSQL oculta]'
    $texto = $texto -replace '(?i)mongodb(?:\+srv)?://[^\s\]]+', '[URL MongoDB oculta]'
    return ($texto -replace '(?i)\b(password|passwd|pwd|SPRING_DATASOURCE_PASSWORD|MISIONIA_DOCENTE_CLAVE)\s*[=:]\s*(?:"[^"]*"|''[^'']*''|[^;\s,]+)', '$1=[oculto]')
}

$carpetaRegistro = Join-Path $PSScriptRoot 'target'
$null = [IO.Directory]::CreateDirectory($carpetaRegistro)
$rutaRegistro = Join-Path $carpetaRegistro ("iniciar-prod-{0}-{1}.log" -f (Get-Date -Format 'yyyyMMdd-HHmmss'), $PID)
$registro = [IO.StreamWriter]::new($rutaRegistro, $false, [Text.UTF8Encoding]::new($false))
$registro.AutoFlush = $true
Write-Host "Registro local: $rutaRegistro"

$secreta = $null
$puntero = [IntPtr]::Zero
$clave = $null
$proceso = $null
try {
    $registro.WriteLine("Perfiles solicitados: $perfil. Consulta de solo lectura: $VerificarCarga.")
    $secreta = Read-Host 'CLAVE 4 — PostgreSQL Supabase — Usuario de aplicación' -AsSecureString
    if ($secreta.Length -eq 0) { throw 'La contraseña no puede quedar vacía.' }
    $puntero = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secreta)
    $clave = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($puntero)
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($puntero)
    $puntero = [IntPtr]::Zero
    if ($Aprovisionar -or $VerificarCarga) {
        $recuentos = Consultar-Recuentos $clave
        $total, $publicadas, $activas, $archivadas, $docentes = $recuentos.Split('|')
        $resumen = "Diagnóstico: $total en total, $publicadas publicadas. Fortalecimiento: $activas activas, $archivadas archivadas. Docentes: $docentes."
        $registro.WriteLine($resumen)
        Write-Host $resumen
        if ($VerificarCarga) {
            if ($recuentos -eq '8|8|8|72|1') {
                Write-Host 'Los recuentos coinciden con la carga inicial esperada.'
            }
            return
        }
        if ($recuentos -ne '0|0|0|0|0') {
            throw 'La carga inicial requiere ambos bancos vacíos y cero docentes. Revisa los recuentos antes de continuar.'
        }

        $correo = (Read-Host 'Correo del primer docente').Trim()
        if ([string]::IsNullOrWhiteSpace($correo)) { throw 'El correo del docente es obligatorio.' }
        $secretaDocente = Read-Host 'Contraseña del primer docente' -AsSecureString
        $punteroDocente = [IntPtr]::Zero
        try {
            $punteroDocente = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secretaDocente)
            $claveDocente = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($punteroDocente)
            if ([string]::IsNullOrWhiteSpace($claveDocente) -or $claveDocente.Length -lt 8 -or
                    [Text.Encoding]::UTF8.GetByteCount($claveDocente) -gt 72 -or $claveDocente -ceq $clave) {
                throw 'Usa una contraseña docente distinta, de al menos 8 caracteres y hasta 72 bytes UTF-8.'
            }
            $entorno['MISIONIA_DOCENTE_CORREO'] = $correo
            $entorno['MISIONIA_DOCENTE_CLAVE'] = $claveDocente
        } finally {
            if ($punteroDocente -ne [IntPtr]::Zero) {
                [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($punteroDocente)
            }
            $secretaDocente.Dispose()
        }
    }
    if ($Biblioteca) {
        $mongoBase = 'misionia_biblioteca_prod'
        $mongoSegura = Read-Host 'CLAVE 6 — MongoDB Atlas — Usuario de aplicación' -AsSecureString
        $mongoPuntero = [IntPtr]::Zero
        try {
            if ($mongoSegura.Length -eq 0) { throw 'La contraseña de MongoDB no puede quedar vacía.' }
            $mongoPuntero = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($mongoSegura)
            $mongoClave = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($mongoPuntero)
            $mongoUsuarioCodificado = Codificar-ComponenteMongo $mongoUsuario
            $mongoClaveCodificada = Codificar-ComponenteMongo $mongoClave
            $mongoUri = 'mongodb+srv://{0}:{1}@{2}/{3}?tls=true&authSource=admin' -f
                $mongoUsuarioCodificado, $mongoClaveCodificada, $mongoHost, $mongoBase
            $entorno['MISIONIA_MONGO_PROD_URI'] = $mongoUri
        } finally {
            if ($mongoPuntero -ne [IntPtr]::Zero) {
                [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($mongoPuntero)
            }
            $mongoSegura.Dispose()
        }
    }
    $entorno['SPRING_DATASOURCE_PASSWORD'] = $clave

    Write-Host "Iniciando EVA 3 con los perfiles $perfil en http://127.0.0.1:$puerto"
    $proceso = [Diagnostics.Process]::Start($inicio)
    $entorno.Remove('SPRING_DATASOURCE_PASSWORD')
    $entorno.Remove('MISIONIA_DOCENTE_CLAVE')
    $entorno.Remove('MISIONIA_DOCENTE_CORREO')
    $entorno.Remove('MISIONIA_MONGO_PROD_URI')

    while ($null -ne ($linea = $proceso.StandardOutput.ReadLine())) {
        $linea = Ocultar-Datos $linea
        $registro.WriteLine($linea)
        if ($linea -match 'ERROR|WARN|Caused by:|Exception|SQLState|Schema-validation|FAILURE|HikariPool|Tomcat started|Started .*Application|profile.*active') {
            Write-Host $linea
        }
    }
    $proceso.WaitForExit()
    if ($proceso.ExitCode -ne 0) {
        throw "Spring Boot terminó con código $($proceso.ExitCode). Revisa el primer error mostrado."
    }
} catch {
    $detalleSeguro = Ocultar-Datos $_.Exception.Message
    $registro.WriteLine("Error: $detalleSeguro")
    throw $detalleSeguro
} finally {
    $entorno.Remove('SPRING_DATASOURCE_PASSWORD')
    $entorno.Remove('MISIONIA_DOCENTE_CLAVE')
    $entorno.Remove('MISIONIA_DOCENTE_CORREO')
    $entorno.Remove('SPRING_DATASOURCE_USERNAME')
    $entorno.Remove('SPRING_DATASOURCE_URL')
    $entorno.Remove('MISIONIA_MONGO_PROD_URI')
    $mongoClave = $mongoClaveCodificada = $mongoUri = $null
    $clave = $null
    $claveDocente = $null
    $linea = $null
    if ($puntero -ne [IntPtr]::Zero) {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($puntero)
    }
    if ($secreta) { $secreta.Dispose() }
    $registro.Dispose()
    if ($null -ne $proceso) { $proceso.Dispose() }
}