package cl.ipss.misionia.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.servlet.Filter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.IntentoDiagnostico;
import cl.ipss.misionia.entity.PracticaFortalecimiento;
import cl.ipss.misionia.entity.Rol;
import cl.ipss.misionia.entity.Usuario;
import cl.ipss.misionia.repository.IntentoDiagnosticoRepository;
import cl.ipss.misionia.repository.PracticaFortalecimientoRepository;
import cl.ipss.misionia.repository.UsuarioRepository;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:misionia-campus-test",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.sql.init.mode=always",
    "MISIONIA_DOCENTE_CORREO=",
    "MISIONIA_DOCENTE_CLAVE="
})
class CampusServiceTest {
    @Autowired ICampusService campus;
    @Autowired UsuarioRepository usuarios;
    @Autowired IntentoDiagnosticoRepository intentos;
    @Autowired PracticaFortalecimientoRepository practicas;
    @Autowired WebApplicationContext web;
    @Autowired Filter springSecurityFilterChain;
    @Autowired IIntentoDiagnosticoService diagnosticos;
    @Autowired ObjectMapper json;

    @Test
    void estudianteSinDiagnosticoTieneValoresDeRespaldo() {
        var estudiante = estudiante("Sin diagnóstico");
        assertEquals(new ResumenCampus(estudiante.getNombre(), null, null, false, false),
                campus.consultar(estudiante.getCorreo()));
        assertEquals(new ResumenCampus("Explorador", null, null, false, false),
                campus.consultar("sin-registro@example.test"));
    }

    @Test
    void eligeElUltimoDiagnosticoCompletadoAunqueExistaUnIntentoAbierto() {
        var estudiante = estudiante("Diagnóstico completado");
        var anterior = new IntentoDiagnostico("[]", estudiante);
        anterior.completar(0, 0, 0, Map.of());
        ReflectionTestUtils.setField(anterior, "fechaFin", LocalDateTime.of(2025, 1, 1, 0, 0));
        intentos.save(anterior);
        var ultimo = diagnostico(estudiante);
        var pendiente = intentos.save(new IntentoDiagnostico("[]", estudiante));
        assertEquals(new ResumenCampus(estudiante.getNombre(), ultimo.getId(), pendiente.getId(), false, false),
                campus.consultar(estudiante.getCorreo()));
    }

    @Test
    void fortalecimientoPendienteDistingueUnaRondaVaciaDeUnaConRespuestas() {
        var estudiante = estudiante("Fortalecimiento pendiente");
        var diagnostico = diagnostico(estudiante);
        practica(estudiante, diagnostico, 1, 0);
        assertEquals(new ResumenCampus(estudiante.getNombre(), diagnostico.getId(), null, false, false),
                campus.consultar(estudiante.getCorreo()));
        practica(estudiante, diagnostico, 2, 1);
        assertEquals(new ResumenCampus(estudiante.getNombre(), diagnostico.getId(), null, true, false),
                campus.consultar(estudiante.getCorreo()));
    }

    @Test
    void fortalecimientoCompletadoMarcaAmbosIndicadores() {
        var estudiante = estudiante("Fortalecimiento completado");
        var diagnostico = diagnostico(estudiante);
        practica(estudiante, diagnostico, 1, PracticaFortalecimiento.TOTAL_ACTIVIDADES);
        assertEquals(new ResumenCampus(estudiante.getNombre(), diagnostico.getId(), null, true, true),
                campus.consultar(estudiante.getCorreo()));
    }

    @Test
    void rondaAnteriorCompletadaCuentaComoRealizadaConOtraRondaEnCurso() {
        var estudiante = estudiante("Ronda en curso");
        var diagnostico = diagnostico(estudiante);
        practica(estudiante, diagnostico, 1, PracticaFortalecimiento.TOTAL_ACTIVIDADES);
        practica(estudiante, diagnostico, 2, 0);
        assertEquals(new ResumenCampus(estudiante.getNombre(), diagnostico.getId(), null, true, false),
                campus.consultar(estudiante.getCorreo()));
    }

