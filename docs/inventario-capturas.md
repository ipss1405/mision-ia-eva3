# Inventario de evidencias · Misión IA EVA 3

| Evidencia disponible | Ubicación y alcance |
| --- | --- |
| Supabase · 25 capturas | [Galería técnica](puntos-13-19-bases-y-ambientes.html#capturas-supabase). Cubre configuración, catálogo, TLS, privilegios, aprovisionamiento y vistas docentes. |
| Lighthouse · dos mediciones | [Informe con enlaces HTML y JSON](punto-27-lighthouse.html). Incluye portada, login, campus, diagnóstico, resultados, Biblioteca y panel docente. |
| Pruebas y cobertura | [Suite consolidada](punto-25-pruebas-automatizadas.html) y [archivos JaCoCo](punto-26-jacoco.html). |
| H2 migrada | [Informe de restauración y promoción](ensayo-migracion-h2-2026-12-11.md) con recuentos, comprobaciones y huellas SHA-256. |
| Biblioteca local y Atlas | [Recorrido y pruebas](punto-21-biblioteca.html), [validador e índices](punto-22-inicializacion.html) y [ensayo local autenticado](punto-31-biblioteca-local.html). Las capturas de Biblioteca y Atlas también están incorporadas en los borradores visuales. |

Las imágenes conservadas en `archivo/supabase-eva3-originales` son versiones de archivo. La coincidencia de nombres con las copias de `docs/evidencias` no implica igualdad de contenido.

## Capturas pendientes

- **Acceso y estudiante:** registro, confirmación de cierre de sesión, diagnóstico con respuesta confirmada y retroalimentación, revisión de respuestas y resultado en escritorio.
- **Fortalecimiento:** alternativas, completar palabra, retroalimentación y resultado.
- **Docente:** alta, edición, desactivación y reactivación en ambos bancos, pestaña Archivadas, detalle de resultados, informes e historial con actor y fecha.
- **Ambientes locales:** terminal del arranque habitual, catálogo H2, colección, validador e índices de MongoDB local.
- **Errores:** 403, 404 y 500 en navegador. El 500 se comprueba en el entorno aislado de pruebas.

**Internet completamente desconectado:** pendiente de evidencia. Los ensayos locales acreditan el uso de H2 y MongoDB en el mismo equipo, no el estado de la conectividad externa durante el recorrido.
