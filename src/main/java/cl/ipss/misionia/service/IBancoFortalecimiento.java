package cl.ipss.misionia.service;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import cl.ipss.misionia.entity.ActividadFortalecimiento.Tipo;
import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.PracticaFortalecimiento.Nivel;

public interface IBancoFortalecimiento {
    void importarBancoInicial();

    List<ActividadAsignada> seleccionar(Habilidad habilidad, Nivel nivel, List<List<ActividadAsignada>> historial);

    org.springframework.data.domain.Page<VistaActividad> pagina(Habilidad habilidad, Nivel nivel, Tipo tipo, Boolean activo,
            String buscar, org.springframework.data.domain.Pageable pagina);

    List<VistaActividad> listar(Habilidad habilidad, Nivel nivel, Tipo tipo, Boolean activo);

    VistaActividad obtener(Long id);

    Formulario formulario(Long id);

    void guardar(Long id, Formulario datos);

    void cambiarEstado(Long id, boolean activo);

    Ejercicio validar(Formulario datos);

    record ActividadAsignada(Long idBanco, Ejercicio ejercicio) {}

    record VistaActividad(Long id, Habilidad habilidad, Nivel nivel, Tipo tipo, boolean activo, Ejercicio ejercicio) {}

    record Formulario(
            @NotNull(message = "Selecciona una habilidad.") Habilidad habilidad,
            @NotNull(message = "Selecciona un nivel.") Nivel nivel,
            @NotNull(message = "Selecciona un tipo.") Tipo tipo,
            @NotBlank(message = "Ingresa la consigna.") @Size(max = 2000) String consigna,
            @Size(max = 1000) String opcionA, @Size(max = 1000) String opcionB, @Size(max = 1000) String opcionC,
            @NotBlank(message = "Ingresa la respuesta correcta.") @Size(max = 120) String correcta,
            @Size(max = 3000) String variantes,
            @NotBlank(message = "Ingresa la retroalimentación.") @Size(max = 2000) String explicacion,
            @Size(max = 1000) String orientacion) {}

    record Ejercicio(String consigna, List<String> opciones, List<String> aceptadas,
            String explicacion, String orientacion) {
        static final Set<String> ALTERNATIVAS = Set.of("A", "B", "C");

        public boolean esAlternativa() { return !opciones.isEmpty(); }

        boolean configuracionValida() {
            return !consigna.isBlank() && !explicacion.isBlank() && !aceptadas.isEmpty()
                    && aceptadas.stream().allMatch(valor -> !normalizar(valor).isBlank())
                    && (!esAlternativa() || (opciones.size() == 3 && opciones.stream().noneMatch(String::isBlank)
                            && opciones.stream().distinct().count() == 3
                            && aceptadas.size() == 1 && ALTERNATIVAS.contains(aceptadas.getFirst())));
        }

        boolean esCorrecta(String respuesta) {
            if (esAlternativa()) {
                if (!ALTERNATIVAS.contains(respuesta)) {
                    throw new IllegalArgumentException("Selecciona una alternativa disponible.");
                }
                return aceptadas.contains(respuesta);
            }
            String normalizada = normalizar(respuesta);
            if (normalizada.isBlank()) {
                throw new IllegalArgumentException("Escribe la palabra que falta.");
            }
            return aceptadas.stream().map(Ejercicio::normalizar).anyMatch(normalizada::equals);
        }

        static String normalizar(String texto) {
            return Normalizer.normalize(texto.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                    .replaceAll("[\\u0300\\u0301\\u0302\\u0308]", "")
                    .replaceAll("(?U)\\s+", " ").strip();
        }
    }
}