    @Test
    void campusUsaElPropietarioAutenticadoYExcluyePracticasAjenas() throws Exception {
        var estudiante = estudiante("Propietario");
        var otro = estudiante("Otro estudiante");
        var propio = diagnostico(estudiante);
        var ajeno = diagnostico(otro);
        intentos.save(new IntentoDiagnostico("[]", otro));
        practica(otro, ajeno, 1, PracticaFortalecimiento.TOTAL_ACTIVIDADES);
        practica(otro, propio, 2, PracticaFortalecimiento.TOTAL_ACTIVIDADES);
        assertEquals(new ResumenCampus(estudiante.getNombre(), propio.getId(), null, false, false),
                campus.consultar(estudiante.getCorreo()));

        mvc().perform(get("/ruta").param("vista", "campus").param("correo", otro.getCorreo())
                        .param("diagnostico", ajeno.getId().toString()).session(sesion(estudiante)))
                .andExpect(status().isOk()).andExpect(view().name("campus"))
                .andExpect(model().attribute("estudiante", estudiante.getNombre()))
                .andExpect(model().attribute("diagnosticoId", propio.getId()))
                .andExpect(model().attribute("practicaRealizada", false))
                .andExpect(model().attribute("practicaCompletada", false));
    }

    @Test
    void sinDiagnosticoOfreceComenzarYDeshabilitaResultados() throws Exception {
        var estudiante = estudiante("Inicio");
        var pagina = campus(mvc(), sesion(estudiante));
        verificarAccion(pagina, "campusAccionDiagnostico", "/diagnostico", "COMENZAR");
        verificarResultadosDeshabilitados(pagina);
        assertNull(campus.consultar(estudiante.getCorreo()).diagnosticoPendienteId());
    }

    @Test
    void diagnosticoIncompletoContinuaElMismoIntentoConSusRespuestas() throws Exception {
        var estudiante = estudiante("En curso");
        var intento = diagnosticos.crear(estudiante.getCorreo());
        var pregunta = intento.desafios().getFirst();
        diagnosticos.confirmar(intento.intentoId(), estudiante.getCorreo(),
                new IIntentoDiagnosticoService.Seleccion(pregunta.orden(), pregunta.opciones().getFirst().id()));

        var mvc = mvc();
        var sesion = sesion(estudiante);
        var pagina = campus(mvc, sesion);
        verificarAccion(pagina, "campusAccionDiagnostico", "/diagnostico?intento=" + intento.intentoId(), "CONTINUAR");
        verificarResultadosDeshabilitados(pagina);
        mvc.perform(get("/api/intentos/{id}", intento.intentoId()).session(sesion))
                .andExpect(status().isOk()).andExpect(jsonPath("$.marcador.respondidas").value(1));
    }

