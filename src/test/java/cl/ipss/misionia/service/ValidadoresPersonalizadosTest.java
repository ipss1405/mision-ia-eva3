package cl.ipss.misionia.service;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.servlet.Filter;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import cl.ipss.misionia.controller.AccesoController.Registro;
import cl.ipss.misionia.dto.DesafioFormulario;
import cl.ipss.misionia.entity.Desafio;
import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.repository.DesafioRepository;
import cl.ipss.misionia.repository.UsuarioRepository;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:misionia-validadores-test",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.sql.init.mode=never",
    "MISIONIA_DOCENTE_CORREO=",
    "MISIONIA_DOCENTE_CLAVE="
})
class ValidadoresPersonalizadosTest {
    private static final String CLAVE = "Clave local-42";
    private static final String ERROR_CONFIRMACION = "Las contraseñas no coinciden.";
    private static final String ERROR_ALTERNATIVA = "La alternativa correcta debe tener texto.";

    @Autowired Validator validator;
    @Autowired ObjectMapper json;
    @Autowired UsuarioRepository usuarios;
    @Autowired DesafioRepository desafios;
    @Autowired PlatformTransactionManager transacciones;
    @Autowired EntityManager entidades;
    @Autowired WebApplicationContext web;
    @Autowired Filter springSecurityFilterChain;
    private MockMvc mvc;

