package cl.ipss.misionia.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import cl.ipss.misionia.entity.IntentoDiagnostico;
import cl.ipss.misionia.entity.RespuestaIntento;
import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.Rol;
import cl.ipss.misionia.entity.Usuario;
import cl.ipss.misionia.repository.DesafioRepository;
import cl.ipss.misionia.repository.IntentoDiagnosticoRepository;
import cl.ipss.misionia.repository.RespuestaIntentoRepository;
import cl.ipss.misionia.repository.UsuarioRepository;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:misionia-seguridad-diagnostico-test",
    "spring.sql.init.mode=always",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "MISIONIA_DOCENTE_CORREO=",
    "MISIONIA_DOCENTE_CLAVE="
})
class SeguridadDiagnosticoTest {
    @Autowired WebApplicationContext web;
    @Autowired Filter springSecurityFilterChain;
    @Autowired ObjectMapper json;
    @Autowired UsuarioRepository cuentas;
    @Autowired DesafioRepository banco;
    @Autowired IntentoDiagnosticoRepository intentos;
    @Autowired RespuestaIntentoRepository respuestas;
    @Autowired IIntentoDiagnosticoService diagnosticos;
    @Autowired IDesafioService desafios;

    @Test
    void confirmaEnOrdenSinExponerSolucionesPendientesYConservaInformes() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(springSecurityFilterChain).build();
        var alumno = cuentas.save(new Usuario("Estudiante de prueba", "seguridad@example.test", "sin-login", Rol.ESTUDIANTE));
        var sesion = sesion(alumno.getCorreo(), Rol.ESTUDIANTE);
        var ajena = sesion("ajena@example.test", Rol.ESTUDIANTE);
        var docente = sesion("docente@example.test", Rol.DOCENTE);

