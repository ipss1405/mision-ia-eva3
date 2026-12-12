# Arranque desde una copia limpia

## Requisitos

- Java 21 y conexión a los repositorios de Maven en el primer uso. Maven Wrapper descarga o reutiliza la versión declarada en `.mvn/wrapper/maven-wrapper.properties`.
- Windows y PowerShell para los lanzadores. Trabaja desde la raíz del proyecto.
- Mantén las bases, las credenciales, los certificados que utilices y los archivos generados fuera del seguimiento de Git.

## 1. Crear una H2 de demostración nueva

Este paso solo se usa en una copia que todavía no tenga `data/misionia.mv.db`. El perfil `preparar-demo` crea el esquema, las semillas del proyecto y una cuenta docente inicial. Usa un correo ficticio válido y una contraseña nueva para la demostración.

```powershell
if (Test-Path -LiteralPath '.\data\misionia.mv.db') { throw 'La base de esta carpeta ya existe.' }
$env:MISIONIA_DOCENTE_CORREO = Read-Host 'Correo del docente de demostración'
$demoSegura = Read-Host 'Contraseña nueva del docente de demostración' -AsSecureString
$demoPuntero = [IntPtr]::Zero
try {
    $demoPuntero = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($demoSegura)
    $env:MISIONIA_DOCENTE_CLAVE = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($demoPuntero)
    .\mvnw.cmd '-Dspring-boot.run.profiles=preparar-demo' spring-boot:run
} finally {
    if ($demoPuntero -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($demoPuntero) }
    $demoSegura.Dispose()
    Remove-Item Env:MISIONIA_DOCENTE_CORREO, Env:MISIONIA_DOCENTE_CLAVE -ErrorAction SilentlyContinue
}
```

Espera a que aparezca `Started MisionIaApplication` y cierra con `Ctrl+C`. En arranques siguientes, el perfil `demo-local` valida el esquema de la H2 que acabas de generar.

```powershell
.\mvnw.cmd spring-boot:run
```

Acceso en `http://127.0.0.1:8080`. La consola H2 integrada requiere una sesión docente y acceso local. Si pruebas el JAR, indica el perfil explícito con `java -jar <archivo.jar> --spring.profiles.active=demo-local` desde la raíz.

## 2. H2 y MongoDB local con Biblioteca

Antes de iniciar, coloca `mongod.exe`, `mongosh.exe` y `mongosh_crypt_v1.dll` de los paquetes portátiles Windows x64 en `%LOCALAPPDATA%\MisionIA\EVA3\bin`. Conservar los binarios en esa carpeta mantiene el repositorio independiente de la instalación anterior.

- [MongoDB Community para Windows](https://www.mongodb.com/try/download/community)
- [MongoDB Shell para Windows](https://www.mongodb.com/try/download/shell)

```powershell
.\iniciar-local.ps1 -Biblioteca
```

La aplicación usa `127.0.0.1:8080` y MongoDB usa `127.0.0.1:27018`. El lanzador prepara la colección y las cuentas locales. Los apuntes de este modo quedan en `%LOCALAPPDATA%\MisionIA\EVA3\mongo-dev`. Para un ensayo independiente del entorno habitual, usa el procedimiento aislado del [punto 31](punto-31-biblioteca-local.html).

## 3. PostgreSQL Supabase y MongoDB Atlas

El arranque habitual requiere un esquema `misionia` ya aprovisionado y la colección de Biblioteca preparada. Consulta los [scripts y evidencias de PostgreSQL](puntos-13-19-bases-y-ambientes.html) y el [inicializador MongoDB](mongodb-inicializacion.js) si un administrador debe preparar una infraestructura nueva.

Carga los siguientes valores de tu entorno en la sesión actual de PowerShell. La muestra declara nombres con valores vacíos para que puedas completarlos sin compartir archivos privados.

```powershell
$env:MISIONIA_PG_POOLER = '<host del Session pooler>'
$env:MISIONIA_PG_USUARIO = '<usuario de aplicación del Session pooler>'
$env:MISIONIA_PG_CERTIFICADO = '<ruta al certificado CA de Supabase>'
$env:MISIONIA_ATLAS_HOST = '<host SRV del clúster, sin prefijo ni ruta>'
$env:MISIONIA_ATLAS_USUARIO = '<usuario de aplicación de Atlas>'
.\iniciar-prod.ps1 -Biblioteca
```

El lanzador solicita ambas claves de forma oculta. Se conserva TLS `verify-full` para PostgreSQL y TLS para Atlas. Puedes indicar el certificado como parámetro `-Certificado`. El acceso de la aplicación es `http://127.0.0.1:8081`. [Certificado y conexión de Supabase](https://supabase.com/docs/guides/database/connecting-to-postgres#connecting-with-ssl)

El aprovisionamiento inicial y la consulta de recuentos son modos explícitos del lanzador. Para esos modos debes aportar `psql.exe` y autorización del administrador del ambiente.

## Pruebas

Las pruebas usan H2 en memoria. La prueba de persistencia de Biblioteca requiere un MongoDB local aislado y el inicializador. Consulta [las instrucciones de la suite](punto-25-pruebas-automatizadas.html). Los archivos de `target` se generan al ejecutar Maven.

El 11 de diciembre de 2026 se aprobaron **71 pruebas**, con 0 fallos, 0 errores y 0 omitidas. Las siete pruebas del historial docente pasaron también con PostgreSQL 17.12 local, usando el esquema inicial y `ddl-auto=validate`. Esta validación de la corrección se hizo con datos sintéticos.
