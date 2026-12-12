package cl.ipss.misionia.biblioteca;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.regex.Pattern;

import com.mongodb.client.MongoClient;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import cl.ipss.misionia.biblioteca.ApunteDtos.Vista;
import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.Rol;
import cl.ipss.misionia.entity.Usuario;
import cl.ipss.misionia.repository.UsuarioRepository;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:biblioteca-web",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never",
        "MISIONIA_DOCENTE_CORREO=", "MISIONIA_DOCENTE_CLAVE="})
@ActiveProfiles({"biblioteca", "biblioteca-test"})
class BibliotecaWebTest {
    private static final String ESTUDIANTE = "biblioteca@example.test";
    private static final String ID = "0123456789abcdef01234567";

    @Autowired WebApplicationContext web;
    @Autowired Filter springSecurityFilterChain;
    @Autowired UsuarioRepository usuarios;
    @MockitoBean MongoClient mongoClient;
    @MockitoBean MongoTemplate mongoTemplate;
    @MockitoBean IApunteService apuntes;

    MockMvc mvc;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(springSecurityFilterChain).build();
    }

    @Test
    void permiteCampusSinDiagnosticoYRestringePorRol() throws Exception {
        usuarios.save(new Usuario("Estudiante sintético", ESTUDIANTE, "sin-login", Rol.ESTUDIANTE));
        var estudiante = sesion(ESTUDIANTE, "ESTUDIANTE");
        mvc.perform(get("/ruta").param("vista", "campus").session(estudiante)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/biblioteca\"")));
        mvc.perform(get("/biblioteca")).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/biblioteca").session(sesion("docente@example.test", "DOCENTE")))
                .andExpect(status().isForbidden());
        when(apuntes.listar(eq(ESTUDIANTE), eq("criterio"), eq(Habilidad.PENSAMIENTO_CRITICO), eq(true), any()))
                .thenReturn(Page.empty());
        mvc.perform(get("/biblioteca").param("q", "criterio").param("categoria", "PENSAMIENTO_CRITICO")
                .param("archivado", "true").param("pagina", "2").session(estudiante)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"));
        verify(apuntes).listar(eq(ESTUDIANTE), eq("criterio"), eq(Habilidad.PENSAMIENTO_CRITICO), eq(true),
                argThat(p -> p.getPageNumber() == 2 && p.getPageSize() == 12));
    }

    @Test
    void conservaCsrfValidaFormularioYUsaIdentidadAutenticada() throws Exception {
        var estudiante = sesion(ESTUDIANTE, "ESTUDIANTE");
        mvc.perform(post("/biblioteca").session(estudiante)).andExpect(status().isForbidden());
        var pagina = mvc.perform(get("/biblioteca/nuevo").session(estudiante)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var token = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(pagina);
        assertTrue(token.find());
        mvc.perform(post("/biblioteca").session(estudiante).param("_csrf", token.group(1))
                .param("titulo", "x".repeat(121)).param("contenido", "a".repeat(5001)))
                .andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("formulario", "titulo", "categoria", "contenido"));
        verifyNoInteractions(apuntes);
        var habilidad = Habilidad.PENSAMIENTO_CRITICO;
        when(apuntes.crear(eq(ESTUDIANTE), any()))
                .thenReturn(new Vista(ID, "Título", "<script>alert(1)</script>", habilidad, Instant.now(), false));
        mvc.perform(post("/biblioteca").session(estudiante).param("_csrf", token.group(1)).param("propietarioId", "99")
                .param("titulo", "Título").param("contenido", "Comentario").param("categoria", habilidad.name()))
                .andExpect(redirectedUrl("/biblioteca/" + ID));
        when(apuntes.consultar(ESTUDIANTE, ID))
                .thenReturn(new Vista(ID, "Título", "<script>alert(1)</script>", habilidad, Instant.now(), false));
        mvc.perform(get("/biblioteca/" + ID).session(estudiante)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("&lt;script&gt;")));
        doThrow(NoSuchElementException.class).when(apuntes).cambiarArchivo(ESTUDIANTE, ID, true);
        mvc.perform(post("/biblioteca/" + ID + "/archivar").session(estudiante).param("_csrf", token.group(1)))
                .andExpect(status().isNotFound());
    }

    private MockHttpSession sesion(String correo, String rol) {
        var sesion = new MockHttpSession(web.getServletContext());
        var seguridad = SecurityContextHolder.createEmptyContext();
        seguridad.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                correo, "", AuthorityUtils.createAuthorityList("ROLE_" + rol)));
        sesion.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, seguridad);
        return sesion;
    }
}
