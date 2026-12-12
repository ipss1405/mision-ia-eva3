package cl.ipss.misionia.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.IntentoDiagnostico;
import cl.ipss.misionia.entity.PracticaFortalecimiento;
import cl.ipss.misionia.entity.PracticaFortalecimiento.Nivel;
import cl.ipss.misionia.entity.Usuario;
import cl.ipss.misionia.repository.IntentoDiagnosticoRepository;
import cl.ipss.misionia.repository.PracticaFortalecimientoRepository;
import cl.ipss.misionia.repository.UsuarioRepository;
import cl.ipss.misionia.service.IBancoFortalecimiento.ActividadAsignada;
import cl.ipss.misionia.service.IBancoFortalecimiento.Ejercicio;

import static cl.ipss.misionia.entity.PracticaFortalecimiento.PUNTOS_POR_ACIERTO;
import static cl.ipss.misionia.entity.PracticaFortalecimiento.TOTAL_ACTIVIDADES;

@Service
public class FortalecimientoServiceImpl implements IFortalecimientoService {
    private final IIntentoDiagnosticoService resultados;
    private final IntentoDiagnosticoRepository diagnosticos;
    private final PracticaFortalecimientoRepository practicas;
    private final UsuarioRepository usuarios;
    private final IBancoFortalecimiento banco;
    private final ObjectMapper json;

    public FortalecimientoServiceImpl(IIntentoDiagnosticoService resultados, IntentoDiagnosticoRepository diagnosticos,
            PracticaFortalecimientoRepository practicas, UsuarioRepository usuarios,
            IBancoFortalecimiento banco, ObjectMapper json) {
        this.resultados = resultados;
        this.diagnosticos = diagnosticos;
        this.practicas = practicas;
        this.usuarios = usuarios;
        this.banco = banco;
        this.json = json;
    }

    @Override
    @Transactional
    public Estado iniciar(UUID diagnosticoId, String correo) {
        Usuario propietario = usuarios.findOneByCorreo(correo).orElseThrow();
        var oficial = resultados.obtenerResultado(diagnosticoId, correo);
        return practicas.findFirstByDiagnosticoIdAndPropietarioCorreoOrderByRondaDesc(diagnosticoId, correo)
                .map(this::estado)
                .orElseGet(() -> {
                    var indicador = elegirIndicador(oficial);
                    IntentoDiagnostico diagnostico = diagnosticos.findByIdAndPropietarioCorreo(diagnosticoId, correo)
                            .orElseThrow();
                    Habilidad habilidad = habilidadDe(indicador.id());
                    return guardarPractica(propietario, diagnostico, habilidad, indicador.porcentaje(),
                            Nivel.paraPorcentaje(indicador.porcentaje()), 1, List.of());
                });
    }

    @Override
    @Transactional(readOnly = true)
    public Progreso consultarProgreso(UUID diagnosticoId, String correo) {
        boolean realizada = practicas.existsByDiagnosticoIdAndPropietarioCorreoAndRespuestasIsNotEmpty(
                diagnosticoId, correo);
        boolean completada = practicas.findFirstByDiagnosticoIdAndPropietarioCorreoOrderByRondaDesc(
                diagnosticoId, correo).map(PracticaFortalecimiento::estaCompletada).orElse(false);
        return new Progreso(realizada, completada);
    }

    @Override
    @Transactional(readOnly = true)
    public Preparacion preparar(UUID diagnosticoId, String correo) {
        var oficial = resultados.obtenerResultado(diagnosticoId, correo);
        var indicador = elegirIndicador(oficial);
        var habilidad = habilidadDe(indicador.id());
        var nivel = Nivel.paraPorcentaje(indicador.porcentaje());
        var practica = practicas.findFirstByDiagnosticoIdAndPropietarioCorreoOrderByRondaDesc(diagnosticoId, correo);
        return new Preparacion(indicador.id(), habilidad.getEtiqueta(), indicador.porcentaje(), nivel.getEtiqueta(),
                practica.map(PracticaFortalecimiento::cantidadRespondidas).orElse(0),
                TOTAL_ACTIVIDADES, practica.map(PracticaFortalecimiento::getPuntaje).orElse(0),
                TOTAL_ACTIVIDADES * PUNTOS_POR_ACIERTO,
                practica.map(PracticaFortalecimiento::estaCompletada).orElse(false));
    }

    private static IIntentoDiagnosticoService.Indicador elegirIndicador(IIntentoDiagnosticoService.Resultado oficial) {
        return oficial.prioridad() != null ? oficial.prioridad()
                : oficial.indicadores().stream().filter(i -> i.porcentaje() != null).findFirst().orElseThrow();
    }

    @Override
    @Transactional(readOnly = true)
    public Estado consultar(UUID id, String correo) {
        return estado(practicas.findByIdAndPropietarioCorreo(id, correo).orElseThrow());
    }