    @Test
    void completadoPermiteVerSuResultadoYRepetirSinPerderlo() throws Exception {
        var estudiante = estudiante("Repetición");
        var anterior = diagnosticos.crear(estudiante.getCorreo());
        for (var pregunta : anterior.desafios()) {
            diagnosticos.confirmar(anterior.intentoId(), estudiante.getCorreo(),
                    new IIntentoDiagnosticoService.Seleccion(pregunta.orden(), pregunta.opciones().getFirst().id()));
        }
        var mvc = mvc();
        var sesion = sesion(estudiante);
        var pagina = campus(mvc, sesion);
        var perfil = "/perfil?diagnostico=" + anterior.intentoId();
        verificarAccion(pagina, "campusAccionDiagnostico", "/diagnostico", "REPETIR");
        verificarAccion(pagina, "campusAccionResultados", perfil, "VER RESULTADOS");
        mvc.perform(get(perfil).session(sesion)).andExpect(status().isOk()).andExpect(view().name("perfil"));
        mvc.perform(get("/api/intentos/{id}/resultado", anterior.intentoId()).session(sesion)).andExpect(status().isOk());
        assertNull(campus.consultar(estudiante.getCorreo()).diagnosticoPendienteId());

        var entrada = mvc.perform(get("/diagnostico").session(sesion)).andExpect(status().isOk()).andReturn();
        var csrf = (CsrfToken) entrada.getRequest().getAttribute(CsrfToken.class.getName());
        var respuesta = mvc.perform(post("/api/intentos").session(sesion)
                        .header(csrf.getHeaderName(), csrf.getToken()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.completado").value(false)).andReturn();
        var nuevo = UUID.fromString(json.readTree(respuesta.getResponse().getContentAsString())
                .get("intentoId").asString());
        assertNotEquals(anterior.intentoId(), nuevo);

        var conAmbos = campus(mvc, sesion);
        verificarAccion(conAmbos, "campusAccionDiagnostico", "/diagnostico?intento=" + nuevo, "CONTINUAR");
        verificarAccion(conAmbos, "campusAccionResultados", perfil, "VER RESULTADOS");
        mvc.perform(get("/api/intentos/{id}/resultado", anterior.intentoId()).session(sesion)).andExpect(status().isOk());
    }

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(web).addFilters(springSecurityFilterChain).build();
    }

    private MockHttpSession sesion(Usuario estudiante) {
        var contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                estudiante.getCorreo(), null, AuthorityUtils.createAuthorityList("ROLE_ESTUDIANTE")));
        var sesion = new MockHttpSession();
        sesion.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, contexto);
        return sesion;
    }

    private MvcResult campus(MockMvc mvc, MockHttpSession sesion) throws Exception {
        return mvc.perform(get("/ruta").param("vista", "campus").session(sesion))
                .andExpect(status().isOk()).andExpect(view().name("campus")).andReturn();
    }

    private void verificarAccion(MvcResult pagina, String id, String ruta, String texto) throws Exception {
        String enlace = "<a\\b(?=[^>]*id=\"" + id + "\")(?=[^>]*href=\"" + Pattern.quote(ruta)
                + "\")[^>]*>" + texto + "</a>";
        assertTrue(Pattern.compile(enlace).matcher(pagina.getResponse().getContentAsString()).find(),
                id + " debe mostrar " + texto + " y dirigir a " + ruta);
    }

    private void verificarResultadosDeshabilitados(MvcResult pagina) throws Exception {
        var html = pagina.getResponse().getContentAsString();
        assertTrue(Pattern.compile("<button\\b(?=[^>]*id=\"campusAccionResultados\")(?=[^>]*\\bdisabled\\b)"
                + "[^>]*>VER RESULTADOS</button>").matcher(html).find());
        assertTrue(html.contains("Completa el diagnóstico para ver tus resultados."));
    }

    @Test
    void losDiezControladoresNoReferencianRepositorios() throws Exception {
        var paquete = Path.of("src/main/java/cl/ipss/misionia/controller");
        List<Path> controladores;
        try (var archivos = Files.walk(paquete)) {
            controladores = archivos.filter(path -> path.toString().endsWith("Controller.java")).toList();
        }
        assertEquals(10, controladores.size());
        for (var controlador : controladores) {
            assertFalse(Files.readString(controlador).contains("cl.ipss.misionia.repository"),
                    controlador.toString());
        }
    }

    private Usuario estudiante(String nombre) {
        return usuarios.save(new Usuario(nombre, UUID.randomUUID() + "@example.test", "sin-login", Rol.ESTUDIANTE));
    }

    private IntentoDiagnostico diagnostico(Usuario propietario) {
        var intento = new IntentoDiagnostico("[]", propietario);
        intento.completar(0, 0, 0, Map.of());
        return intentos.save(intento);
    }

    private void practica(Usuario propietario, IntentoDiagnostico diagnostico, int ronda, int respuestas) {
        var practica = new PracticaFortalecimiento(propietario, diagnostico,
                Habilidad.RAZONAMIENTO_LOGICO, 0, PracticaFortalecimiento.Nivel.INICIAL, ronda, "[]");
        for (int i = 0; i < respuestas; i++) {
            practica.registrarRespuesta("A", true);
        }
        practicas.save(practica);
    }
}