        String pagina = mvc.perform(get("/diagnostico").session(sesion)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        sinSoluciones(pagina);
        var csrf = Pattern.compile("name=\"csrf-token\" content=\"([^\"]+)\"").matcher(pagina);
        assertTrue(csrf.find());
        String token = csrf.group(1);

        String listado = mvc.perform(get("/api/desafios/diagnostico").session(sesion))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].opciones").isArray())
                .andReturn().getResponse().getContentAsString();
        sinSoluciones(listado);
        mvc.perform(post("/api/intentos").session(sesion)).andExpect(status().isForbidden());
        String inicio = mvc.perform(post("/api/intentos").session(sesion).header("X-CSRF-TOKEN", token))
                .andExpect(status().isCreated()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.desafios.length()").value(8)).andExpect(jsonPath("$.respuestas").isEmpty())
                .andReturn().getResponse().getContentAsString();
        sinSoluciones(inicio);
        UUID id = UUID.fromString(json.readTree(inicio).get("intentoId").asString());
        var publicados = banco.findAllByActivoTrueAndPublicadoDiagnosticoTrueOrderByOrdenDiagnosticoAsc();
        var primera = publicados.getFirst();
        String clave = primera.getRespuestaCorrecta();
        String alternativa = clave.equals("A") ? "B" : "A";
        mvc.perform(get("/api/intentos/{id}", id).session(ajena)).andExpect(status().isNotFound());
        mvc.perform(get("/api/intentos/{id}", id).session(docente)).andExpect(status().isForbidden());
        mvc.perform(get("/api/intentos/{id}/resultado", id).session(sesion)).andExpect(status().isNotFound());
        mvc.perform(post("/api/intentos/{id}/respuestas", id).session(sesion).contentType("application/json")
                .content(payload(primera.getOrdenDiagnostico(), clave))).andExpect(status().isForbidden());
        mvc.perform(post("/api/intentos/{id}/respuestas", id).session(ajena).header("X-CSRF-TOKEN", csrf(mvc, ajena))
                .contentType("application/json").content(payload(primera.getOrdenDiagnostico(), clave)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/intentos/{id}/finalizar", id).session(sesion).header("X-CSRF-TOKEN", token)
                .contentType("application/json").content("[]")).andExpect(status().isNotFound());
        mvc.perform(confirmar(id, sesion, token, publicados.get(1).getOrdenDiagnostico(), "A"))
                .andExpect(status().isConflict());
        mvc.perform(confirmar(id, sesion, token, 999, "A")).andExpect(status().isBadRequest());

        // Una edicion posterior del banco se aplica a nuevos intentos, no a la instantanea.
        String feedback = primera.getFeedbackCorrecto();
        var edicion = desafios.formulario(primera.getId());
        edicion.setRespuestaCorrecta(alternativa);
        edicion.setFeedbackCorrecto("Retroalimentacion modificada tras iniciar");
        DocentePruebas.crearSiFalta(cuentas, "docente@example.test");
        try (var contexto = DocentePruebas.activar("docente@example.test")) {
            desafios.actualizar(primera.getId(), edicion);
        }
        assertEquals(alternativa, desafios.obtener(primera.getId()).respuestaCorrecta());

        // Dos confirmaciones simultaneas modelan el reenvio cuando se pierde la primera respuesta.
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var peticion = (java.util.concurrent.Callable<String>) () -> mvc.perform(
                    confirmar(id, sesion, token, primera.getOrdenDiagnostico(), clave))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.respuesta.correcta").value(true))
                    .andExpect(jsonPath("$.respuesta.opcionCorrecta").value(clave))
                    .andExpect(jsonPath("$.respuesta.explicacion").value(feedback))
                    .andExpect(jsonPath("$.marcador.puntaje").value(350))
                    .andExpect(jsonPath("$.marcador.porcentaje").value(12))
                    .andReturn().getResponse().getContentAsString();
            var procesos = executor.invokeAll(List.of(peticion, peticion));
            assertEquals(procesos.getFirst().get(), procesos.getLast().get());
        }
        assertEquals(1, respuestas.findAllByIntentoIdOrderByOrdenDesafioAsc(id).size());
        mvc.perform(confirmar(id, sesion, token, primera.getOrdenDiagnostico(), alternativa))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/intentos").session(sesion).header("X-CSRF-TOKEN", token))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.intentoId").value(id.toString()))
                .andExpect(jsonPath("$.respuestas.length()").value(1))
                .andExpect(jsonPath("$.desafios[*].respuestaCorrecta").isEmpty());

        var segunda = publicados.get(1);
        mvc.perform(confirmar(id, sesion, token, segunda.getOrdenDiagnostico(),
                segunda.getRespuestaCorrecta().equals("A") ? "B" : "A"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.respuesta.correcta").value(false))
                .andExpect(jsonPath("$.respuesta.explicacion").isNotEmpty())
                .andExpect(jsonPath("$.marcador.racha").value(0));

        for (var desafio : publicados.subList(2, publicados.size())) {
            mvc.perform(confirmar(id, sesion, token, desafio.getOrdenDiagnostico(), desafio.getRespuestaCorrecta()))
                    .andExpect(status().isOk());
        }
        assertEquals(8, respuestas.findAllByIntentoIdOrderByOrdenDesafioAsc(id).size());
        mvc.perform(get("/api/intentos/{id}/resultado", id).session(sesion))
                .andExpect(status().isOk()).andExpect(jsonPath("$.desafios").doesNotExist())
                .andExpect(jsonPath("$.respuestasCorrectas").value(7)).andExpect(jsonPath("$.puntajeJuego").value(2450))
                .andExpect(jsonPath("$.mejorRacha").value(6)).andExpect(jsonPath("$.indicadores.length()").value(5));
        var ultima = publicados.getLast();
        mvc.perform(confirmar(id, sesion, token, ultima.getOrdenDiagnostico(), ultima.getRespuestaCorrecta()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.completado").value(true))
                .andExpect(jsonPath("$.marcador.puntaje").value(2450));
        assertEquals(8, respuestas.findAllByIntentoIdOrderByOrdenDesafioAsc(id).size());

        mvc.perform(get("/admin/resultados/{id}", alumno.getId()).session(docente))
                .andExpect(status().isOk()).andExpect(model().attributeExists("detalle"));
        var informe = mvc.perform(get("/admin/informes/diagnostico").session(docente)
                .param("estudiante", alumno.getId().toString())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(informe.contains("2450 / 2800"));
        mvc.perform(get("/admin/informes/diagnostico/pdf").session(docente).param("estudiante", alumno.getId().toString()))
                .andExpect(status().isOk()).andExpect(content().contentType("application/pdf"));
        mvc.perform(get("/admin/informes/diagnostico").session(sesion).param("estudiante", alumno.getId().toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    void conservaResultadosDeIntentosSinInstantaneaSinAtribuirlesLasSolucionesActuales() {
        var alumno = cuentas.save(new Usuario("Historico ficticio", "historico@example.test", "sin-login", Rol.ESTUDIANTE));
        var intento = new IntentoDiagnostico(null, alumno);
        intento.completar(350, 1, 1, Map.of(Habilidad.PENSAMIENTO_CRITICO, 2, Habilidad.RAZONAMIENTO_LOGICO, 1));
        UUID id = intentos.save(intento).getId();
        respuestas.save(new RespuestaIntento(intento, 1, "B", true));

        var oficial = diagnosticos.obtenerResultado(id, alumno.getCorreo());
        assertEquals(350, oficial.puntajeJuego());
        assertEquals(1, oficial.respuestasCorrectas());
        var estado = diagnosticos.obtenerEstado(id, alumno.getCorreo());
        assertTrue(estado.completado());
        assertEquals("B", estado.respuestas().getFirst().opcionSeleccionada());
        assertNull(estado.respuestas().getFirst().opcionCorrecta());
        assertNull(estado.respuestas().getFirst().explicacion());
    }

    private void sinSoluciones(String contenido) {
        for (String campo : List.of("respuestaCorrecta", "opcionCorrecta", "feedbackCorrecto",
                "feedbackIncorrecto", "desafiosJson", "mensajeNia", "\"explicacion\"")) {
            assertFalse(contenido.contains(campo), campo);
        }
    }

    private String csrf(MockMvc mvc, MockHttpSession sesion) throws Exception {
        var pagina = mvc.perform(get("/diagnostico").session(sesion)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var csrf = Pattern.compile("name=\"csrf-token\" content=\"([^\"]+)\"").matcher(pagina);
        assertTrue(csrf.find());
        return csrf.group(1);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder confirmar(
            UUID id, MockHttpSession sesion, String token, int orden, String opcion) {
        return post("/api/intentos/{id}/respuestas", id).session(sesion).header("X-CSRF-TOKEN", token)
                .contentType("application/json").content(payload(orden, opcion));
    }

    private String payload(int orden, String opcion) {
        return json.writeValueAsString(Map.of("ordenDesafio", orden, "opcionSeleccionada", opcion));
    }

    private MockHttpSession sesion(String correo, Rol rol) {
        var sesion = new MockHttpSession(web.getServletContext());
        var contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                correo, "", AuthorityUtils.createAuthorityList("ROLE_" + rol.name())));
        sesion.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, contexto);
        return sesion;
    }
}
