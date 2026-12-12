package cl.ipss.misionia.biblioteca;

import java.time.Instant;

import cl.ipss.misionia.entity.Habilidad;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ApunteDtos {

    private ApunteDtos() {}

    public record Formulario(
            @NotBlank(message = "Escribe un título.") @Size(max = 120, message = "Usa hasta 120 caracteres.") String titulo,
            @NotBlank(message = "Escribe el contenido.") @Size(max = 5000, message = "Usa hasta 5.000 caracteres.") String contenido,
            @NotNull(message = "Selecciona una habilidad.") Habilidad categoria) {}

    public record Vista(String id, String titulo, String contenido, Habilidad categoria, Instant actualizadoEn,
            boolean archivado) {

        static Vista desde(Apunte apunte) {
            return new Vista(apunte.id().toHexString(), apunte.titulo(), apunte.contenido(), apunte.categoria(),
                    apunte.actualizadoEn(), apunte.archivadoEn() != null);
        }
    }
}
