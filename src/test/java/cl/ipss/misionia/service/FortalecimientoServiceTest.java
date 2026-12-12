package cl.ipss.misionia.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import cl.ipss.misionia.entity.ActividadFortalecimiento.Tipo;
import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.IntentoDiagnostico;
import cl.ipss.misionia.entity.PracticaFortalecimiento;
import cl.ipss.misionia.entity.PracticaFortalecimiento.Nivel;
import cl.ipss.misionia.repository.IntentoDiagnosticoRepository;
import cl.ipss.misionia.repository.PracticaFortalecimientoRepository;
import cl.ipss.misionia.repository.UsuarioRepository;
import cl.ipss.misionia.service.IBancoFortalecimiento.ActividadAsignada;
import cl.ipss.misionia.service.IBancoFortalecimiento.Ejercicio;
import cl.ipss.misionia.service.DesafioPublicado.Opcion;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:misionia-practica-test",
    "spring.sql.init.mode=never",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "MISIONIA_DOCENTE_CORREO=",
    "MISIONIA_DOCENTE_CLAVE="
})
class FortalecimientoServiceTest {
    @Autowired IUsuarioService usuarios;
    @Autowired UsuarioRepository cuentas;
    @Autowired IIntentoDiagnosticoService diagnosticos;
    @Autowired IntentoDiagnosticoRepository intentos;
    @Autowired PracticaFortalecimientoRepository practicas;
    @Autowired IFortalecimientoService fortalecimiento;
    @Autowired IBancoFortalecimiento banco;
    @Autowired ObjectMapper json;

    @Test
    void conservaUnaRespuestaAnteEnviosSimultaneosYSeparaLasRondas() throws Exception {
        String correo = "practica-regresion@example.test";
        usuarios.registrarEstudiante("Estudiante de prueba", correo, "Clave-prueba-42");
        var id = completarDiagnostico(correo, Habilidad.RAZONAMIENTO_LOGICO, 0);
        var ejercicios = banco.seleccionar(Habilidad.RAZONAMIENTO_LOGICO, Nivel.INICIAL, List.of()).stream()
                .map(ActividadAsignada::ejercicio).toList();

        IFortalecimientoService.Estado practica;
        try (var ejecutor = Executors.newVirtualThreadPerTaskExecutor()) {
            var inicios = ejecutor.<IFortalecimientoService.Estado>invokeAll(List.of(
                    () -> fortalecimiento.iniciar(id, correo),
                    () -> fortalecimiento.iniciar(id, correo)));
            practica = inicios.getFirst().get();
            assertEquals(practica.id(), inicios.getLast().get().id());
            assertThrows(IllegalStateException.class, () -> fortalecimiento.responder(practica.id(), correo, 2, "fuente"));
            assertThrows(IllegalArgumentException.class, () -> fortalecimiento.responder(practica.id(), correo, 1, "D"));
            String alternativa = ejercicios.getFirst().aceptadas().getFirst();
            var respuestas = ejecutor.<IFortalecimientoService.Estado>invokeAll(List.of(
                    () -> fortalecimiento.responder(practica.id(), correo, 1, alternativa),
                    () -> fortalecimiento.responder(practica.id(), correo, 1, alternativa)));
            for (var respuesta : respuestas) {
                assertEquals(1, respuesta.get().respondidas());
                assertEquals(25, respuesta.get().puntaje());
            }
        }

        var evaluada = fortalecimiento.consultar(practica.id(), correo);
        assertEquals(practica.actividad(), evaluada.retroalimentacion().pregunta());
        assertEquals(ejercicios.getFirst().aceptadas().getFirst(), evaluada.retroalimentacion().respuesta());
        assertEquals(evaluada, fortalecimiento.responder(practica.id(), correo, 1, "A"));
        assertThrows(NoSuchElementException.class, () -> fortalecimiento.consultar(practica.id(), "otra@example.test"));
        IFortalecimientoService.Estado finalizada = practica;
        for (int i = 1; i < 4; i++) {
            var pregunta = fortalecimiento.consultar(practica.id(), correo).actividad();
            var respuesta = ejercicios.get(i).aceptadas().getFirst();
            finalizada = fortalecimiento.responder(practica.id(), correo, i + 1, respuesta);
            assertEquals(pregunta, finalizada.retroalimentacion().pregunta());
            assertEquals(respuesta, finalizada.retroalimentacion().respuesta());
            assertEquals(finalizada, fortalecimiento.consultar(practica.id(), correo));
            assertEquals(finalizada, fortalecimiento.responder(practica.id(), correo, i + 1, "reenvío"));
        }
        assertTrue(finalizada.completada());
        assertTrue(finalizada.insignia());
        assertEquals(100, finalizada.puntaje());
        assertEquals(0, diagnosticos.obtenerResultado(id, correo).puntajeJuego());

        IFortalecimientoService.Estado repeticion;
        try (var ejecutor = Executors.newVirtualThreadPerTaskExecutor()) {
            var repeticiones = ejecutor.<IFortalecimientoService.Estado>invokeAll(List.of(
                    () -> fortalecimiento.repetir(practica.id(), correo),
                    () -> fortalecimiento.repetir(practica.id(), correo)));
            repeticion = repeticiones.getFirst().get();
            assertEquals(repeticion.id(), repeticiones.getLast().get().id());
        }
        assertNotEquals(practica.id(), repeticion.id());
        assertEquals(0, repeticion.puntaje());
        assertEquals(repeticion.id(), fortalecimiento.repetir(practica.id(), correo).id());
        assertEquals(100, fortalecimiento.consultar(practica.id(), correo).puntaje());
    }

