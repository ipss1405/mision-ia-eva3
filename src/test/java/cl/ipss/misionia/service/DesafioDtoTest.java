package cl.ipss.misionia.service;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.instanceOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.BindingResult;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import cl.ipss.misionia.dto.DesafioDocenteVista;
import cl.ipss.misionia.dto.DesafioFormulario;
import cl.ipss.misionia.entity.Rol;
import cl.ipss.misionia.entity.Usuario;
import cl.ipss.misionia.repository.UsuarioRepository;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:misionia-dto-test",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.sql.init.mode=always",
    "MISIONIA_DOCENTE_CORREO=",
    "MISIONIA_DOCENTE_CLAVE="
})
class DesafioDtoTest {
    private static final String BANCO = "/admin/desafios";

    @Autowired WebApplicationContext web;
    @Autowired Filter springSecurityFilterChain;
    @Autowired ObjectMapper json;
    @Autowired IDesafioService desafios;
    @Autowired IIntentoDiagnosticoService diagnosticos;
    @Autowired IFortalecimientoService fortalecimiento;
    @Autowired UsuarioRepository usuarios;

    private MockMvc mvc;
    private MockHttpSession docente;

    @BeforeEach
    void prepararMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(springSecurityFilterChain).build();
        DocentePruebas.crearSiFalta(usuarios, "docente-dto@example.test");
        docente = sesion("docente-dto@example.test", Rol.DOCENTE);
    }

    @Test
    void creaYEditaConDtoSinVincularIdNiEstado() throws Exception {
        mvc.perform(get(BANCO + "/nuevo").session(docente)).andExpect(status().isOk())
                .andExpect(model().attribute("desafio", instanceOf(DesafioFormulario.class)));
        var csrf = csrfDocente();
        mvc.perform(formulario(BANCO, "Alta con DTO", csrf).param("id", "99999").param("activo", "false"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("mensaje", "Desafío creado correctamente."));
        var creado = desafios.listarTodos().stream().filter(d -> d.titulo().equals("Alta con DTO"))
                .findFirst().orElseThrow();
        assertTrue(creado.activo());
        assertFalse(creado.id().equals(99999L));
        var ruta = BANCO + "/" + creado.id();
        mvc.perform(post(ruta + "/estado").session(docente).param("_csrf", csrf).param("activo", "false"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(formulario(ruta, "Edición con DTO", csrf).param("id", "99999").param("activo", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("mensaje", "Cambios guardados correctamente."));
        var actualizado = desafios.obtener(creado.id());
        assertEquals(creado.id(), actualizado.id());
        assertEquals("Edición con DTO", actualizado.titulo());
        assertFalse(actualizado.activo());

        mvc.perform(get(ruta + "/editar").session(docente)).andExpect(status().isOk())
                .andExpect(model().attribute("idEdicion", creado.id()))
                .andExpect(model().attribute("desafio", instanceOf(DesafioFormulario.class)));
        mvc.perform(get(ruta).session(docente)).andExpect(status().isOk())
                .andExpect(model().attribute("desafio", instanceOf(DesafioDocenteVista.class)));
        mvc.perform(get(BANCO).session(docente)).andExpect(status().isOk())
                .andExpect(model().attribute("desafios", everyItem(instanceOf(DesafioDocenteVista.class))));
        mvc.perform(get(BANCO + "/99999").session(docente)).andExpect(status().isNotFound())
                .andExpect(model().attribute("desafios", everyItem(instanceOf(DesafioDocenteVista.class))));
    }

    @Test
    void conservaLosMensajesDeFormularioYDePublicacion() throws Exception {
        var csrf = csrfDocente();
        var invalido = mvc.perform(formulario(BANCO, "", csrf, "C", "350")).andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("desafio", "titulo", "respuestaDisponible")).andReturn();
        mensaje(invalido, "titulo", "Ingresa un título.");
        mensaje(invalido, "respuestaDisponible", "La alternativa correcta debe tener texto.");
        var ordenOcupado = mvc.perform(formulario(BANCO, "Orden ocupado", csrf)
                        .param("publicadoDiagnostico", "true").param("ordenDiagnostico", "1"))
                .andExpect(status().isOk()).andReturn();
        mensaje(ordenOcupado, "ordenDiagnostico", "Ya hay un desafío publicado en esa posición.");
        var puntajeInvalido = mvc.perform(formulario(BANCO, "Puntaje inválido", csrf, "A", "300")
                        .param("publicadoDiagnostico", "true").param("ordenDiagnostico", "9"))
                .andExpect(status().isOk()).andReturn();
        mensaje(puntajeInvalido, "puntajeJuego", "Cada desafío publicado otorga 350 puntos.");
    }

    @Test
    void conservaLasOchoMisionesDePreparacionYElContratoPublicoDelBanco() throws Exception {
        try (var recurso = new ClassPathResource("diagnostico/banco-inicial.json").getInputStream()) {
            List<DesafioFormulario> semilla = json.readValue(recurso, new TypeReference<>() {});
            assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8),
                    semilla.stream().map(DesafioFormulario::getOrdenDiagnostico).toList());
            assertTrue(semilla.stream().allMatch(d -> d.isPublicadoDiagnostico()
                    && d.isRespuestaDisponible() && d.getPuntajeJuego() == 350));
        }
        var estudiante = sesion("estudiante-dto@example.test", Rol.ESTUDIANTE);
        var csrf = csrfDocente();
        mvc.perform(formulario(BANCO, "Misión publicada por DTO", csrf)
                        .param("publicadoDiagnostico", "true").param("ordenDiagnostico", "9"))
                .andExpect(status().is3xxRedirection());
        var publicada = desafios.listarTodos().stream().filter(d -> d.titulo().equals("Misión publicada por DTO"))
                .findFirst().orElseThrow();
        try {
            var banco = cuerpo(mvc.perform(get("/api/desafios/diagnostico").session(estudiante))
                    .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store")).andReturn());
            assertEquals(9, banco.size());
            for (int i = 0; i < banco.size(); i++) {
                var pregunta = banco.get(i);
                assertEquals(i + 1, pregunta.get("orden").asInt());
                assertEquals(Set.of("orden", "titulo", "enunciado", "opciones"), campos(pregunta));
                for (var opcion : pregunta.get("opciones")) {
                    assertEquals(Set.of("id", "texto"), campos(opcion));
                }
            }
        } finally {
            try (var sesion = DocentePruebas.activar("docente-dto@example.test")) {
            desafios.cambiarEstado(publicada.id(), false);
            }
        }
    }

    @Test
    void conservaElJsonEstudiantilSinCapturasSolucionesPendientesNiHashes() throws Exception {
        var correo = "contrato-" + UUID.randomUUID() + "@example.test";
        var marcaHash = "hash-ficticio-no-exponer";
        usuarios.save(new Usuario("Estudiante DTO", correo, marcaHash, Rol.ESTUDIANTE));
        var estudiante = sesion(correo, Rol.ESTUDIANTE);
        var intento = diagnosticos.crear(correo);

        var pendiente = cuerpo(mvc.perform(get("/api/intentos/{id}", intento.intentoId()).session(estudiante))
                .andExpect(status().isOk()).andReturn());
        assertEquals(Set.of("intentoId", "desafios", "respuestas", "marcador", "completado"), campos(pendiente));
        assertTrue(pendiente.get("respuestas").isEmpty());
        for (var pregunta : pendiente.get("desafios")) {
            assertEquals(Set.of("orden", "titulo", "enunciado", "opciones"), campos(pregunta));
        }

        for (var pregunta : intento.desafios()) {
            diagnosticos.confirmar(intento.intentoId(), correo, new IIntentoDiagnosticoService.Seleccion(
                    pregunta.orden(), pregunta.opciones().getFirst().id()));
        }
        var resultado = cuerpo(mvc.perform(get("/api/intentos/{id}/resultado", intento.intentoId()).session(estudiante))
                .andExpect(status().isOk()).andReturn());
        assertEquals(Set.of("respuestasCorrectas", "puntajeJuego", "mejorRacha", "puntajeMaximo", "indicadores",
                "fortaleza", "prioridad", "equilibrado", "respuestas"), campos(resultado));

        var practica = fortalecimiento.iniciar(intento.intentoId(), correo);
        var estado = cuerpo(mvc.perform(get("/api/fortalecimiento/{id}", practica.id()).session(estudiante))
                .andExpect(status().isOk()).andReturn());
        assertEquals(Set.of("id", "diagnosticoId", "habilidad", "porcentajeInicial", "nivel", "ronda", "respondidas",
                "totalActividades", "puntaje", "puntajeMaximo", "completada", "insignia", "resultado",
                "actividad", "retroalimentacion"), campos(estado));
        assertEquals(Set.of("numero", "consigna", "opciones", "orientacion"), campos(estado.get("actividad")));
        assertTrue(estado.get("retroalimentacion").isNull());

        var campus = mvc.perform(get("/ruta").param("vista", "campus").session(estudiante))
                .andExpect(status().isOk()).andReturn();
        for (String salida : List.of(pendiente.toString(), resultado.toString(), estado.toString(),
                campus.getResponse().getContentAsString())) {
            assertFalse(salida.contains(marcaHash));
            assertFalse(salida.contains("claveHash"));
            assertFalse(salida.contains("desafiosJson"));
            assertFalse(salida.contains("respuestaCorrecta"));
            assertFalse(salida.contains("aceptadas"));
        }
    }

    private MockHttpServletRequestBuilder formulario(String ruta, String titulo, String csrf) {
        return formulario(ruta, titulo, csrf, "A", "350");
    }

    private MockHttpServletRequestBuilder formulario(String ruta, String titulo, String csrf, String correcta,
            String puntaje) {
        return post(ruta).session(docente).param("_csrf", csrf).param("titulo", titulo)
                .param("enunciado", "Selecciona la alternativa.").param("opcionA", "Primera")
                .param("opcionB", "Segunda").param("respuestaCorrecta", correcta)
                .param("habilidadPrincipal", "RAZONAMIENTO_LOGICO").param("puntajeJuego", puntaje);
    }

    private String csrfDocente() throws Exception {
        var request = mvc.perform(get(BANCO + "/nuevo").session(docente))
                .andExpect(status().isOk()).andReturn().getRequest();
        return ((CsrfToken) request.getAttribute(CsrfToken.class.getName())).getToken();
    }

    private static void mensaje(MvcResult resultado, String campo, String texto) {
        var errores = (BindingResult) resultado.getModelAndView().getModel()
                .get(BindingResult.MODEL_KEY_PREFIX + "desafio");
        assertTrue(errores.getFieldErrors(campo).stream().anyMatch(error -> texto.equals(error.getDefaultMessage())),
                campo + ": " + texto);
    }

    private JsonNode cuerpo(MvcResult resultado) throws Exception {
        return json.readTree(resultado.getResponse().getContentAsByteArray());
    }

    private static Set<String> campos(JsonNode objeto) {
        return objeto.properties().stream().map(Map.Entry::getKey).collect(Collectors.toSet());
    }

    private static MockHttpSession sesion(String correo, Rol rol) {
        var contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                correo, null, AuthorityUtils.createAuthorityList("ROLE_" + rol.name())));
        var sesion = new MockHttpSession();
        sesion.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, contexto);
        return sesion;
    }
}
