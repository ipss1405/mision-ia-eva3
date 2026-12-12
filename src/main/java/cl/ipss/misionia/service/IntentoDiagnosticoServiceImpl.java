package cl.ipss.misionia.service;

import static cl.ipss.misionia.entity.Habilidad.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.IntentoDiagnostico;
import cl.ipss.misionia.entity.RespuestaIntento;
import cl.ipss.misionia.repository.IntentoDiagnosticoRepository;
import cl.ipss.misionia.repository.RespuestaIntentoRepository;
import cl.ipss.misionia.repository.UsuarioRepository;

@Service
public class IntentoDiagnosticoServiceImpl implements IIntentoDiagnosticoService {

    private static final List<Map<Habilidad, Integer>> PESOS_ORIGINALES = List.of(
            Map.of(PENSAMIENTO_CRITICO, 2, RAZONAMIENTO_LOGICO, 1),
            Map.of(RAZONAMIENTO_LOGICO, 2, PENSAMIENTO_CRITICO, 1),
            Map.of(VERIFICACION_INFORMACION, 2, PENSAMIENTO_CRITICO, 1),
            Map.of(AUTONOMIA_IA, 2, RESOLUCION_PROBLEMAS, 1),
            Map.of(VERIFICACION_INFORMACION, 2, PENSAMIENTO_CRITICO, 1),
            Map.of(RESOLUCION_PROBLEMAS, 2, RAZONAMIENTO_LOGICO, 1),
            Map.of(PENSAMIENTO_CRITICO, 2, AUTONOMIA_IA, 1),
            Map.of(RAZONAMIENTO_LOGICO, 1, PENSAMIENTO_CRITICO, 1, VERIFICACION_INFORMACION, 1,
                    RESOLUCION_PROBLEMAS, 1, AUTONOMIA_IA, 1));
    private static final List<String> IDS_HABILIDAD = List.of("logica", "critico", "verificacion", "resolucion", "autonomia");
    private static final int PUNTOS_POR_ACIERTO = 350;

    private final IntentoDiagnosticoRepository intentos;
    private final RespuestaIntentoRepository respuestas;
    private final IDesafioService desafios;
    private final ObjectMapper json;
    private final UsuarioRepository usuarios;

    public IntentoDiagnosticoServiceImpl(IntentoDiagnosticoRepository intentos,
            RespuestaIntentoRepository respuestas, IDesafioService desafios, ObjectMapper json, UsuarioRepository usuarios) {
        this.intentos = intentos;
        this.respuestas = respuestas;
        this.desafios = desafios;
        this.json = json;
        this.usuarios = usuarios;
    }