    @Test
    void completaLasVeinteCombinacionesConRetroalimentacionYTodosLosPuntajes() {
        String correo = "practica-cobertura@example.test";
        usuarios.registrarEstudiante("Estudiante de prueba", correo, "Clave-prueba-42");
        assertEquals(Nivel.INICIAL, Nivel.paraPorcentaje(39));
        assertEquals(Nivel.INTERMEDIO, Nivel.paraPorcentaje(40));
        assertEquals(Nivel.INTERMEDIO, Nivel.paraPorcentaje(69));
        assertEquals(Nivel.AVANZADO, Nivel.paraPorcentaje(70));
        assertEquals(Nivel.AVANZADO, Nivel.paraPorcentaje(99));
        assertEquals(Nivel.EXPERTO, Nivel.paraPorcentaje(100));
        for (Nivel nivel : Nivel.values()) {
            assertEquals(5, java.util.Arrays.stream(Habilidad.values())
                    .map(habilidad -> banco.seleccionar(habilidad, nivel, List.of()).getFirst().ejercicio().orientacion())
                    .distinct().count());
        }
        var puntajes = new HashSet<Integer>();
        for (Habilidad habilidad : Habilidad.values()) {
            var orientaciones = new HashSet<String>();
            for (Nivel nivel : Nivel.values()) {
                int correctasDiagnostico = List.of(1, 3, 4, 5).get(nivel.ordinal());
                var id = completarDiagnostico(correo, habilidad, correctasDiagnostico);
                var oficial = diagnosticos.obtenerResultado(id, correo);
                var estado = fortalecimiento.iniciar(id, correo);
                assertEquals(habilidad.getEtiqueta(), estado.habilidad());
                assertEquals(nivel.getEtiqueta(), estado.nivel());
                assertEquals(correctasDiagnostico * 20, estado.porcentajeInicial());
                orientaciones.add(estado.actividad().orientacion());
                var ejercicios = banco.seleccionar(habilidad, nivel, List.of()).stream()
                        .map(ActividadAsignada::ejercicio).toList();
                assertEquals(List.of(true, false, true, false),
                        ejercicios.stream().map(IBancoFortalecimiento.Ejercicio::esAlternativa).toList());
                assertEquals(4, ejercicios.stream().map(IBancoFortalecimiento.Ejercicio::consigna).distinct().count());
                int correctas = (habilidad.ordinal() + nivel.ordinal()) % 5;
                for (int i = 0; i < 4; i++) {
                    var ejercicio = ejercicios.get(i);
                    assertEquals(ejercicio.consigna(), estado.actividad().consigna());
                    var respuesta = i < correctas ? ejercicio.aceptadas().getLast()
                            : ejercicio.esAlternativa()
                                ? List.of("A", "B", "C").stream().filter(r -> !ejercicio.esCorrecta(r)).findFirst().orElseThrow()
                                : "respuesta equivocada";
                    estado = fortalecimiento.responder(estado.id(), correo, i + 1, respuesta);
                    assertEquals(i < correctas, estado.retroalimentacion().correcta());
                    assertEquals(ejercicio.explicacion(), estado.retroalimentacion().explicacion());
                }
                assertTrue(estado.completada());
                assertEquals(correctas == 4, estado.insignia());
                assertEquals(correctas * 25, estado.puntaje());
                puntajes.add(estado.puntaje());
                assertEquals(estado, fortalecimiento.consultar(estado.id(), correo));
                assertEquals(oficial, diagnosticos.obtenerResultado(id, correo));
            }
            assertEquals(4, orientaciones.size());
        }
        assertEquals(new HashSet<>(List.of(0, 25, 50, 75, 100)), puntajes);
    }

