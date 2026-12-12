package cl.ipss.misionia.service;

import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

import org.springframework.core.io.ClassPathResource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import cl.ipss.misionia.entity.ActividadFortalecimiento;
import cl.ipss.misionia.entity.ActividadFortalecimiento.Tipo;
import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.PracticaFortalecimiento.Nivel;
import cl.ipss.misionia.entity.RegistroAuditoria.Campo;
import cl.ipss.misionia.entity.RegistroAuditoria.Operacion;
import cl.ipss.misionia.entity.RegistroAuditoria.TipoObjeto;
import cl.ipss.misionia.repository.ActividadFortalecimientoRepository;

import static cl.ipss.misionia.entity.PracticaFortalecimiento.TOTAL_ACTIVIDADES;

@Service
public class BancoFortalecimientoImpl implements IBancoFortalecimiento {
    public static final int MAXIMO_POR_TIPO = 4;
    private static final int MINIMO_POR_TIPO = TOTAL_ACTIVIDADES / 2;
    // La semilla permanece disponible como fila de bloqueo aunque el docente la archive.
    private static final String FILA_BLOQUEO = "RAZONAMIENTO_LOGICO-INICIAL-1";
    static final Set<String> SELECCION_INICIAL = Set.of(
            FILA_BLOQUEO, "PENSAMIENTO_CRITICO-INICIAL-1", "RESOLUCION_PROBLEMAS-INTERMEDIO-3",
            "AUTONOMIA_IA-INICIAL-3", "PENSAMIENTO_CRITICO-INICIAL-2", "VERIFICACION_INFORMACION-INICIAL-2",
            "RESOLUCION_PROBLEMAS-INTERMEDIO-4", "AUTONOMIA_IA-INICIAL-2");

    private final Map<Habilidad, Map<Nivel, List<Ejercicio>>> banco;
    private final ActividadFortalecimientoRepository actividades;
    private final ObjectMapper json;
    private final AuditorDocente auditor;
    private final RegistroCambiosDocentes cambios;

    public BancoFortalecimientoImpl(ObjectMapper json, ActividadFortalecimientoRepository actividades,
            AuditorDocente auditor, RegistroCambiosDocentes cambios) throws IOException {
        this.json = json;
        this.actividades = actividades;
        this.auditor = auditor;
        this.cambios = cambios;
        try (var archivo = new ClassPathResource("fortalecimiento/banco.json").getInputStream()) {
            banco = json.readValue(archivo, new TypeReference<>() {});
        }
        for (Habilidad habilidad : Habilidad.values()) {
            for (Nivel nivel : Nivel.values()) {
                var ejercicios = banco.getOrDefault(habilidad, Map.of()).getOrDefault(nivel, List.of());
                if (ejercicios.size() != TOTAL_ACTIVIDADES) {
                    throw new IllegalStateException("Banco incompleto para " + habilidad + " / " + nivel);
                }
                for (int i = 0; i < ejercicios.size(); i++) {
                    var ejercicio = ejercicios.get(i);
                    if (ejercicio.esAlternativa() != (i % 2 == 0) || !ejercicio.configuracionValida()) {
                        throw new IllegalStateException("Actividad inválida para " + habilidad + " / " + nivel);
                    }
                }
            }
        }
    }

