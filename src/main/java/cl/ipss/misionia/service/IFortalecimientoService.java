package cl.ipss.misionia.service;

import java.util.List;
import java.util.UUID;

public interface IFortalecimientoService {
    Estado iniciar(UUID diagnosticoId, String correo);

    Progreso consultarProgreso(UUID diagnosticoId, String correo);

    Preparacion preparar(UUID diagnosticoId, String correo);

    Estado consultar(UUID id, String correo);

    Estado responder(UUID id, String correo, int actividad, String respuesta);

    Estado repetir(UUID id, String correo);

    record Progreso(boolean realizada, boolean completada) {}

    record Preparacion(String habilidadId, String habilidad, int porcentajeInicial, String nivel,
            int respondidas, int totalActividades, int puntaje, int puntajeMaximo, boolean completada) {}

    record Estado(UUID id, UUID diagnosticoId, String habilidad, int porcentajeInicial, String nivel, int ronda,
            int respondidas, int totalActividades, int puntaje, int puntajeMaximo, boolean completada,
            boolean insignia, String resultado, Actividad actividad, Retroalimentacion retroalimentacion) {}

    record Actividad(int numero, String consigna, List<String> opciones, String orientacion) {}

    record Retroalimentacion(int actividad, boolean correcta, int puntos, String explicacion,
            Actividad pregunta, String respuesta) {}
}