    @Test
    void recorreOchoActividadesSinRepetirLaCombinacionYConUsoEquilibrado() {
        String correo = "practica-rotacion@example.test";
        usuarios.registrarEstudiante("Estudiante de prueba", correo, "Clave-prueba-42");
        var id = completarDiagnostico(correo, Habilidad.PENSAMIENTO_CRITICO, 0);
        var resultadoDiagnostico = diagnosticos.obtenerResultado(id, correo);
        var activas = banco.listar(null, null, null, true);
        assertEquals(4, activas.stream().filter(a -> a.tipo() == Tipo.ALTERNATIVA).count());
        assertEquals(4, activas.stream().filter(a -> a.tipo() == Tipo.COMPLETAR).count());
        assertEquals(72, banco.listar(null, null, null, false).size());
        var idsActivas = activas.stream().map(a -> a.id()).collect(Collectors.toSet());

        var practica = fortalecimiento.iniciar(id, correo);
        Set<Long> anterior = Set.of();
        var usos = new HashMap<Long, Integer>();
        var combinaciones = new HashSet<Set<Long>>();
        var finalizadas = new ArrayList<IFortalecimientoService.Estado>();
        var contenidoGuardado = new HashMap<UUID, String>();
        for (int ronda = 1; ronda <= 8; ronda++) {
            assertEquals(ronda, practica.ronda());
            assertEquals(0, practica.puntaje());
            String contenido = contenidoDe(practica.id());
            List<ActividadAsignada> asignadas = json.readValue(contenido, new TypeReference<>() {});
            var seleccion = asignadas.stream().map(ActividadAsignada::idBanco).collect(Collectors.toSet());
            assertEquals(4, seleccion.size());
            assertTrue(idsActivas.containsAll(seleccion));
            assertNotEquals(anterior, seleccion);
            if (ronda == 2) {
                assertTrue(Collections.disjoint(anterior, seleccion));
            }
            combinaciones.add(seleccion);
            seleccion.forEach(actividad -> usos.merge(actividad, 1, Integer::sum));
            if (ronda % 2 == 0) {
                assertEquals(8, usos.size());
                int usosPorActividad = ronda / 2;
                assertTrue(usos.values().stream().allMatch(uso -> uso == usosPorActividad));
            }
            var ejercicios = asignadas.stream().map(ActividadAsignada::ejercicio).toList();
            assertEquals(List.of(true, false, true, false), ejercicios.stream().map(Ejercicio::esAlternativa).toList());
            practica = completarRonda(practica, correo, ejercicios);
            assertEquals(100, practica.puntaje());
            assertEquals(4, practica.respondidas());
            finalizadas.add(practica);
            contenidoGuardado.put(practica.id(), contenido);
            anterior = seleccion;
            if (ronda < 8) {
                practica = fortalecimiento.repetir(practica.id(), correo);
            }
        }
        assertTrue(combinaciones.size() > 2);
        for (var finalizada : finalizadas) {
            assertEquals(finalizada, fortalecimiento.consultar(finalizada.id(), correo));
            assertEquals(contenidoGuardado.get(finalizada.id()), contenidoDe(finalizada.id()));
            assertEquals(finalizada, fortalecimiento.responder(finalizada.id(), correo, 4, "reenvío"));
        }
        assertEquals(resultadoDiagnostico, diagnosticos.obtenerResultado(id, correo));
    }