    @Override
    @Transactional
    public EstadoIntento crear(String correo) {
        var propietario = usuarios.findOneByCorreo(correo).orElseThrow();
        var pendiente = buscarPendiente(correo);
        if (pendiente.isPresent()) {
            var intento = pendiente.orElseThrow();
            return estado(intento, leerDesafios(intento));
        }
        List<DesafioPublicado> participantes = desafios.listarDiagnostico();
        if (participantes.isEmpty()) {
            throw new IllegalStateException("No hay misiones disponibles en este momento.");
        }
        if (participantes.stream().anyMatch(d -> d.orden() < 1 || d.habilidadPrincipal() == null ||
                d.puntaje() != PUNTOS_POR_ACIERTO || !opcionDisponible(d, d.respuestaCorrecta()))) {
            throw new IllegalStateException("La configuración del diagnóstico no es válida.");
        }
        var intento = intentos.save(new IntentoDiagnostico(json.writeValueAsString(participantes), propietario));
        return estado(intento, participantes);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> buscarUltimoCompletadoId(String correo) {
        return intentos.findFirstByPropietarioCorreoAndCompletadoTrueOrderByFechaFinDesc(correo)
                .map(IntentoDiagnostico::getId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> buscarPendienteId(String correo) {
        return buscarPendiente(correo).map(IntentoDiagnostico::getId);
    }

    private Optional<IntentoDiagnostico> buscarPendiente(String correo) {
        return intentos.findFirstByPropietarioCorreoAndCompletadoFalseAndDesafiosJsonIsNotNullOrderByFechaInicioDesc(
                correo);
    }

    @Override
    @Transactional(readOnly = true)
    public EstadoIntento obtenerEstado(UUID id, String correo) {
        var intento = intentos.findByIdAndPropietarioCorreo(id, correo).orElseThrow();
        return estado(intento, leerDesafios(intento));
    }

    @Override
    @Transactional
    public Confirmacion confirmar(UUID id, String correo, Seleccion seleccion) {
        var intento = intentos.findOneByIdAndPropietarioCorreo(id, correo).orElseThrow();
        if (seleccion == null || seleccion.ordenDesafio() == null || seleccion.opcionSeleccionada() == null
                || !seleccion.opcionSeleccionada().matches("[A-D]")) {
            throw new IllegalArgumentException("Selecciona una alternativa válida.");
        }
        var participantes = leerDesafios(intento);
        var desafio = participantes.stream().filter(d -> d.orden() == seleccion.ordenDesafio()).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("La misión no pertenece a este intento."));
        var guardadas = new ArrayList<>(respuestas.findAllByIntentoIdOrderByOrdenDesafioAsc(id));
        var anterior = guardadas.stream().filter(r -> r.getOrdenDesafio() == desafio.orden()).findFirst();
        if (anterior.isPresent()) {
            if (!anterior.orElseThrow().getOpcionSeleccionada().equals(seleccion.opcionSeleccionada())) {
                throw new IllegalStateException("Esta misión ya tiene una respuesta confirmada.");
            }
        } else {
            if (intento.isCompletado() || guardadas.size() >= participantes.size()
                    || participantes.get(guardadas.size()).orden() != desafio.orden()) {
                throw new IllegalStateException("Responde primero la misión pendiente.");
            }
            String opcion = seleccion.opcionSeleccionada();
            if (!opcionDisponible(desafio, opcion)) {
                throw new IllegalArgumentException("La alternativa no está disponible en esta misión.");
            }
            guardadas.add(respuestas.save(new RespuestaIntento(intento, desafio.orden(), opcion,
                    opcion.equals(desafio.respuestaCorrecta()))));
        }

        var evaluadas = evaluarGuardadas(guardadas, participantes);
        var marcador = marcador(evaluadas, participantes.size());
        boolean completado = marcador.respondidas() == marcador.total();
        if (anterior.isEmpty() && completado) {
            Map<Habilidad, Integer> puntos = new EnumMap<>(Habilidad.class);
            for (int i = 0; i < guardadas.size(); i++) {
                if (guardadas.get(i).isCorrecta()) {
                    acumular(puntos, pesosDelDesafio(participantes.get(i)));
                }
            }
            int mejorRacha = evaluadas.stream().mapToInt(RespuestaConfirmada::racha).max().orElse(0);
            intento.completar(marcador.puntaje(), marcador.aciertos(), mejorRacha, puntos);
        }
        var confirmada = evaluadas.stream().filter(r -> r.ordenDesafio() == desafio.orden()).findFirst().orElseThrow();
        return new Confirmacion(confirmada, marcador, completado);
    }

    private EstadoIntento estado(IntentoDiagnostico intento, List<DesafioPublicado> participantes) {
        var guardadas = respuestas.findAllByIntentoIdOrderByOrdenDesafioAsc(intento.getId());
        var evaluadas = evaluarGuardadas(guardadas, participantes);
        // Un intento histórico sin instantánea conserva su resultado y sus respuestas registradas.
        var preguntas = participantes.stream().map(PreguntaDiagnostico::desde).toList();
        int total = participantes.isEmpty() && intento.isCompletado() ? guardadas.size() : participantes.size();
        var marcador = marcador(evaluadas, total);
        return new EstadoIntento(intento.getId(), preguntas, evaluadas, marcador,
                total > 0 && evaluadas.size() == total);
    }

    private List<RespuestaConfirmada> evaluarGuardadas(List<RespuestaIntento> guardadas,
            List<DesafioPublicado> participantes) {
        List<RespuestaConfirmada> evaluadas = new ArrayList<>();
        int racha = 0;
        for (var respuesta : guardadas) {
            var desafio = participantes.stream().filter(d -> d.orden() == respuesta.getOrdenDesafio())
                    .findFirst().orElse(null);
            racha = respuesta.isCorrecta() ? racha + 1 : 0;
            String explicacion = null;
            if (desafio != null) {
                var error = desafio.feedbackIncorrecto();
                explicacion = respuesta.isCorrecta() || error == null || error.isBlank()
                        ? desafio.feedbackCorrecto() : error;
            }
            evaluadas.add(new RespuestaConfirmada(respuesta.getOrdenDesafio(), respuesta.getOpcionSeleccionada(),
                    respuesta.isCorrecta(), desafio == null ? null : desafio.respuestaCorrecta(), explicacion,
                    respuesta.isCorrecta() ? PUNTOS_POR_ACIERTO : 0, racha));
        }
        return evaluadas;
    }

    private Marcador marcador(List<RespuestaConfirmada> evaluadas, int total) {
        int aciertos = (int) evaluadas.stream().filter(RespuestaConfirmada::correcta).count();
        int racha = evaluadas.isEmpty() ? 0 : evaluadas.getLast().racha();
        int porcentaje = total == 0 ? 0 : (int) Math.floor(100.0 * evaluadas.size() / total);
        return new Marcador(aciertos * PUNTOS_POR_ACIERTO, racha, aciertos, evaluadas.size(), total,
                total * PUNTOS_POR_ACIERTO, porcentaje);
    }

    @Override
    @Transactional(readOnly = true)
    public Resultado obtenerResultado(UUID id, String correo) {
        IntentoDiagnostico intento = intentos.findByIdAndPropietarioCorreo(id, correo)
                .filter(IntentoDiagnostico::isCompletado).orElseThrow(NoSuchElementException::new);
        return resumir(intento, respuestas.findAllByIntentoIdOrderByOrdenDesafioAsc(id), leerDesafios(intento));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Resultado> resultadosDocentes(java.util.Collection<UUID> ids) {
        if (ids.isEmpty()) return Map.of();
        var completados = intentos.findAllByIdInAndCompletadoTrueAndPropietarioRol(ids, cl.ipss.misionia.entity.Rol.ESTUDIANTE);
        if (completados.isEmpty()) return Map.of();
        var guardadas = respuestas.findAllByIntento_IdInOrderByOrdenDesafioAsc(
                completados.stream().map(IntentoDiagnostico::getId).toList()).stream()
                .collect(java.util.stream.Collectors.groupingBy(RespuestaIntento::idDelIntento));
        return completados.stream().collect(java.util.stream.Collectors.toMap(IntentoDiagnostico::getId,
                intento -> resumir(intento, guardadas.getOrDefault(intento.getId(), List.of()), leerDesafios(intento))));
    }

    private boolean opcionDisponible(DesafioPublicado desafio, String opcion) {
        return desafio.opciones().stream().anyMatch(alternativa -> alternativa.id().equals(opcion));
    }

    private List<DesafioPublicado> leerDesafios(IntentoDiagnostico intento) {
        // Los intentos anteriores a la captura conservan sus respuestas y resultados.
        return intento.getDesafiosJson() == null ? List.of()
                : json.readValue(intento.getDesafiosJson(), new TypeReference<List<DesafioPublicado>>() {});
    }

    private Map<Habilidad, Integer> pesosDelDesafio(DesafioPublicado desafio) {
        if (desafio.orden() <= PESOS_ORIGINALES.size()) {
            return PESOS_ORIGINALES.get(desafio.orden() - 1);
        }
        Map<Habilidad, Integer> pesos = new EnumMap<>(Habilidad.class);
        pesos.put(desafio.habilidadPrincipal(), 2);
        if (desafio.habilidadSecundaria() != null) {
            pesos.merge(desafio.habilidadSecundaria(), 1, Integer::sum);
        }
        return pesos;
    }

    private void acumular(Map<Habilidad, Integer> totales, Map<Habilidad, Integer> pesos) {
        pesos.forEach((habilidad, peso) -> totales.merge(habilidad, peso, Integer::sum));
    }

    private Resultado resumir(IntentoDiagnostico intento, List<RespuestaIntento> guardadas,
            List<DesafioPublicado> participantes) {
        Map<Habilidad, Integer> maximos = new EnumMap<>(Habilidad.class);
        if (participantes.isEmpty()) {
            // Los resultados sin captura son anteriores a la ampliación del banco.
            guardadas.forEach(r -> acumular(maximos, PESOS_ORIGINALES.get(r.getOrdenDesafio() - 1)));
        } else {
            participantes.forEach(d -> acumular(maximos, pesosDelDesafio(d)));
        }
        List<Indicador> indicadores = new ArrayList<>();
        for (Habilidad habilidad : Habilidad.values()) {
            int maximo = maximos.getOrDefault(habilidad, 0);
            int puntos = intento.puntos(habilidad);
            Integer porcentaje = maximo == 0 ? null : (int) Math.round(puntos * 100.0 / maximo);
            String nivel = porcentaje == null ? "Sin evidencia suficiente"
                    : porcentaje < 40 ? "Prioridad de fortalecimiento"
                    : porcentaje < 70 ? "En desarrollo" : "Fortaleza inicial";
            indicadores.add(new Indicador(IDS_HABILIDAD.get(habilidad.ordinal()), habilidad.getEtiqueta(),
                    puntos, maximo, porcentaje, nivel));
        }
        List<Indicador> conEvidencia = indicadores.stream().filter(i -> i.maximo() > 0).toList();
        boolean equilibrado = conEvidencia.stream().allMatch(i -> i.porcentaje() == 100);
        Comparator<Indicador> porPorcentaje = Comparator.comparingInt(Indicador::porcentaje);
        return new Resultado(intento.getRespuestasCorrectas(), intento.getPuntajeJuego(), intento.getMejorRacha(),
                guardadas.size() * PUNTOS_POR_ACIERTO, indicadores,
                conEvidencia.stream().max(porPorcentaje).orElseThrow(),
                equilibrado ? null : conEvidencia.stream().min(porPorcentaje).orElseThrow(),
                equilibrado, guardadas.stream().map(r ->
                        new SeleccionEvaluada(r.getOrdenDesafio(), r.getOpcionSeleccionada(), r.isCorrecta())).toList(),
                participantes);
    }
}