    @Override
    @Transactional
    public void importarBancoInicial() {
        if (SecurityContextHolder.getContext().getAuthentication() != null) {
            throw new AccessDeniedException("La importación inicial no admite una sesión de usuario.");
        }
        boolean bancoNuevo = actividades.count() == 0;
        Set<String> importadas = actividades.findByClaveSemillaIsNotNull().stream()
                .map(ActividadFortalecimiento::getClaveSemilla).collect(Collectors.toSet());
        List<ActividadFortalecimiento> pendientes = new ArrayList<>();
        for (Habilidad habilidad : Habilidad.values()) {
            for (Nivel nivel : Nivel.values()) {
                List<Ejercicio> ejercicios = banco.get(habilidad).get(nivel);
                for (int i = 0; i < ejercicios.size(); i++) {
                    String clave = habilidad.name() + "-" + nivel.name() + "-" + (i + 1);
                    if (!importadas.contains(clave)) {
                        var ejercicio = ejercicios.get(i);
                        var tipo = ejercicio.esAlternativa() ? Tipo.ALTERNATIVA : Tipo.COMPLETAR;
                        var actividad = new ActividadFortalecimiento(habilidad, nivel, tipo,
                                json.writeValueAsString(ejercicio), clave);
                        actividad.setActivo(bancoNuevo && SELECCION_INICIAL.contains(clave));
                        pendientes.add(actividad);
                    }
                }
            }
        }
        actividades.saveAll(pendientes);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ActividadAsignada> seleccionar(Habilidad habilidad, Nivel nivel, List<List<ActividadAsignada>> historial) {
        var activas = actividades.findByActivoTrueOrderById();
        var alternativas = parejas(activas, Tipo.ALTERNATIVA, habilidad, nivel);
        var escritas = parejas(activas, Tipo.COMPLETAR, habilidad, nivel);
        var ejercicios = activas.stream().collect(Collectors.toMap(ActividadFortalecimiento::getId, this::leerEjercicio));
        var usos = new HashMap<Long, Integer>();
        var repeticiones = new HashMap<Set<Long>, Integer>();
        Set<Long> anterior = Set.of();
        for (var ronda : historial) {
            anterior = idsDeRonda(ronda, ejercicios);
            anterior.forEach(id -> usos.merge(id, 1, Integer::sum));
            repeticiones.merge(anterior, 1, Integer::sum);
        }

        Set<Long> ultimaCombinacion = anterior;
        // Las parejas están ordenadas por afinidad. Dentro del mismo uso, favorece una combinación menos vista.
        var elegidas = alternativas.stream()
                .flatMap(a -> escritas.stream().map(e -> List.of(a.getFirst(), e.getFirst(), a.getLast(), e.getLast())))
                .min(Comparator.<List<Long>, Boolean>comparing(ids -> ultimaCombinacion.equals(Set.copyOf(ids)))
                        .thenComparingInt(ids -> ids.stream().mapToInt(id -> usos.getOrDefault(id, 0)).sum())
                        .thenComparingInt(ids -> repeticiones.getOrDefault(Set.copyOf(ids), 0)))
                .orElseThrow();
        return elegidas.stream()
                .map(id -> new ActividadAsignada(id, orientar(ejercicios.get(id), habilidad, nivel))).toList();
    }

    private List<List<Long>> parejas(List<ActividadFortalecimiento> activas, Tipo tipo,
            Habilidad habilidad, Nivel nivel) {
        var porTipo = new ArrayList<>(activas.stream().filter(a -> a.getTipo() == tipo).toList());
        if (porTipo.size() < MINIMO_POR_TIPO || porTipo.size() > MAXIMO_POR_TIPO) {
            throw new IllegalStateException("El banco necesita entre dos y cuatro actividades activas por tipo. "
                    + "Pide a tu docente que revise el banco de actividades.");
        }
        porTipo.sort(Comparator.comparingInt(a -> a.getHabilidad() == habilidad
                ? (a.getNivel() == nivel ? 0 : 1) : 2));
        var principal = porTipo.removeFirst();
        porTipo.sort(Comparator.comparingInt(a -> a.getNivel() == nivel ? 0 : 1));
        porTipo.addFirst(principal);
        var pares = new ArrayList<List<Long>>();
        for (int i = 0; i < porTipo.size() - 1; i++) {
            for (int j = i + 1; j < porTipo.size(); j++) {
                pares.add(List.of(porTipo.get(i).getId(), porTipo.get(j).getId()));
            }
        }
        return pares;
    }

    private Set<Long> idsDeRonda(List<ActividadAsignada> ronda, Map<Long, Ejercicio> activas) {
        Set<Long> ids = new HashSet<>();
        for (var asignada : ronda) {
            if (asignada.idBanco() != null) {
                ids.add(asignada.idBanco());
            } else {
                // Las rondas guardadas antes de la rotación solo conservaban el contenido.
                var previo = asignada.ejercicio();
                activas.forEach((id, actual) -> {
                    if (previo.esAlternativa() == actual.esAlternativa() && previo.consigna().equals(actual.consigna())) {
                        ids.add(id);
                    }
                });
            }
        }
        return ids;
    }

    private Ejercicio orientar(Ejercicio ejercicio, Habilidad habilidad, Nivel nivel) {
        String enfoque = switch (habilidad) {
            case RAZONAMIENTO_LOGICO -> "Separa lo que sabes de lo que estás suponiendo.";
            case PENSAMIENTO_CRITICO -> "Pregúntate qué razones sostienen la decisión.";
            case VERIFICACION_INFORMACION -> "Identifica qué dato podrías comprobar y dónde.";
            case RESOLUCION_PROBLEMAS -> "Aclara el objetivo y las condiciones antes de elegir.";
            case AUTONOMIA_IA -> "Decide con tu criterio y piensa cómo justificarlo.";
        };
        String inicio = switch (nivel) {
            case INICIAL -> "Lee la situación con calma. " + enfoque;
            case INTERMEDIO -> enfoque + " Formula tu propia justificación.";
            case AVANZADO -> enfoque + " Piensa qué dato cambiaría tu decisión.";
            case EXPERTO -> enfoque + " Resuelve por tu cuenta y busca un caso donde ese criterio tendría un límite.";
        };
        if (nivel == Nivel.INICIAL && ejercicio.orientacion() != null && !ejercicio.orientacion().isBlank()) {
            inicio += " " + ejercicio.orientacion();
        }

        String reflexion = switch (nivel) {
            case INICIAL -> "Para tu próxima respuesta: " + enfoque;
            case INTERMEDIO -> enfoque + " Prueba el mismo criterio en otra situación.";
            case AVANZADO -> enfoque + " Explica cuándo dejaría de funcionar ese criterio.";
            case EXPERTO -> enfoque + " Contrasta casos y justifica qué criterio transferirías.";
        };
        return new Ejercicio(ejercicio.consigna(), ejercicio.opciones(), ejercicio.aceptadas(),
                ejercicio.explicacion() + "\n\n" + reflexion, inicio);
    }

    @Override
    @Transactional(readOnly = true)
    public List<VistaActividad> listar(Habilidad habilidad, Nivel nivel, Tipo tipo, Boolean activo) {
        return actividades.filtrar(habilidad, nivel, tipo, activo).stream().map(this::vista).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<VistaActividad> pagina(Habilidad habilidad, Nivel nivel, Tipo tipo, Boolean activo,
            String buscar, org.springframework.data.domain.Pageable pagina) {
        org.springframework.data.jpa.domain.Specification<ActividadFortalecimiento> filtros = (a, consulta, cb) ->
                cb.and(habilidad == null ? cb.conjunction() : cb.equal(a.get("habilidad"), habilidad),
                       nivel == null ? cb.conjunction() : cb.equal(a.get("nivel"), nivel),
                       tipo == null ? cb.conjunction() : cb.equal(a.get("tipo"), tipo),
                       activo == null ? cb.conjunction() : cb.equal(a.get("activo"), activo));
        var terminos = cl.ipss.misionia.repository.BusquedaDocente.terminos(buscar);
        if (!terminos.isEmpty()) {
            // La consigna está en un LOB JSON. Filtrar su contenido decodificado evita buscar soluciones.
            var ids = actividades.candidatas(habilidad, nivel, tipo, activo).stream().filter(a -> {
                var consigna = cl.ipss.misionia.repository.BusquedaDocente.normalizar(json.readValue(a.getEjercicioJson(), Ejercicio.class).consigna());
                return terminos.stream().allMatch(consigna::contains);
            }).map(ActividadFortalecimientoRepository.ConsignaCandidata::getId).toList();
            if (ids.isEmpty()) return org.springframework.data.domain.Page.empty(pagina);
            filtros = filtros.and((a, consulta, cb) -> a.get("id").in(ids));
        }
        return actividades.findAll(filtros, pagina).map(this::vista);
    }

    @Override
    @Transactional(readOnly = true)
    public VistaActividad obtener(Long id) {
        return vista(buscar(id));
    }

    @Override
    @Transactional(readOnly = true)
    public Formulario formulario(Long id) {
        var actividad = obtener(id);
        var e = actividad.ejercicio();
        return new Formulario(actividad.habilidad(), actividad.nivel(), actividad.tipo(), e.consigna(),
                e.esAlternativa() ? e.opciones().get(0) : "",
                e.esAlternativa() ? e.opciones().get(1) : "",
                e.esAlternativa() ? e.opciones().get(2) : "",
                e.aceptadas().getFirst(), String.join("\n", e.aceptadas().subList(1, e.aceptadas().size())),
                e.explicacion(), e.orientacion());
    }

    @Override
    @Transactional
    public void guardar(Long id, Formulario datos) {
        var actor = auditor.exigirDocente();
        var ejercicio = validar(datos);
        if (id == null) {
            var actividad = new ActividadFortalecimiento(datos.habilidad(), datos.nivel(), datos.tipo(),
                    json.writeValueAsString(ejercicio), null);
            actividad.setActivo(false);
            actividades.save(actividad);
            var campos = EnumSet.of(Campo.ACTIVO, Campo.HABILIDADES, Campo.NIVEL, Campo.TIPO,
                    Campo.CONSIGNA, Campo.RESPUESTA_CORRECTA, Campo.RETROALIMENTACION);
            if (!ejercicio.opciones().isEmpty()) campos.add(Campo.OPCIONES);
            if (!ejercicio.orientacion().isEmpty()) campos.add(Campo.ORIENTACION);
            cambios.registrar(actor, TipoObjeto.ACTIVIDAD_FORTALECIMIENTO, actividad.getId(), Operacion.ALTA, campos);
            return;
        }
        bloquearBanco();
        var actividad = buscar(id);
        if (actividad.isActivo() && actividad.getTipo() != datos.tipo()) {
            try {
                validarCupo(actividad.getTipo(), false);
                validarCupo(datos.tipo(), true);
            } catch (IllegalStateException ex) {
                throw new PublicacionInvalidaException("tipo", ex.getMessage());
            }
        }
        var campos = camposEditados(actividad, datos, leerEjercicio(actividad), ejercicio);
        if (!campos.isEmpty()) {
            actividad.actualizar(datos.habilidad(), datos.nivel(), datos.tipo(), json.writeValueAsString(ejercicio));
            cambios.registrar(actor, TipoObjeto.ACTIVIDAD_FORTALECIMIENTO, id, Operacion.EDICION, campos);
        }
    }

    private static Set<Campo> camposEditados(ActividadFortalecimiento actividad, Formulario datos,
            Ejercicio anterior, Ejercicio actual) {
        var campos = EnumSet.noneOf(Campo.class);
        if (actividad.getHabilidad() != datos.habilidad()) campos.add(Campo.HABILIDADES);
        if (actividad.getNivel() != datos.nivel()) campos.add(Campo.NIVEL);
        if (actividad.getTipo() != datos.tipo()) campos.add(Campo.TIPO);
        if (!Objects.equals(anterior.consigna(), actual.consigna())) campos.add(Campo.CONSIGNA);
        if (!Objects.equals(anterior.opciones(), actual.opciones())) campos.add(Campo.OPCIONES);
        if (!Objects.equals(anterior.aceptadas(), actual.aceptadas())) campos.add(Campo.RESPUESTA_CORRECTA);
        if (!Objects.equals(anterior.explicacion(), actual.explicacion())) campos.add(Campo.RETROALIMENTACION);
        if (!Objects.equals(anterior.orientacion(), actual.orientacion())) campos.add(Campo.ORIENTACION);
        return campos;
    }

    @Override
    @Transactional
    public void cambiarEstado(Long id, boolean activo) {
        var actor = auditor.exigirDocente();
        bloquearBanco();
        var actividad = buscar(id);
        if (actividad.isActivo() != activo) {
            validarCupo(actividad.getTipo(), activo);
            actividad.setActivo(activo);
            cambios.registrar(actor, TipoObjeto.ACTIVIDAD_FORTALECIMIENTO, id,
                    activo ? Operacion.ACTIVACION : Operacion.DESACTIVACION, Set.of(Campo.ACTIVO));
        }
    }

    private void bloquearBanco() {
        actividades.bloquearPorClaveSemilla(FILA_BLOQUEO).orElseThrow(() ->
                new IllegalStateException("El banco todavía no está listo. Vuelve a intentarlo."));
    }

    private void validarCupo(Tipo tipo, boolean activar) {
        long activas = actividades.countByTipoAndActivoTrue(tipo);
        if (activar && activas >= MAXIMO_POR_TIPO) {
            throw new IllegalStateException("Ya hay cuatro actividades activas de este tipo. Archiva una para liberar un cupo.");
        }
        if (!activar && activas <= MINIMO_POR_TIPO) {
            throw new IllegalStateException("Mantén al menos dos actividades activas de cada tipo para completar una práctica.");
        }
    }

    @Override
    public Ejercicio validar(Formulario datos) {
        String consigna = limpio(datos.consigna());
        String explicacion = limpio(datos.explicacion());
        String orientacion = limpio(datos.orientacion());
        String correcta = limpio(datos.correcta());
        if (datos.tipo() == Tipo.ALTERNATIVA) {
            List<String> opciones = List.of(limpio(datos.opcionA()), limpio(datos.opcionB()), limpio(datos.opcionC()));
            if (opciones.stream().anyMatch(String::isBlank)
                    || opciones.stream().map(Ejercicio::normalizar).distinct().count() != opciones.size()) {
                throw new PublicacionInvalidaException("opcionA", "Ingresa tres opciones completas y diferentes.");
            }
            correcta = correcta.toUpperCase(Locale.ROOT);
            if (!Ejercicio.ALTERNATIVAS.contains(correcta)) {
                throw new PublicacionInvalidaException("correcta", "Indica A, B o C como respuesta correcta.");
            }
            return new Ejercicio(consigna, opciones, List.of(correcta), explicacion, orientacion);
        }
        if (!consigna.contains("___")) {
            throw new PublicacionInvalidaException("consigna", "Marca la palabra faltante con tres guiones bajos: ___.");
        }
        List<String> variantes = limpio(datos.variantes()).lines().map(String::strip)
                .filter(s -> !Ejercicio.normalizar(s).isBlank()).distinct().toList();
        if (variantes.stream().anyMatch(s -> s.length() > 120)) {
            throw new PublicacionInvalidaException("variantes", "Cada variante debe tener hasta 120 caracteres.");
        }
        if (Ejercicio.normalizar(correcta).isBlank()) {
            throw new PublicacionInvalidaException("correcta", "Escribe la palabra correcta.");
        }
        List<String> aceptadas = new ArrayList<>();
        aceptadas.add(correcta);
        aceptadas.addAll(variantes);
        return new Ejercicio(consigna, List.of(), aceptadas, explicacion, orientacion);
    }

    private ActividadFortalecimiento buscar(Long id) { return actividades.findById(id).orElseThrow(); }

    private Ejercicio leerEjercicio(ActividadFortalecimiento actividad) {
        return json.readValue(actividad.getEjercicioJson(), Ejercicio.class);
    }

    private VistaActividad vista(ActividadFortalecimiento actividad) {
        return new VistaActividad(actividad.getId(), actividad.getHabilidad(), actividad.getNivel(), actividad.getTipo(),
                actividad.isActivo(), leerEjercicio(actividad));
    }

    private static String limpio(String valor) { return valor == null ? "" : valor.strip(); }
}
