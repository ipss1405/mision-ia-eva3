package cl.ipss.misionia.service;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import cl.ipss.misionia.dto.EventoAuditoriaVista;
import cl.ipss.misionia.entity.RegistroAuditoria.Campo;
import cl.ipss.misionia.entity.RegistroAuditoria.Operacion;
import cl.ipss.misionia.entity.RegistroAuditoria.TipoObjeto;
import cl.ipss.misionia.entity.Rol;
import cl.ipss.misionia.entity.Usuario;
import cl.ipss.misionia.repository.RegistroAuditoriaRepository;
import cl.ipss.misionia.repository.UsuarioRepository;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:misionia-historial-test",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.sql.init.mode=never",
    "MISIONIA_DOCENTE_CORREO=",
    "MISIONIA_DOCENTE_CLAVE="
})
@Transactional
class HistorialAuditoriaTest {
    private static final String RUTA = "/admin/auditoria";
    private static final String DOCENTE = "historial@example.test";
    private static final Instant MEDIANOCHE = Instant.parse("2026-12-05T03:00:00Z");

    @Autowired WebApplicationContext web;
    @Autowired Filter springSecurityFilterChain;
    @Autowired UsuarioRepository usuarios;
    @Autowired RegistroAuditoriaRepository registros;
    @Autowired RegistroCambiosDocentes cambios;
    @Autowired JdbcTemplate jdbc;
    private MockMvc mvc;

    @DynamicPropertySource
    static void seleccionarBaseAislada(DynamicPropertyRegistry propiedades) {
        String puerto = System.getProperty("misionia.historial.test.postgres.port");
        if (puerto == null) return;

        int puertoPostgres = Integer.parseInt(puerto);
        if (puertoPostgres < 1 || puertoPostgres > 65535) {
            throw new IllegalArgumentException("Puerto PostgreSQL de pruebas fuera de rango");
        }
        propiedades.add("spring.datasource.url", () -> "jdbc:postgresql://127.0.0.1:" + puertoPostgres
                + "/misionia_historial_test?currentSchema=misionia");
        propiedades.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        propiedades.add("spring.datasource.username", () -> "eva3_historial_test");
        propiedades.add("spring.datasource.password", () -> "");
        propiedades.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @BeforeEach
    void prepararMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(springSecurityFilterChain).build();
    }

