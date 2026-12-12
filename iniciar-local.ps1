[CmdletBinding()]
param(
    [Parameter(Mandatory)][switch]$Biblioteca,
    [ValidatePattern('^[a-zA-Z0-9-]+$')][string]$Prueba
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$homeLocal = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'MisionIA/EVA3'
$tools = Join-Path $homeLocal 'bin'
$ambiente = if ($Prueba) { Join-Path $root "target/biblioteca-local-$Prueba" } else { Join-Path $homeLocal 'mongo-dev' }
$h2 = if ($Prueba) { Join-Path $ambiente 'h2/misionia' } else { Join-Path $root 'data/misionia' }
$mongoPort = if ($Prueba) { 27028 } else { 27018 }
$appPort = if ($Prueba) { 18089 } else { 8080 }
$mongoProcess = $null
$mongoAutenticado = $false
$variables = @{}
$dirMongo = Join-Path $ambiente 'datos'

function Poner-Variable([string]$nombre, [string]$valor) {
    if (!$variables.ContainsKey($nombre)) {
        $variables[$nombre] = [Environment]::GetEnvironmentVariable($nombre, 'Process')
    }
    [Environment]::SetEnvironmentVariable($nombre, $valor, 'Process')
}

function Resolver-Portatil([string]$paquete, [string]$ejecutable, [string[]]$archivos) {
    $dest = Join-Path $tools $ejecutable
    if (!(Test-Path -LiteralPath $dest -PathType Leaf)) {
        $origen = Get-ChildItem -LiteralPath (Join-Path $root "target/$paquete") -Recurse -File -Filter $ejecutable |
            Select-Object -First 1
        if (!$origen) { throw "Falta el binario portátil existente: $ejecutable" }
        [IO.Directory]::CreateDirectory($tools) | Out-Null
        foreach ($archivo in $archivos) {
            $src = Join-Path $origen.DirectoryName $archivo
            $dst = Join-Path $tools $archivo
            if (!(Test-Path -LiteralPath $dst)) { [IO.File]::Copy($src, $dst, $false) }
            if ((Get-FileHash -LiteralPath $src).Hash -ne (Get-FileHash -LiteralPath $dst).Hash) {
                throw "El binario copiado no coincide: $archivo"
            }
        }
    }
    return $dest
}

function Leer-Clave([string]$nombre) {
    $archivo = Join-Path $ambiente "$nombre.dpapi"
    if (!(Test-Path -LiteralPath $archivo)) {
        if (Test-Path -LiteralPath (Join-Path $dirMongo 'WiredTiger')) {
            throw 'Existe una base local sin sus credenciales. Se requiere revisión antes de continuar.'
        }
        $segura = ConvertTo-SecureString ([guid]::NewGuid().ToString('N')) -AsPlainText -Force
        [IO.File]::WriteAllText($archivo, (ConvertFrom-SecureString $segura))
    }
    $segura = ConvertTo-SecureString ([IO.File]::ReadAllText($archivo))
    $puntero = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($segura)
    try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($puntero) }
    finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($puntero)
        $segura.Dispose()
    }
}

function Ejecutar-Mongo([string]$operacion) {
    Poner-Variable 'EVA3_MONGO_OPERATION' $operacion
    & $mongosh --norc --quiet "mongodb://127.0.0.1:$mongoPort/admin" --file (Join-Path $root 'docs/mongodb-local-eva3.js')
    if ($LASTEXITCODE -ne 0) { throw "Falló la operación local MongoDB: $operacion" }
}

function Esperar-Mongo {
    for ($i = 0; $i -lt 60 -and !$mongoProcess.HasExited; $i++) {
        $listener = Get-NetTCPConnection -LocalPort $mongoPort -State Listen -ErrorAction SilentlyContinue
        if ($listener | Where-Object { $_.OwningProcess -eq $mongoProcess.Id -and $_.LocalAddress -eq '127.0.0.1' }) {
            return
        }
        Start-Sleep -Milliseconds 250
    }
    throw 'MongoDB no abrió el puerto local esperado. Revisar mongod.log.'
}

function Cerrar-MongoPorConsola {
    # El servidor se inició en una consola propia. Este auxiliar no comparte la consola de Maven.
    $auxiliar = @'
Add-Type @"
using System;
using System.Runtime.InteropServices;
public static class CierreMongoEVA3 {
    [DllImport("kernel32.dll")] public static extern bool FreeConsole();
    [DllImport("kernel32.dll")] public static extern bool AttachConsole(uint pid);
    [DllImport("kernel32.dll")] public static extern bool SetConsoleCtrlHandler(IntPtr h, bool add);
    [DllImport("kernel32.dll")] public static extern bool GenerateConsoleCtrlEvent(uint type, uint group);
}
"@
[void][CierreMongoEVA3]::FreeConsole()
if (![CierreMongoEVA3]::AttachConsole(PID_DE_PRUEBA)) { exit 1 }
[void][CierreMongoEVA3]::SetConsoleCtrlHandler([IntPtr]::Zero, $true)
if (![CierreMongoEVA3]::GenerateConsoleCtrlEvent(0, 0)) { exit 2 }
exit 0
'@
    $auxiliar = $auxiliar.Replace('PID_DE_PRUEBA', [string]$mongoProcess.Id)
    $codigo = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($auxiliar))
    $aux = Start-Process powershell.exe -ArgumentList '-NoProfile','-EncodedCommand',$codigo -WindowStyle Hidden -PassThru -Wait
    if (($aux.ExitCode -ne 0 -and !$mongoProcess.HasExited) -or !$mongoProcess.WaitForExit(25000)) {
        throw "No se confirmó el cierre ordenado de MongoDB (PID $($mongoProcess.Id))."
    }
}

