package cl.ipss.misionia.service;

import java.util.List;

public interface ISeguimientoDocenteService {
    Resumen resumen();

    List<Estudiante> estudiantes();

    org.springframework.data.domain.Page<Estudiante> estudiantes(String buscar, org.springframework.data.domain.Pageable pagina);

    List<SelectorEstudiante> selectorEstudiantes();

    record SelectorEstudiante(long id, String nombre, String correo) {}

    Detalle detalle(long id);

    record Barra(String nombre, Long porcentaje) {}

    record Resumen(long estudiantes, long diagnosticos, long fortalecimientos, Long promedio, List<Barra> habilidades) {}

    record Estudiante(long id, String nombre, String correo, Long diagnostico, Practica practica) {}

    record Practica(String habilidad, int ronda, int respondidas, int total, int puntaje, int maximo, boolean completa) {}

    record Respuesta(int orden, String titulo, String alternativa, boolean correcta) {}

    record Detalle(Estudiante estudiante, IIntentoDiagnosticoService.Resultado diagnostico,
            List<Respuesta> respuestas, List<Practica> practicas) {}
}
