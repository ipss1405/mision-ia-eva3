# Ensayo de migración H2 de EVA 3

Fecha del ensayo: 11 de diciembre de 2026.

El ensayo anterior del punto 6 correspondía a otra copia. El catálogo de la base permanente actual carecía de las tablas de V005 y V006. Con Spring Boot de EVA 3 detenido, se obtuvo un acceso de lectura que impedía escrituras durante la copia y se creó un respaldo directo del archivo actual.

## Archivos y huellas SHA-256

| Archivo | SHA-256 |
|---|---|
| `data/misionia.mv.db` | `D1C62E29C9E8D075FAD57AC86111CE921E9652C421C516A8AACE92C1C3E26496` |
| `respaldos/h2-ensayo-20261211-094302/respaldo/misionia.mv.db` | `D1C62E29C9E8D075FAD57AC86111CE921E9652C421C516A8AACE92C1C3E26496` |
| `respaldos/h2-ensayo-20261211-094302/trabajo/misionia.mv.db`, antes de migrar | `D1C62E29C9E8D075FAD57AC86111CE921E9652C421C516A8AACE92C1C3E26496` |
| Copia de trabajo migrada, antes y después del arranque | `7B06282B84A6AF86F98045B7F4DC4EDBC0BE0E509B3F6BF42587CCC1477E9E55` |

## Conservación de datos

La prevalidación comprobó la ausencia de UUID compartidos entre subtipos, de propietarios o diagnósticos referenciados inexistentes y de prácticas con los campos obligatorios nulos. V005 y V006 se ejecutaron únicamente en la copia de trabajo. Se compararon recuentos y huellas de todos los valores por tabla. Para diagnósticos y prácticas se reconstruyeron los campos trasladados mediante una unión con la nueva tabla raíz según UUID y subtipo.

| Tabla histórica | Antes y después |
|---|---:|
| Usuarios, incluidos los hashes de contraseña | 2 |
| Intentos de diagnóstico, incluidos los resultados almacenados | 35 |
| Respuestas de diagnóstico | 73 |
| Prácticas de fortalecimiento | 2 |
| Respuestas de fortalecimiento | 4 |
| Desafíos | 9 |
| Actividades de fortalecimiento | 80 |
| Entradas en el historial de migración existente | 3 |

La tabla raíz `evaluacion_estudiante` contiene 37 filas y `registro_auditoria` quedó vacía. Se verificaron las claves foráneas e índices incorporados. En transacciones revertidas, `CK_EVALUACION_TIPO` rechazó un tipo inválido y `CK_EVALUACION_PRACTICA_DATOS` rechazó una práctica sin sus datos requeridos. Ambas devolvieron SQLSTATE 23513.

## Arranque histórico de revisión

En el ensayo del puerto 18088 se verificó HTTP 200 con `demo-local`, `ddl-auto=validate` y H2 en modo de solo lectura sobre la copia migrada. El ensayo comprueba el arranque y el acceso HTTP al formulario. Las acciones que requieran escrituras quedan fuera de esta revisión.

La base permanente y el respaldo conservaron sus huellas tras el arranque. El resultado del ensayo precede a la promoción documentada abajo.

## Promoción aprobada y arranque habitual

Se cerró la instancia de revisión de 18088 con Ctrl+C. Los registros confirmaron el cierre de Tomcat y Hikari. Con 8080 libre, se verificaron nuevamente las tres huellas del ensayo. Se promocionó una copia de la migrada mediante reemplazo atómico y se conservó el archivo previo a la promoción en `respaldos/h2-ensayo-20261211-094302/original-previo-a-promocion.mv.db`. Su SHA-256 sigue siendo el mismo que el del respaldo de la tabla.

Se compararon las diez tablas de la base promovida con la copia migrada. En la nueva base permanente se insertaron dos filas de prueba en una transacción, se comprobó que eran visibles dentro de ella y se ejecutó `ROLLBACK`. Después se volvieron a comparar los recuentos y las huellas lógicas completas de las diez tablas. Los valores coincidieron. La apertura de H2 en modo escritura puede cambiar la huella física del archivo aunque sus datos lógicos se conserven.

Se probaron la autenticación y las autorizaciones en 8080 con `demo-local`, dos cuentas sintéticas y una copia separada. Estudiante llegó al campus y docente al resumen con HTTP 200. Las dos comprobaciones de acceso cruzado devolvieron 403. La instancia de prueba se cerró. Las cuentas sintéticas existen únicamente en esa copia de comprobación.

El arranque habitual `.\mvnw.cmd spring-boot:run` quedó disponible en [http://127.0.0.1:8080/login](http://127.0.0.1:8080/login). El registro confirmó el perfil `demo-local`, la ruta H2 `./data/misionia` y el formulario respondió HTTP 200. Se mantiene `ddl-auto=validate`. El acceso de las cuentas históricas se podrá comprobar con sus credenciales existentes.

## Restauración del archivo anterior

1. Detener ordenadamente EVA 3 y confirmar que el archivo H2 esté libre.
2. Verificar que `original-previo-a-promocion.mv.db` y `respaldo/misionia.mv.db` coincidan con el SHA-256 original de la tabla.
3. Copiar el respaldo verificado a un archivo temporal nuevo en el mismo volumen. Comprobar la huella de esa copia.
4. Usar un reemplazo atómico, por ejemplo `[IO.File]::Replace($copiaVerificada, $baseActiva, $archivoRetirado)`. Usar rutas absolutas y un nombre nuevo para `$archivoRetirado` bajo `respaldos`. Conservar ese archivo porque podría contener datos posteriores a la promoción.
5. Verificar la huella del archivo restaurado. El respaldo anterior tiene el esquema previo a JOINED. Para arrancar con el código actual se requiere una base compatible. Si se registraron datos después de la promoción, conservarlos y reconciliarlos antes de sustituir la base activa.

## Puntos 29 y 30

**No requeridos para esta evaluación.** Según la confirmación del profesor comunicada por la usuaria, Docker y Docker Compose quedan fuera del alcance de la entrega.