Push-Location $root
try {
    if (!$Biblioteca) { throw 'Usa -Biblioteca para iniciar el entorno local completo.' }
    foreach ($puerto in $appPort, $mongoPort) {
        if (Get-NetTCPConnection -LocalPort $puerto -State Listen -ErrorAction SilentlyContinue) {
            throw "Puerto $puerto ocupado. Cierra primero la instancia correspondiente."
        }
    }
    if (!(Test-Path -LiteralPath "$h2.mv.db" -PathType Leaf)) { throw 'Falta la H2 destinada a este ambiente.' }

    $mongod = Resolver-Portatil 'mongodb-local-eva3' 'mongod.exe' @('mongod.exe')
    $mongosh = Resolver-Portatil 'mongosh-portatil' 'mongosh.exe' @('mongosh.exe','mongosh_crypt_v1.dll')
    [IO.Directory]::CreateDirectory($dirMongo) | Out-Null
    $nuevo = !(Test-Path -LiteralPath (Join-Path $dirMongo 'WiredTiger'))
    $adminKey = Leer-Clave 'mongo-admin'
    $appKey = Leer-Clave 'mongo-app'
    $log = Join-Path $ambiente 'mongod.log'
    $argsMongo = @('--bind_ip','127.0.0.1','--port',"$mongoPort",'--auth',
        '--wiredTigerCacheSizeGB','0.5','--dbpath',('"{0}"' -f $dirMongo),'--logpath',('"{0}"' -f $log),'--logappend')
    $mongoProcess = Start-Process -FilePath $mongod -ArgumentList $argsMongo -WindowStyle Hidden -PassThru

    Poner-Variable 'EVA3_MONGO_ADMIN_KEY' $adminKey
    Poner-Variable 'EVA3_MONGO_APP_KEY' $appKey
    Poner-Variable 'EVA3_MONGO_PORT' "$mongoPort"
    Poner-Variable 'EVA3_MONGO_INIT' (Join-Path $root 'docs/mongodb-inicializacion.js')
    Esperar-Mongo
    if ($nuevo) { Ejecutar-Mongo 'crear-admin' }
    $mongoAutenticado = $true
    Ejecutar-Mongo 'preparar'

    Get-ChildItem Env: | Where-Object { $_.Name -match '^(SPRING_|MISIONIA_MONGO_|MISIONIA_DOCENTE_|SERVER_)' } |
        ForEach-Object { Poner-Variable $_.Name $null }
    Poner-Variable 'EVA3_MONGO_ADMIN_KEY' $null
    Poner-Variable 'EVA3_MONGO_APP_KEY' $null
    Poner-Variable 'MAVEN_OPTS' $null
    Poner-Variable 'JAVA_TOOL_OPTIONS' $null
    Poner-Variable 'JDK_JAVA_OPTIONS' $null
    Poner-Variable 'MAVEN_ARGS' $null
    Poner-Variable 'SPRING_DATASOURCE_URL' ('jdbc:h2:file:' + ($h2 -replace '\\','/') + ';IFEXISTS=TRUE')
    Poner-Variable 'SPRING_DATASOURCE_DRIVER_CLASS_NAME' 'org.h2.Driver'
    Poner-Variable 'SPRING_JPA_HIBERNATE_DDL_AUTO' 'validate'
    Poner-Variable 'SPRING_SQL_INIT_MODE' 'never'
    Poner-Variable 'SPRING_DEVTOOLS_RESTART_ENABLED' 'false'
    Poner-Variable 'SERVER_PORT' "$appPort"
    Poner-Variable 'SERVER_ADDRESS' '127.0.0.1'
    Poner-Variable 'MISIONIA_MONGO_DEV_URI' "mongodb://eva3_biblioteca_local:$appKey@127.0.0.1:$mongoPort/misionia_biblioteca_dev?authSource=misionia_biblioteca_dev&directConnection=true"

    Write-Host "EVA 3 local: http://127.0.0.1:$appPort/login"
    & (Join-Path $root 'mvnw.cmd') '-Dspring-boot.run.profiles=demo-local,biblioteca' '-Dspring-boot.run.jvmArguments=-Dspring.devtools.restart.enabled=false' spring-boot:run
    if ($LASTEXITCODE -ne 0) { throw 'Spring Boot terminó con error.' }
} finally {
    try {
        if ($mongoProcess -and !$mongoProcess.HasExited) {
            for ($i = 0; $i -lt 40; $i++) {
                if (!(Get-NetTCPConnection -LocalPort $appPort -State Listen -ErrorAction SilentlyContinue)) { break }
                Start-Sleep -Milliseconds 500
            }
            if (Get-NetTCPConnection -LocalPort $appPort -State Listen -ErrorAction SilentlyContinue) {
                throw 'Spring Boot sigue activo. Se deja MongoDB disponible para evitar interrumpir operaciones.'
            }
            if ($mongoAutenticado) {
                Poner-Variable 'EVA3_MONGO_ADMIN_KEY' $adminKey
                Poner-Variable 'EVA3_MONGO_APP_KEY' $appKey
                Ejecutar-Mongo 'cerrar'
                if (!$mongoProcess.WaitForExit(25000)) { throw 'MongoDB no confirmó el cierre ordenado.' }
                Write-Host 'MongoDB local cerrado.'
            } else {
                Cerrar-MongoPorConsola
            }
        }
    } finally {
        foreach ($nombre in $variables.Keys) {
            [Environment]::SetEnvironmentVariable($nombre, $variables[$nombre], 'Process')
        }
        $adminKey = $appKey = $null
        Pop-Location
    }
}