    @Test
    void unaRondaAnteriorSinIdentificadoresConservaSusRespuestasYUsaLaOtraMitadAlRepetir() {
        String correo = "practica-anterior@example.test";
        usuarios.registrarEstudiante("Estudiante de prueba", correo, "Clave-prueba-42");
        var id = completarDiagnostico(correo, Habilidad.RAZONAMIENTO_LOGICO, 0);
        var ejercicios = banco.seleccionar(Habilidad.RAZONAMIENTO_LOGICO, Nivel.INICIAL, List.of()).stream()
                .map(ActividadAsignada::ejercicio).toList();
        String contenidoAnterior = json.writeValueAsString(ejercicios);
        var practicaAnterior = practicas.save(new PracticaFortalecimiento(cuentas.findByCorreo(correo).orElseThrow(),
                intentos.findById(id).orElseThrow(), Habilidad.RAZONAMIENTO_LOGICO, 0, Nivel.INICIAL, 1, contenidoAnterior));

        var resultadoAnterior = completarRonda(fortalecimiento.consultar(practicaAnterior.getId(), correo), correo, ejercicios);
        assertEquals(100, resultadoAnterior.puntaje());
        var repeticion = fortalecimiento.repetir(practicaAnterior.getId(), correo);
        List<ActividadAsignada> nuevas = json.readValue(contenidoDe(repeticion.id()), new TypeReference<>() {});
        assertTrue(Collections.disjoint(ejercicios.stream().map(Ejercicio::consigna).toList(),
                nuevas.stream().map(a -> a.ejercicio().consigna()).toList()));
        assertEquals(contenidoAnterior, contenidoDe(practicaAnterior.getId()));
        assertEquals(resultadoAnterior, fortalecimiento.consultar(practicaAnterior.getId(), correo));
    }

    private String contenidoDe(UUID id) {
        return practicas.findById(id).orElseThrow().getActividadesJson();
    }

    private IFortalecimientoService.Estado completarRonda(IFortalecimientoService.Estado practica, String correo,
            List<Ejercicio> ejercicios) {
        for (int i = 0; i < ejercicios.size(); i++) {
            var ejercicio = ejercicios.get(i);
            assertEquals(ejercicio.consigna(), practica.actividad().consigna());
            practica = fortalecimiento.responder(practica.id(), correo, i + 1, ejercicio.aceptadas().getFirst());
        }
        return practica;
    }

    private UUID completarDiagnostico(String correo, Habilidad habilidad, int correctas) {
        var opciones = List.of(new Opcion("A", "Correcta"), new Opcion("B", "Incorrecta"));
        var desafios = IntStream.range(0, 5).mapToObj(i ->
                new DesafioPublicado(i + 9, "Prueba", "Enunciado", opciones, "A",
                        "", "", "", 350, habilidad, null)).toList();
        var estudiante = cuentas.findByCorreo(correo).orElseThrow();
        var id = intentos.save(new IntentoDiagnostico(json.writeValueAsString(desafios), estudiante)).getId();
        var respuestas = IntStream.range(0, 5).mapToObj(i ->
                new IIntentoDiagnosticoService.Seleccion(i + 9, i < correctas ? "A" : "B")).toList();
        respuestas.forEach(seleccion -> diagnosticos.confirmar(id, correo, seleccion));
        return id;
    }
}
