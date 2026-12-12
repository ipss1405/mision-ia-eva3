$ErrorActionPreference = 'Stop'
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    foreach ($port in 18087,27028) {
        if (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) {
            throw "Puerto local ocupado: $port"
        }
    }
    $mongo = (Get-ChildItem target/mongodb-local-eva3 -Recurse -Filter mongod.exe | Select-Object -First 1).FullName
    $shell = (Get-ChildItem target/mongosh-portatil -Recurse -Filter mongosh.exe | Select-Object -First 1).FullName
    $base = Join-Path (Get-Location) ('target/lighthouse-' + [guid]::NewGuid().ToString('N'))
    [IO.Directory]::CreateDirectory($base) | Out-Null
    $log = Join-Path $base 'mongodb.log'
    $dbProcess = Start-Process $mongo -ArgumentList "--bind_ip 127.0.0.1 --port 27028 --dbpath `"$base`" --logpath `"$log`"" -WindowStyle Hidden -PassThru
    try {
        $env:MISIONIA_MONGO_TEST_URI = 'mongodb://127.0.0.1:27028/misionia_biblioteca_test'
        $mongoReady = $false
        for ($i = 0; $i -lt 40 -and !$dbProcess.HasExited; $i++) {
            try {
                $client = [Net.Sockets.TcpClient]::new('127.0.0.1', 27028)
                $client.Dispose()
                $mongoReady = $true
                break
            } catch { Start-Sleep -Milliseconds 250 }
        }
        if (!$mongoReady) { throw 'MongoDB local no inició' }
        & $shell $env:MISIONIA_MONGO_TEST_URI --quiet --file docs/mongodb-inicializacion.js
        if ($LASTEXITCODE -ne 0) { throw 'Inicialización local fallida' }
        $env:SPRING_PROFILES_ACTIVE = 'biblioteca,biblioteca-test'
        $env:SPRING_DATASOURCE_URL = 'jdbc:h2:mem:eva3_lighthouse'
        $env:SPRING_DATASOURCE_DRIVER_CLASS_NAME = 'org.h2.Driver'
        $env:SPRING_DATASOURCE_USERNAME = 'sa'
        $env:SPRING_DATASOURCE_PASSWORD = ''
        $env:SPRING_JPA_HIBERNATE_DDL_AUTO = 'create-drop'
        $env:SPRING_SQL_INIT_MODE = 'always'
        $env:SERVER_PORT = '18087'
        $env:SERVER_ADDRESS = '127.0.0.1'
        $env:EVA3_LIGHTHOUSE_DEMO_PASSWORD = [guid]::NewGuid().ToString('N')
        $env:MISIONIA_DOCENTE_CORREO = 'lighthouse-docente@example.test'
        $env:MISIONIA_DOCENTE_CLAVE = $env:EVA3_LIGHTHOUSE_DEMO_PASSWORD
        if (!$env:EVA3_CHROME_PATH) {
            $env:EVA3_CHROME_PATH = 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe'
        }
        $app = Start-Process $env:ComSpec -ArgumentList '/c mvnw.cmd -o -B "-Dspring-boot.run.profiles=biblioteca,biblioteca-test" spring-boot:run' -WindowStyle Hidden -PassThru -WorkingDirectory (Get-Location).Path -RedirectStandardOutput (Join-Path $base 'app.log') -RedirectStandardError (Join-Path $base 'app-error.log')
        try {
            $ready = $false
            for ($i = 0; $i -lt 60 -and !$app.HasExited; $i++) {
                try {
                    $res = Invoke-WebRequest 'http://127.0.0.1:18087/login' -UseBasicParsing -TimeoutSec 2
                    if ($res.StatusCode -eq 200) { $ready = $true; break }
                } catch { Start-Sleep -Seconds 1 }
            }
            if (!$ready) { throw "Spring Boot no inició. Revisa el registro local en $base" }
            node docs/lighthouse-local.mjs
            if ($LASTEXITCODE -ne 0) { throw 'Falló la auditoría' }
        } finally {
            if (!$app.HasExited) { & taskkill.exe /PID $app.Id /T /F | Out-Null }
        }
    } finally {
        if (!$dbProcess.HasExited) {
            & $shell 'mongodb://127.0.0.1:27028/admin' --quiet --eval "try { db.adminCommand({shutdown: 1}) } catch (e) { if (e.name !== 'MongoNetworkError') throw e }"
            if (!$dbProcess.WaitForExit(5000)) { Stop-Process -InputObject $dbProcess }
        }
    }
} finally {
    Pop-Location
}