    @BeforeEach
    void prepararMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(springSecurityFilterChain).build();
    }

    @Test
    void comparaClavesExactasYSusErroresPertenecenAConfirmacion() {
        assertTrue(validator.validate(registro(CLAVE, CLAVE)).isEmpty());
        assertTrue(validator.validate(registro("a".repeat(72), "a".repeat(72))).isEmpty());
        assertEquals(Set.of(ERROR_CONFIRMACION), mensajes(registro(CLAVE, CLAVE + " "), "confirmacion"));
        assertEquals(Set.of(ERROR_CONFIRMACION),
                mensajes(registro("Clavecaf\u00e9", "Clavecafe\u0301"), "confirmacion"));
        assertEquals(Set.of("Confirma la contraseña."), mensajes(registro(CLAVE, null), "confirmacion"));
        assertEquals(Set.of("Confirma la contraseña."), mensajes(registro(CLAVE, ""), "confirmacion"));
        assertEquals(Set.of("Ingresa una contraseña."), mensajes(registro(null, CLAVE), "clave"));
        assertFalse(mensajes(registro("a".repeat(73), "a".repeat(73)), "clave").isEmpty());
        assertFalse(mensajes(registro(CLAVE, "a".repeat(73)), "confirmacion").contains(ERROR_CONFIRMACION));
    }

    @Test
    void elRegistroHttpRechazaDiferenciasClavesCortasYMasDe72Bytes() throws Exception {
        var sesion = new MockHttpSession();
        var token = csrf("/registro", sesion);
        var correo = "validacion-" + UUID.randomUUID() + "@example.test";
        mvc.perform(solicitudRegistro(sesion, token, correo, CLAVE, CLAVE + " "))
                .andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("registro", "confirmacion"))
                .andExpect(content().string(containsString(ERROR_CONFIRMACION)));
        for (var invalida : List.of("", "corta", "é".repeat(37))) {
            var peticion = solicitudRegistro(sesion, token, correo, invalida, invalida);
            mvc.perform(peticion).andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("registro", "clave"));
        }
        mvc.perform(solicitudRegistro(sesion, token, correo, "é".repeat(37), "é".repeat(37)))
                .andExpect(content().string(containsString("Usa al menos 8 caracteres y un máximo de 72 bytes.")));
        assertTrue(usuarios.findByCorreo(correo).isEmpty());

        var limite = "é".repeat(36);
        mvc.perform(solicitudRegistro(sesion, token, correo, limite, limite))
                .andExpect(redirectedUrl("/login?registrado"));
        mvc.perform(solicitudRegistro(sesion, token, correo, CLAVE, CLAVE))
                .andExpect(model().attributeHasFieldErrors("registro", "correo"))
                .andExpect(content().string(containsString("El correo ya está registrado.")));
    }

    @Test
    void soloCYDActivanLaReglaDeDisponibilidadDelFormulario() {
        var datos = new DesafioFormulario();
        for (String opcion : List.of("C", "D")) {
            datos.setOpcionC(null);
            datos.setOpcionD(null);
            datos.setRespuestaCorrecta(opcion);
            assertEquals(Set.of(ERROR_ALTERNATIVA), mensajes(datos, "respuestaDisponible"));
            datos.setOpcionC(" ");
            datos.setOpcionD(" ");
            assertEquals(Set.of(ERROR_ALTERNATIVA), mensajes(datos, "respuestaDisponible"));
            datos.setOpcionC("Texto de C");
            datos.setOpcionD("Texto de D");
            assertTrue(mensajes(datos, "respuestaDisponible").isEmpty());
        }
        datos.setOpcionC(null);
        datos.setOpcionD(null);
        for (String opcion : List.of("A", "B", "X")) {
            datos.setRespuestaCorrecta(opcion);
            assertTrue(mensajes(datos, "respuestaDisponible").isEmpty());
        }
        assertEquals(Set.of("Selecciona A, B, C o D."), mensajes(datos, "respuestaCorrecta"));
    }

    @Test
    void altaYEdicionDocenteNoGuardanUnaAlternativaSeleccionadaSinTexto() throws Exception {
        DocentePruebas.crearSiFalta(usuarios, "docente-validacion@example.test");
        var sesion = sesionDocente();
        var token = csrf("/admin/desafios/nuevo", sesion);
        var titulo = "Alta validadores " + UUID.randomUUID();
        var total = desafios.count();
        mvc.perform(solicitudDesafio("/admin/desafios", sesion, token, titulo, "C", "", "Texto de D"))
                .andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("desafio", "respuestaDisponible"))
                .andExpect(content().string(containsString(ERROR_ALTERNATIVA)));
        assertEquals(total, desafios.count());
        mvc.perform(solicitudDesafio("/admin/desafios", sesion, token, titulo, "C", "Texto de C", ""))
                .andExpect(redirectedUrl("/admin/desafios"));
        var creado = desafios.findAll().stream().filter(d -> titulo.equals(d.getTitulo())).findFirst().orElseThrow();
        var ruta = "/admin/desafios/" + creado.getId();

        mvc.perform(solicitudDesafio(ruta, sesion, token, "Edición inválida", "D", "Texto de C", " "))
                .andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("desafio", "respuestaDisponible"))
                .andExpect(content().string(containsString(ERROR_ALTERNATIVA)));
        assertEquals(titulo, desafios.findById(creado.getId()).orElseThrow().getTitulo());
        assertEquals("C", desafios.findById(creado.getId()).orElseThrow().getRespuestaCorrecta());
        mvc.perform(solicitudDesafio(ruta, sesion, token, "Edición válida", "D", "Texto de C", "Texto de D"))
                .andExpect(redirectedUrl("/admin/desafios"));
        assertEquals("D", desafios.findById(creado.getId()).orElseThrow().getRespuestaCorrecta());
    }

    @Test
    void laEntidadRechazaUnaRespuestaNoDisponibleAunSinPasarPorMvc() {
        var total = desafios.count();
        var invalido = new Desafio();
        invalido.setTitulo("Desafío inválido en persistencia");
        invalido.setEnunciado("Selecciona una opción.");
        invalido.setOpcionA("Primera");
        invalido.setOpcionB("Segunda");
        invalido.setRespuestaCorrecta("D");
        invalido.setHabilidadPrincipal(Habilidad.RAZONAMIENTO_LOGICO);

        var error = assertThrows(ConstraintViolationException.class, () ->
                new TransactionTemplate(transacciones).executeWithoutResult(estado -> {
                    entidades.persist(invalido);
                    entidades.flush();
                }));
        assertTrue(error.getConstraintViolations().stream().anyMatch(violacion ->
                "respuestaDisponible".equals(violacion.getPropertyPath().toString())
                        && ERROR_ALTERNATIVA.equals(violacion.getMessage())));
        assertEquals(total, desafios.count());
    }

    @Test
    void lasOchoMisionesInicialesCumplenLasRestriccionesDelDto() throws Exception {
        try (var recurso = new ClassPathResource("diagnostico/banco-inicial.json").getInputStream()) {
            List<DesafioFormulario> semilla = json.readValue(recurso, new TypeReference<>() {});
            assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8),
                    semilla.stream().map(DesafioFormulario::getOrdenDiagnostico).toList());
            for (var desafio : semilla) {
                assertTrue(validator.validate(desafio).isEmpty(), "Misión " + desafio.getOrdenDiagnostico());
            }
        }
    }

    private Set<String> mensajes(Object datos, String campo) {
        return validator.validate(datos).stream()
                .filter(v -> campo.equals(v.getPropertyPath().toString()))
                .map(v -> v.getMessage()).collect(Collectors.toSet());
    }

    private static Registro registro(String clave, String confirmacion) {
        return new Registro("Estudiante", "prueba@example.test", clave, confirmacion);
    }

    private MockHttpServletRequestBuilder solicitudRegistro(MockHttpSession sesion, String token, String correo,
            String clave, String confirmacion) {
        return post("/registro").session(sesion).param("_csrf", token).param("nombre", "Estudiante")
                .param("correo", correo).param("clave", clave).param("confirmacion", confirmacion);
    }

    private MockHttpServletRequestBuilder solicitudDesafio(String ruta, MockHttpSession sesion, String token,
            String titulo, String correcta, String opcionC, String opcionD) {
        return post(ruta).session(sesion).param("_csrf", token).param("titulo", titulo)
                .param("enunciado", "Selecciona una alternativa.").param("opcionA", "Primera")
                .param("opcionB", "Segunda").param("opcionC", opcionC).param("opcionD", opcionD)
                .param("respuestaCorrecta", correcta).param("habilidadPrincipal", "RAZONAMIENTO_LOGICO");
    }

    private String csrf(String ruta, MockHttpSession sesion) throws Exception {
        var solicitud = mvc.perform(get(ruta).session(sesion)).andExpect(status().isOk()).andReturn().getRequest();
        return ((CsrfToken) solicitud.getAttribute(CsrfToken.class.getName())).getToken();
    }

    private static MockHttpSession sesionDocente() {
        var contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "docente-validacion@example.test", null, AuthorityUtils.createAuthorityList("ROLE_DOCENTE")));
        var sesion = new MockHttpSession();
        sesion.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, contexto);
        return sesion;
    }
}