    @Test
    void soloElDocentePersistidoVeElHistorialVacio() throws Exception {
        mvc.perform(get(RUTA)).andExpect(status().is3xxRedirection());
        mvc.perform(get(RUTA).session(sesion("alumno@example.test", "ESTUDIANTE")))
                .andExpect(status().isForbidden());
        mvc.perform(get(RUTA).session(sesion(DOCENTE, "DOCENTE")))
                .andExpect(status().isForbidden());
        DocentePruebas.crearSiFalta(usuarios, DOCENTE);
        mvc.perform(get(RUTA).session(sesion(DOCENTE, "DOCENTE")))
                .andExpect(status().isOk()).andExpect(view().name("admin/auditoria"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().string(containsString("Aún no hay eventos de auditoría.")));
    }

    @Test
    void combinaFiltrosPorDiaLocalYPaginaConDesempatePorId() throws Exception {
        var actor = usuarios.saveAndFlush(new Usuario("Responsable del historial", DOCENTE,
                "marca-privada-que-no-se-muestra", Rol.DOCENTE));
        registrar(actor, TipoObjeto.DESAFIO, 40, Operacion.EDICION, Campo.TITULO, MEDIANOCHE.minusSeconds(30));
        registrar(actor, TipoObjeto.DESAFIO, 40, Operacion.EDICION, Campo.ENUNCIADO, MEDIANOCHE.minusSeconds(30));
        registrar(actor, TipoObjeto.DESAFIO, 40, Operacion.EDICION, Campo.ORDEN, MEDIANOCHE);
        registrar(actor, TipoObjeto.DESAFIO, 40, Operacion.ALTA, Campo.TITULO, MEDIANOCHE.minusSeconds(5));
        registrar(actor, TipoObjeto.ACTIVIDAD_FORTALECIMIENTO, 40, Operacion.EDICION, Campo.NIVEL,
                MEDIANOCHE.minusSeconds(5));
        registrar(actor, TipoObjeto.DESAFIO, 41, Operacion.EDICION, Campo.PUNTAJE, MEDIANOCHE.minusSeconds(5));

        var primera = mvc.perform(get(RUTA).session(sesion(DOCENTE, "DOCENTE")).param("tipo", "DESAFIO")
                        .param("operacion", "EDICION").param("fecha", "2026-12-04").param("objetoId", "40")
                        .param("size", "1").param("sort", "id,asc"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Responsable del historial")))
                .andExpect(content().string(containsString("04/12/2026 23:59:30")))
                .andExpect(content().string(containsString("Siguiente")))
                .andExpect(content().string(not(containsString("marca-privada-que-no-se-muestra"))))
                .andExpect(content().string(not(containsString(DOCENTE)))).andReturn();
        assertEquals(2, pagina(primera).getTotalElements());
        assertEquals(List.of("ENUNCIADO"), campos(primera));

        var segunda = mvc.perform(get(RUTA).session(sesion(DOCENTE, "DOCENTE")).param("tipo", "DESAFIO")
                        .param("operacion", "EDICION").param("fecha", "2026-12-04").param("objetoId", "40")
                        .param("page", "1").param("size", "1"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Anterior"))).andReturn();
        assertEquals(List.of("TITULO"), campos(segunda));
    }

    @Test
    void muestraHistorialConEventosSinFiltros() throws Exception {
        registrarEventosEnLimites();
        var respuesta = mvc.perform(get(RUTA).session(sesion(DOCENTE, "DOCENTE")))
                .andExpect(status().isOk()).andExpect(view().name("admin/auditoria")).andReturn();
        assertEquals(5, pagina(respuesta).getTotalElements());
        assertEquals(List.of("RETROALIMENTACION", "ORDEN", "PUNTAJE", "ENUNCIADO", "TITULO"), campos(respuesta));
    }

    @Test
    void desdeIncluyeElInicioYExcluyeLosEventosAnteriores() {
        registrarEventosEnLimites();
        var pagina = registros.buscarHistorial(null, null, null, MEDIANOCHE, null, PageRequest.of(0, 10));
        assertEquals(List.of("RETROALIMENTACION", "ORDEN", "PUNTAJE", "ENUNCIADO"), campos(pagina));
    }

    @Test
    void hastaExcluyeElFinYConservaLosEventosAnteriores() {
        var fin = registrarEventosEnLimites();
        var pagina = registros.buscarHistorial(null, null, null, null, fin, PageRequest.of(0, 10));
        assertEquals(List.of("ORDEN", "PUNTAJE", "ENUNCIADO", "TITULO"), campos(pagina));
    }

    @Test
    void intervaloIncluyeElInicioYExcluyeElFin() {
        var fin = registrarEventosEnLimites();
        var pagina = registros.buscarHistorial(null, null, null, MEDIANOCHE, fin, PageRequest.of(0, 10));
        assertEquals(List.of("ORDEN", "PUNTAJE", "ENUNCIADO"), campos(pagina));
    }

    @Test
    void recuentaElIntervaloYElHistorialCompletoEnPaginasLlenas() {
        var fin = registrarEventosEnLimites();
        var primera = registros.buscarHistorial(TipoObjeto.DESAFIO, Operacion.EDICION, 40L,
                MEDIANOCHE, fin, PageRequest.of(0, 1));
        var segunda = registros.buscarHistorial(TipoObjeto.DESAFIO, Operacion.EDICION, 40L,
                MEDIANOCHE, fin, PageRequest.of(1, 1));
        var sinFiltros = registros.buscarHistorial(null, null, null, null, null, PageRequest.of(0, 1));

        assertEquals(List.of("ORDEN"), campos(primera));
        assertEquals(List.of("PUNTAJE"), campos(segunda));
        assertEquals(3, primera.getTotalElements());
        assertEquals(3, segunda.getTotalElements());
        assertEquals(3, primera.getTotalPages());

        assertEquals(List.of("RETROALIMENTACION"), campos(sinFiltros));
        assertEquals(5, sinFiltros.getTotalElements());
        assertEquals(5, sinFiltros.getTotalPages());
    }

    private Instant registrarEventosEnLimites() {
        var actor = DocentePruebas.crearSiFalta(usuarios, DOCENTE);
        var fin = LocalDate.of(2026, 12, 6).atStartOfDay(EventoAuditoriaVista.ZONA).toInstant();
        registrar(actor, TipoObjeto.DESAFIO, 40, Operacion.EDICION, Campo.TITULO, MEDIANOCHE.minusSeconds(1));
        registrar(actor, TipoObjeto.DESAFIO, 40, Operacion.EDICION, Campo.ENUNCIADO, MEDIANOCHE);
        registrar(actor, TipoObjeto.DESAFIO, 40, Operacion.EDICION, Campo.PUNTAJE, fin.minusSeconds(1));
        registrar(actor, TipoObjeto.DESAFIO, 40, Operacion.EDICION, Campo.ORDEN, fin.minusSeconds(1));
        registrar(actor, TipoObjeto.DESAFIO, 40, Operacion.EDICION, Campo.RETROALIMENTACION, fin);
        return fin;
    }

    private void registrar(Usuario actor, TipoObjeto tipo, long id, Operacion operacion, Campo campo, Instant fecha) {
        cambios.registrar(actor, tipo, id, operacion, Set.of(campo));
        jdbc.update("update registro_auditoria set fecha_evento = ? where id = (select max(id) from registro_auditoria)",
                OffsetDateTime.ofInstant(fecha, java.time.ZoneOffset.UTC));
    }

    private static Page<?> pagina(MvcResult respuesta) {
        return (Page<?>) respuesta.getModelAndView().getModel().get("eventos");
    }

    private static List<String> campos(MvcResult respuesta) {
        return campos(pagina(respuesta));
    }

    private static List<String> campos(Page<?> eventos) {
        return eventos.getContent().stream().map(EventoAuditoriaVista.class::cast)
                .map(EventoAuditoriaVista::camposModificados).toList();
    }

    private static MockHttpSession sesion(String correo, String rol) {
        var sesion = new MockHttpSession();
        var contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(correo, null,
                AuthorityUtils.createAuthorityList("ROLE_" + rol)));
        sesion.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, contexto);
        return sesion;
    }
}
