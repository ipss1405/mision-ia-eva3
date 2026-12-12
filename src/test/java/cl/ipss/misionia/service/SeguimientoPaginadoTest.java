package cl.ipss.misionia.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.time.LocalDateTime;

import jakarta.persistence.EntityManager;
import jakarta.servlet.Filter;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.JdbcTemplate;

import cl.ipss.misionia.entity.*;
import cl.ipss.misionia.repository.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:seguimiento-paginado",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never",
    "MISIONIA_DOCENTE_CORREO=", "MISIONIA_DOCENTE_CLAVE="
})
@Transactional
class SeguimientoPaginadoTest {
    @Autowired EntityManager entidades;
    @Autowired UsuarioRepository usuarios;
    @Autowired IntentoDiagnosticoRepository intentos;
    @Autowired RespuestaIntentoRepository respuestas;
    @Autowired PracticaFortalecimientoRepository practicas;
    @Autowired ActividadFortalecimientoRepository actividades;
    @Autowired DesafioRepository desafios;
    @Autowired JdbcTemplate jdbc;
    @Autowired ISeguimientoDocenteService seguimiento;
    @Autowired IIntentoDiagnosticoService diagnosticos;
    @Autowired WebApplicationContext web;
    @Autowired Filter springSecurityFilterChain;

    @Test
    void mideConsultasYConservaResultadosYRondas() {
        var ids = new ArrayList<Long>();
        var oficiales = new ArrayList<IIntentoDiagnosticoService.Resultado>();
        for (int i = 0; i < 6; i++) {
            var usuario = estudiante(i);
            ids.add(usuario.getId());
            var intento = new IntentoDiagnostico("[]", usuario);
            intento.completar(10, 1, 1, Map.of(Habilidad.RAZONAMIENTO_LOGICO, 1));
            intentos.save(intento);
            respuestas.save(new RespuestaIntento(intento, 1, "A", true));
            for (int ronda = 1; ronda <= 4; ronda++) {
                var practica = new PracticaFortalecimiento(usuario, intento, Habilidad.RAZONAMIENTO_LOGICO,
                        25, PracticaFortalecimiento.Nivel.INICIAL, ronda, "[]");
                for (int r = 0; r < ronda; r++) practica.registrarRespuesta("A", true);
                practicas.saveAndFlush(practica);
                jdbc.update("update evaluacion_estudiante set fecha_inicio = ? where id = ?",
                        LocalDateTime.of(2026, 1, 1, 10, ronda), practica.getId());
            }
            entidades.flush();
            oficiales.add(diagnosticos.obtenerResultado(intento.getId(), usuario.getCorreo()));
        }
        assertEquals(6, medir("resumen", seguimiento::resumen, 5).diagnosticos());
        var lista = medir("listado-informe", seguimiento::estudiantes, 6);
        assertEquals(ids, lista.stream().map(ISeguimientoDocenteService.Estudiante::id).toList());
        assertEquals(java.util.Collections.nCopies(6, 100L),
                lista.stream().map(ISeguimientoDocenteService.Estudiante::diagnostico).toList());
        assertEquals(java.util.Collections.nCopies(6, 4),
                lista.stream().map(e -> e.practica().respondidas()).toList());
        var detalle = medir("detalle", () -> seguimiento.detalle(ids.getFirst()), 6);
        assertEquals(oficiales.getFirst(), detalle.diagnostico());
        assertEquals(List.of(4, 3, 2, 1), detalle.practicas().stream()
                .map(ISeguimientoDocenteService.Practica::respondidas).toList());
    }

