# Misión IA EVA 3 — Protocolo Despertar

Aplicación educativa gamificada para practicar el uso crítico y responsable de la inteligencia artificial. Combina diagnóstico, retroalimentación, fortalecimiento y una Biblioteca digital. NIA acompaña el recorrido con recursos gráficos y síntesis de voz del navegador.

## Inicio rápido

Trabaja desde la raíz de la copia de EVA 3. Usa **Java 21**, PowerShell en Windows y un navegador actualizado. Maven Wrapper selecciona Maven 3.10.1. El primer uso puede requerir Internet para descargar Maven y las dependencias.

| Modalidad | Comando desde PowerShell | Acceso y persistencia |
| --- | --- | --- |
| Local básico | `.\mvnw.cmd spring-boot:run` | `http://127.0.0.1:8080`, perfil `demo-local`, H2 permanente. |
| Local con Biblioteca | `.\iniciar-local.ps1 -Biblioteca` | `http://127.0.0.1:8080`, H2 permanente y MongoDB local en `127.0.0.1:27018`. |
| Nube con Biblioteca | `.\iniciar-prod.ps1 -Biblioteca` | `http://127.0.0.1:8081`, perfiles `prod,biblioteca`, PostgreSQL en Supabase y MongoDB Atlas. |

Usa una modalidad local a la vez porque las dos escuchan en 8080. Detén la instancia con `Ctrl+C` en su terminal. Para el primer arranque, sigue la [guía de copia limpia](docs/arranque-copia-limpia.md), que prepara una H2 nueva, indica los binarios portátiles y configura los datos de conexión fuera de Git.

- **H2.** El arranque local utiliza `data/misionia.mv.db`, `IFEXISTS=TRUE` y `ddl-auto=validate`. La base debe estar preparada con el esquema de EVA 3. El procedimiento de respaldo, promoción y restauración está en el [informe de migración H2](docs/ensayo-migracion-h2-2026-12-11.md).
- **Biblioteca local.** El lanzador reutiliza MongoDB y mongosh portátiles. Guarda datos persistentes fuera de `target`, usa autenticación y separa el ambiente de las pruebas. Consulta [requisitos, ubicación y cierre](docs/punto-31-biblioteca-local.html).
- **Nube.** El lanzador solicita las credenciales de aplicación de forma oculta y valida PostgreSQL con TLS `verify-full`. El arranque en 8081 usa servicios gestionados desde el proceso local. Las capturas de conexión son históricas. La comprobación del historial corregido se realizó en PostgreSQL local aislado. Consulta la guía de copia limpia para preparar el certificado y las variables del lanzador. [PostgreSQL y perfiles](docs/puntos-13-19-bases-y-ambientes.html) · [MongoDB](docs/punto-20-mongodb.html)

## Recorrido educativo

- **Estudiante.** Registra una cuenta desde `/registro` e inicia sesión. El campus reúne el diagnóstico, sus resultados, Fortalecimiento y la Biblioteca cuando está activa. El diagnóstico evalúa las respuestas en el servidor y devuelve retroalimentación después de confirmarlas.
- **Docente.** Inicia sesión con una cuenta autorizada facilitada por quien administra el entorno. El panel permite gestionar los bancos, consultar resultados e informes y revisar el historial de cambios. En `demo-local`, la consola `/h2-console/` está limitada al equipo local y al rol docente.
- **Resultados.** El perfil orienta el aprendizaje con cinco habilidades: razonamiento lógico, pensamiento crítico, verificación de información, resolución de problemas y autonomía en el uso de IA.

## Arquitectura y seguridad

Thymeleaf, HTML, CSS y JavaScript forman la interfaz. Spring Boot 4.1.2 y Spring MVC organizan el flujo en controladores, servicios y repositorios. Jakarta Persistence, Hibernate y Spring Data JPA persisten usuarios, bancos, evaluaciones y auditoría. La raíz `EvaluacionEstudiante` comparte su UUID con los subtipos mediante herencia `JOINED`. Spring Data MongoDB almacena los apuntes y vincula cada documento con su propietario autenticado.

Spring Security protege rutas por rol y valida CSRF en las operaciones de cambio. Las contraseñas se almacenan como hashes BCrypt. La auditoría de cambios docentes participa en la misma transacción que la modificación del banco.

[Capas y servicios](docs/punto-3-servicios.html) · [DTO](docs/punto-4-dto.html) · [Modelo y herencia](docs/punto-6-herencia.html) · [Auditoría](docs/punto-8-auditoria.html) · [Biblioteca](docs/punto-21-biblioteca.html)

## Pruebas y evidencias

| Evidencia | Resultado documentado |
| --- | --- |
| [Suite consolidada](docs/punto-25-pruebas-automatizadas.html) | **71 aprobadas, 0 fallos, 0 errores y 0 omitidas** el 11 de diciembre de 2026, con H2 en memoria y MongoDB local aislado. El informe enlazado registra la corrida histórica de 65 pruebas. |
| Historial docente en PostgreSQL 17.12 local | 7 pruebas aprobadas. Se reprodujo el SQLSTATE 42P18 y se verificaron el listado, el recuento y los límites de fecha tras corregir la consulta con Hibernate 7.4.13.Final. |
| [Cobertura JaCoCo](docs/punto-26-jacoco.html) | 93,15 % de líneas y 92,59 % de instrucciones en los diez servicios evaluados. |
| [Lighthouse móvil](docs/punto-27-lighthouse.html) | Las siete pantallas alcanzaron el umbral de 80 en rendimiento tras la optimización. |
| [Biblioteca local](docs/punto-31-biblioteca-local.html) | CRUD, propiedad, persistencia tras reiniciar y 11 pruebas específicas. Las corridas se documentan por separado. |

Para reproducir la suite, usa el [procedimiento de pruebas aisladas](docs/punto-25-pruebas-automatizadas.html). Las pruebas funcionales locales usaron H2 y MongoDB en el mismo equipo. La comprobación con Internet completamente desconectado sigue **pendiente de evidencia**.

El [inventario de capturas](docs/inventario-capturas.md) reúne los informes visuales, los registros técnicos y las capturas pendientes.