    @Override
    @Transactional
    public Estado responder(UUID id, String correo, int actividad, String respuesta) {
        PracticaFortalecimiento practica = practicas.findOneByIdAndPropietarioCorreo(id, correo).orElseThrow();
        int respondidas = practica.cantidadRespondidas();
        if (actividad <= respondidas) {
            return estado(practica);
        }
        if (actividad != respondidas + 1 || practica.estaCompletada()) {
            throw new IllegalStateException("Responde primero la actividad que está en curso.");
        }

        List<Ejercicio> ejercicios = leerActividades(practica);
        boolean correcta = ejercicios.get(actividad - 1).esCorrecta(respuesta.strip());
        practica.registrarRespuesta(respuesta.strip(), correcta);
        return estado(practica, ejercicios);
    }

    @Override
    @Transactional
    public Estado repetir(UUID id, String correo) {
        Usuario propietario = usuarios.findOneByCorreo(correo).orElseThrow();
        PracticaFortalecimiento anterior = practicas.findByIdAndPropietarioCorreo(id, correo).orElseThrow();
        if (!anterior.estaCompletada()) {
            throw new IllegalStateException("Completa las cuatro actividades antes de repetir.");
        }
        var ultima = practicas.findFirstByDiagnosticoIdAndPropietarioCorreoOrderByRondaDesc(
                anterior.getDiagnostico().getId(), correo).orElseThrow();
        if (!ultima.getId().equals(id)) {
            return estado(ultima);
        }
        var historial = practicas.findAllByDiagnosticoIdAndPropietarioCorreoOrderByRondaAsc(
                anterior.getDiagnostico().getId(), correo).stream().map(this::leerAsignadas).toList();
        return guardarPractica(propietario, anterior.getDiagnostico(), anterior.getHabilidad(),
                anterior.getPorcentajeInicial(), anterior.getNivel(), anterior.getRonda() + 1, historial);
    }

    private Estado guardarPractica(Usuario propietario, IntentoDiagnostico diagnostico,
            Habilidad habilidad, int porcentaje, Nivel nivel, int ronda, List<List<ActividadAsignada>> historial) {
        var asignadas = banco.seleccionar(habilidad, nivel, historial);
        var practica = new PracticaFortalecimiento(propietario, diagnostico, habilidad, porcentaje, nivel, ronda,
                json.writeValueAsString(asignadas));
        return estado(practicas.save(practica), asignadas.stream().map(ActividadAsignada::ejercicio).toList());
    }

    private Estado estado(PracticaFortalecimiento practica) {
        return estado(practica, leerActividades(practica));
    }

    private List<Ejercicio> leerActividades(PracticaFortalecimiento practica) {
        return leerAsignadas(practica).stream().map(ActividadAsignada::ejercicio).toList();
    }

    private List<ActividadAsignada> leerAsignadas(PracticaFortalecimiento practica) {
        List<JsonNode> asignadas = json.readValue(practica.getActividadesJson(), new TypeReference<>() {});
        return asignadas.stream().map(nodo -> nodo.has("ejercicio")
                ? json.treeToValue(nodo, ActividadAsignada.class)
                : new ActividadAsignada(null, json.treeToValue(nodo, Ejercicio.class))).toList();
    }

    private Estado estado(PracticaFortalecimiento practica, List<Ejercicio> ejercicios) {
        int respondidas = practica.cantidadRespondidas();
        Actividad actividad = null;
        Retroalimentacion retroalimentacion = null;
        if (!practica.estaCompletada()) {
            actividad = actividadVisible(respondidas + 1, ejercicios.get(respondidas));
        }
        if (respondidas > 0) {
            var ultima = practica.ultimaRespuesta();
            var ejercicio = ejercicios.get(respondidas - 1);
            retroalimentacion = new Retroalimentacion(respondidas, ultima.esCorrecta(),
                    ultima.esCorrecta() ? PUNTOS_POR_ACIERTO : 0, ejercicio.explicacion(),
                    actividadVisible(respondidas, ejercicio), ultima.getRespuesta());
        }
        String resultado = practica.estaCompletada() ? switch (practica.getPuntaje()) {
            case 100 -> "Dominio excelente en esta práctica";
            case 75 -> "Meta de práctica alcanzada. Puedes avanzar.";
            default -> "Necesitas seguir practicando";
        } : null;
        return new Estado(practica.getId(), practica.getDiagnostico().getId(), practica.getHabilidad().getEtiqueta(), practica.getPorcentajeInicial(),
                practica.getNivel().getEtiqueta(), practica.getRonda(), respondidas, TOTAL_ACTIVIDADES,
                practica.getPuntaje(), TOTAL_ACTIVIDADES * PUNTOS_POR_ACIERTO, practica.estaCompletada(),
                practica.tieneInsignia(), resultado, actividad, retroalimentacion);
    }

    private static Actividad actividadVisible(int numero, Ejercicio ejercicio) {
        return new Actividad(numero, ejercicio.consigna(), ejercicio.opciones(), ejercicio.orientacion());
    }

    private static Habilidad habilidadDe(String indicador) {
        return switch (indicador) {
            case "logica" -> Habilidad.RAZONAMIENTO_LOGICO;
            case "critico" -> Habilidad.PENSAMIENTO_CRITICO;
            case "verificacion" -> Habilidad.VERIFICACION_INFORMACION;
            case "resolucion" -> Habilidad.RESOLUCION_PROBLEMAS;
            case "autonomia" -> Habilidad.AUTONOMIA_IA;
            default -> throw new IllegalStateException("Indicador de diagnóstico no disponible.");
        };
    }
}