    @Test
    void filtraAntesDePaginarConOrdenYConservaElInformeCompleto() throws Exception {
        var ids = new ArrayList<Long>();
        for (int i = 0; i < 15; i++) ids.add(estudiante(i).getId());
        var mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(springSecurityFilterChain).build();
        var sesion = docente();
        var primera = mvc.perform(get("/admin/resultados").session(sesion).param("buscar", "MEDICION alumno"))
                .andExpect(status().isOk()).andReturn();
        var segunda = mvc.perform(get("/admin/resultados").session(sesion).param("buscar", "MEDICION alumno")
                        .param("page", "1")).andExpect(status().isOk()).andReturn();
        Page<?> primeraPagina = (Page<?>) primera.getModelAndView().getModel().get("pagina");
        Page<?> segundaPagina = (Page<?>) segunda.getModelAndView().getModel().get("pagina");
        assertEquals(15, primeraPagina.getTotalElements());
        assertEquals(ids.subList(0, 12), primeraPagina.stream()
                .map(e -> ((ISeguimientoDocenteService.Estudiante) e).id()).toList());
        assertEquals(ids.subList(12, 15), segundaPagina.stream()
                .map(e -> ((ISeguimientoDocenteService.Estudiante) e).id()).toList());
        var informe = mvc.perform(get("/admin/informes/general").session(sesion)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(informe.contains("alumno0@example.test") && informe.contains("alumno14@example.test"));
        var pdf = mvc.perform(get("/admin/informes/general/pdf").session(sesion)).andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf")).andReturn().getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.ISO_8859_1);
        assertTrue(pdf.contains("alumno0@example.test") && pdf.contains("alumno14@example.test"));
        mvc.perform(get("/admin/desafios").session(sesion).param("buscar", "sin coincidencias"))
                .andExpect(status().isOk());
        mvc.perform(get("/admin/fortalecimiento").session(sesion).param("buscar", "sin coincidencias"))
                .andExpect(status().isOk());
    }

    @Test
    void filtraAmbosBancosSinBuscarEnLasSoluciones() throws Exception {
        for (int i = 0; i < 14; i++) {
            var desafio = new Desafio();
            desafio.setTitulo("Análisis " + i);
            desafio.setEnunciado("Verifica la información");
            desafio.setHabilidadPrincipal(Habilidad.RAZONAMIENTO_LOGICO);
            desafio.setOpcionA("Primera");
            desafio.setOpcionB("Segunda");
            desafio.setRespuestaCorrecta("A");
            desafio.setFeedbackCorrecto("Bien");
            desafio.setFeedbackIncorrecto("Revisa");
            desafio.setActivo(i != 0);
            desafios.save(desafio);
            var actividad = new ActividadFortalecimiento(Habilidad.RAZONAMIENTO_LOGICO,
                    PracticaFortalecimiento.Nivel.INICIAL, ActividadFortalecimiento.Tipo.COMPLETAR,
                    """
                    {"consigna":"Análisis verifica","opciones":[],"aceptadas":["secreto de prueba"],
                     "explicacion":"Ejemplo","orientacion":"Ejemplo"}
                    """, null);
            actividad.setActivo(i != 0);
            actividades.save(actividad);
        }
        var mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(springSecurityFilterChain).build();
        var sesion = docente();
        for (String ruta : List.of("/admin/desafios", "/admin/fortalecimiento")) {
            var solicitud = get(ruta).session(sesion).param("buscar", "VERIFICA ANALISIS")
                    .param("habilidad", "RAZONAMIENTO_LOGICO").param("activo", "true");
            var primera = mvc.perform(solicitud).andExpect(status().isOk()).andReturn();
            var pagina = (Page<?>) primera.getModelAndView().getModel().get("pagina");
            assertEquals(13, pagina.getTotalElements());
            assertEquals(12, pagina.getNumberOfElements());
            var segunda = mvc.perform(solicitud.param("page", "1")).andExpect(status().isOk()).andReturn();
            assertEquals(1, ((Page<?>) segunda.getModelAndView().getModel().get("pagina")).getNumberOfElements());
        }
        var vacia = mvc.perform(get("/admin/fortalecimiento").session(sesion).param("buscar", "secreto"))
                .andExpect(status().isOk()).andReturn();
        assertTrue(((Page<?>) vacia.getModelAndView().getModel().get("pagina")).isEmpty());
    }

    private Usuario estudiante(int i) {
        return usuarios.save(new Usuario("Medición", "alumno" + i + "@example.test", "sin-login", Rol.ESTUDIANTE));
    }

    private MockHttpSession docente() {
        String correo = "medicion-docente@example.test";
        DocentePruebas.crearSiFalta(usuarios, correo);
        var contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(correo, null,
                AuthorityUtils.createAuthorityList("ROLE_DOCENTE")));
        var sesion = new MockHttpSession();
        sesion.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, contexto);
        return sesion;
    }

    private <T> T medir(String nombre, Supplier<T> consulta, int limite) {
        entidades.flush();
        entidades.clear();
        var estadisticas = entidades.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        estadisticas.setStatisticsEnabled(true);
        estadisticas.clear();
        try {
            T resultado = consulta.get();
            long cantidad = estadisticas.getPrepareStatementCount();
            System.out.println("SQL " + nombre + " = " + cantidad);
            if (!Boolean.getBoolean("punto12.referencia")) assertTrue(cantidad <= limite, nombre + " = " + cantidad);
            return resultado;
        } finally {
            estadisticas.setStatisticsEnabled(false);
        }
    }
}
