package cl.ipss.misionia.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.concurrent.Executors;
import java.util.List;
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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import cl.ipss.misionia.entity.ActividadFortalecimiento.Tipo;
import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.PracticaFortalecimiento.Nivel;
import cl.ipss.misionia.repository.UsuarioRepository;
import cl.ipss.misionia.service.IBancoFortalecimiento.Formulario;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:misionia-banco-docente-test",
    "spring.sql.init.mode=never",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "MISIONIA_DOCENTE_CORREO=",
    "MISIONIA_DOCENTE_CLAVE="
})
class BancoFortalecimientoTest {
    private static final String CORREO = "usuario@example.test";
    @Autowired IBancoFortalecimiento banco;
    @Autowired UsuarioRepository usuarios;
    @Autowired WebApplicationContext web;
    @Autowired Filter springSecurityFilterChain;

    @Test
    void respetaCupoYCambiosDocentesEnElBancoCompartido() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(springSecurityFilterChain).build();
        DocentePruebas.crearSiFalta(usuarios, CORREO);
        var docente = crearSesion("DOCENTE");
        var estudiante = crearSesion("ESTUDIANTE");

        assertEquals(80, banco.listar(null, null, null, null).size());
        assertEquals(4, banco.listar(null, null, Tipo.ALTERNATIVA, true).size());
        assertEquals(4, banco.listar(null, null, Tipo.COMPLETAR, true).size());
        assertEquals(72, banco.listar(null, null, null, false).size());
        mvc.perform(get("/admin/fortalecimiento")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin/fortalecimiento").session(estudiante)).andExpect(status().isForbidden());
        mvc.perform(get("/fortalecimiento").session(docente)).andExpect(status().isForbidden());
        mvc.perform(get("/fortalecimiento").session(estudiante)).andExpect(status().isOk());

        var pagina = mvc.perform(get("/admin/fortalecimiento").session(docente)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals(8, Pattern.compile("data-actividad-id=").matcher(pagina).results().count());
        var archivadas = mvc.perform(get("/admin/fortalecimiento").session(docente).param("activo", "false"))
                .andExpect(status().isOk()).andReturn();
        assertEquals(72, ((org.springframework.data.domain.Page<?>) archivadas.getModelAndView()
                .getModel().get("pagina")).getTotalElements());
        assertEquals(12, Pattern.compile("data-actividad-id=")
                .matcher(archivadas.getResponse().getContentAsString()).results().count());
        var csrf = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(pagina);
        assertTrue(csrf.find());

        var alternativa = banco.listar(Habilidad.RAZONAMIENTO_LOGICO, Nivel.INICIAL, Tipo.ALTERNATIVA, true).getFirst();
        var escrita = banco.listar(Habilidad.VERIFICACION_INFORMACION, Nivel.INICIAL, Tipo.COMPLETAR, true).getFirst();
        mvc.perform(post("/admin/fortalecimiento/{id}/estado", escrita.id()).session(docente)
                .param("activo", "false")).andExpect(status().isForbidden());
        mvc.perform(post("/admin/fortalecimiento/{id}", alternativa.id()).session(docente)
                .param("_csrf", csrf.group(1)).param("habilidad", "RAZONAMIENTO_LOGICO").param("nivel", "INICIAL")
                .param("tipo", "ALTERNATIVA").param("consigna", "Actividad de prueba editada")
                .param("opcionA", "Primera opción").param("opcionB", "Segunda opción").param("opcionC", "Tercera opción")
                .param("correcta", "C").param("explicacion", "Retroalimentación editada."))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attribute("mensaje", "Cambios guardados."));
        mvc.perform(get("/admin/fortalecimiento/{id}", alternativa.id()).session(docente))
                .andExpect(status().isOk());

        var formulario = new Formulario(Habilidad.VERIFICACION_INFORMACION, Nivel.INICIAL, Tipo.COMPLETAR,
                "La información comprobable aporta ___.", "", "", "", "evidencia",
                "pruéba\nprueba documental", "Revisa la fuente original.", "");
        try (var contexto = DocentePruebas.activar(CORREO)) {
            banco.guardar(null, formulario);
        }
        var nueva = banco.listar(null, null, Tipo.COMPLETAR, false).getFirst();
        assertTrue(nueva.ejercicio().esCorrecta("  PRUEBA    DOCUMENTÁL  "));
        try (var contexto = DocentePruebas.activar(CORREO)) {
            assertThrows(IllegalStateException.class, () -> banco.cambiarEstado(nueva.id(), true));
        }

        mvc.perform(post("/admin/fortalecimiento/{id}/estado", escrita.id()).session(docente)
                .param("_csrf", csrf.group(1)).param("activo", "false"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attribute("mensaje", "Actividad archivada."));
        try (var ejecutor = Executors.newVirtualThreadPerTaskExecutor()) {
            var activaciones = ejecutor.invokeAll(List.of(
                    () -> intentarActivar(nueva.id()),
                    () -> intentarActivar(escrita.id())));
            assertNotEquals(activaciones.get(0).get(), activaciones.get(1).get());
        }
        assertEquals(4, banco.listar(null, null, Tipo.COMPLETAR, true).size());
        var activas = banco.listar(null, null, Tipo.COMPLETAR, true);
        try (var contexto = DocentePruebas.activar(CORREO)) {
            banco.cambiarEstado(activas.get(0).id(), false);
            banco.cambiarEstado(activas.get(1).id(), false);
            assertThrows(IllegalStateException.class, () -> banco.cambiarEstado(activas.get(2).id(), false));
        }

        banco.importarBancoInicial();
        assertEquals(81, banco.listar(null, null, null, null).size());
        assertEquals(2, banco.listar(null, null, Tipo.COMPLETAR, true).size());
        assertEquals("Actividad de prueba editada", banco.formulario(alternativa.id()).consigna());
        assertEquals(4, banco.seleccionar(Habilidad.VERIFICACION_INFORMACION, Nivel.INICIAL, List.of()).size());
    }

    private boolean intentarActivar(Long id) {
        try (var contexto = DocentePruebas.activar(CORREO)) {
            banco.cambiarEstado(id, true);
            return true;
        } catch (IllegalStateException ex) {
            assertTrue(ex.getMessage().contains("cuatro actividades"));
            return false;
        }
    }

    private MockHttpSession crearSesion(String rol) {
        var sesion = new MockHttpSession(web.getServletContext());
        var seguridad = SecurityContextHolder.createEmptyContext();
        seguridad.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                CORREO, "", AuthorityUtils.createAuthorityList("ROLE_" + rol)));
        sesion.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, seguridad);
        return sesion;
    }
}
