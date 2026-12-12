package cl.ipss.misionia.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnore;

public interface IIntentoDiagnosticoService {
    EstadoIntento crear(String correo);

    Optional<UUID> buscarUltimoCompletadoId(String correo);

    Optional<UUID> buscarPendienteId(String correo);

    EstadoIntento obtenerEstado(UUID id, String correo);

    Confirmacion confirmar(UUID id, String correo, Seleccion seleccion);

    java.util.Map<UUID, Resultado> resultadosDocentes(java.util.Collection<UUID> ids);

    Resultado obtenerResultado(UUID id, String correo);

    record Seleccion(Integer ordenDesafio, String opcionSeleccionada) {}

    record SeleccionEvaluada(int ordenDesafio, String opcionSeleccionada, boolean correcta) {}

    record EstadoIntento(UUID intentoId, List<PreguntaDiagnostico> desafios,
            List<RespuestaConfirmada> respuestas, Marcador marcador, boolean completado) {}

    record Confirmacion(RespuestaConfirmada respuesta, Marcador marcador, boolean completado) {}

    record RespuestaConfirmada(int ordenDesafio, String opcionSeleccionada, boolean correcta,
            String opcionCorrecta, String explicacion, int puntos, int racha) {}

    record Marcador(int puntaje, int racha, int aciertos, int respondidas, int total,
            int puntajeMaximo, int porcentaje) {}

    record Indicador(String id, String nombre, int puntos, int maximo, Integer porcentaje, String nivel) {}

    record Resultado(int respuestasCorrectas, int puntajeJuego, int mejorRacha, int puntajeMaximo,
            List<Indicador> indicadores, Indicador fortaleza, Indicador prioridad, boolean equilibrado,
            List<SeleccionEvaluada> respuestas, @JsonIgnore List<DesafioPublicado> desafios) {}
}
