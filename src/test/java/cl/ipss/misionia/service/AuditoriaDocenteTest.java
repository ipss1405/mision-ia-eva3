package cl.ipss.misionia.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import cl.ipss.misionia.dto.DesafioFormulario;
import cl.ipss.misionia.entity.ActividadFortalecimiento.Tipo;
import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.PracticaFortalecimiento.Nivel;
import cl.ipss.misionia.entity.RegistroAuditoria;
import cl.ipss.misionia.entity.RegistroAuditoria.Operacion;
import cl.ipss.misionia.entity.RegistroAuditoria.TipoObjeto;
import cl.ipss.misionia.entity.Rol;
import cl.ipss.misionia.entity.Usuario;
import cl.ipss.misionia.repository.RegistroAuditoriaRepository;
import cl.ipss.misionia.repository.UsuarioRepository;
import cl.ipss.misionia.service.IBancoFortalecimiento.Formulario;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:misionia-auditoria-docente-test",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.sql.init.mode=never",
    "MISIONIA_DOCENTE_CORREO=",
    "MISIONIA_DOCENTE_CLAVE="
})
class AuditoriaDocenteTest {
    private static final String DOCENTE = "auditor@example.test";

    @Autowired IDesafioService desafios;
    @Autowired IBancoFortalecimiento banco;
    @Autowired UsuarioRepository usuarios;
    @Autowired PlatformTransactionManager transacciones;
    @Autowired AuditorDocente auditor;
    @MockitoSpyBean RegistroAuditoriaRepository registros;

    @BeforeAll
    static void semillasSinAutor(@Autowired IDesafioService desafios, @Autowired JdbcTemplate jdbc,
            @Autowired ObjectMapper json) throws Exception {
        try (var archivo = new ClassPathResource("diagnostico/banco-inicial.json").getInputStream()) {
            desafios.importarBancoInicial(json.readValue(archivo, new TypeReference<List<DesafioFormulario>>() {}));
        }
        assertEquals(8, desafios.listarDiagnostico().size());
        assertEquals(80, jdbc.queryForObject("select count(*) from actividad_fortalecimiento", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from registro_auditoria", Integer.class));
    }

    @Test
    void desafioRegistraMetadatosCambiosEfectivosYTransicionesUnaSolaVez() throws Exception {
        var actor = DocentePruebas.crearSiFalta(usuarios, DOCENTE);
        var inicio = Instant.now();
        Long id;
        try (var contexto = DocentePruebas.activar(DOCENTE)) {
            id = crearDesafio();
            var datos = desafios.formulario(id);
            datos.setTitulo("Título editado");
            datos.setOpcionA("Texto de opción sensible");
            datos.setRespuestaCorrecta("B");
            desafios.actualizar(id, datos);
            desafios.actualizar(id, datos);
        }
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var tareas = ejecutor.invokeAll(List.of(() -> desactivar(id), () -> desactivar(id)), 10, TimeUnit.SECONDS);
            for (var tarea : tareas) tarea.get();
        }
        try (var contexto = DocentePruebas.activar(DOCENTE)) {
            desafios.cambiarEstado(id, true);
            desafios.cambiarEstado(id, true);
        }

        var eventos = eventos(TipoObjeto.DESAFIO, id);
        assertEquals(List.of(Operacion.ACTIVACION, Operacion.DESACTIVACION, Operacion.EDICION, Operacion.ALTA),
                eventos.stream().map(RegistroAuditoria::getOperacion).toList());
        assertEquals("OPCIONES,RESPUESTA_CORRECTA,TITULO", eventos.get(2).getCamposModificados());
        for (var evento : eventos) {
            assertEquals(actor.getId(), evento.getActor().getId());
            assertNotNull(evento.getFechaEvento());
            assertFalse(evento.getFechaEvento().isBefore(inicio.minusMillis(1)));
            assertFalse(evento.getFechaEvento().isAfter(Instant.now()));
        }
        assertTrue(auditor.getCurrentAuditor().isEmpty());
    }

    @Test
    void fortalecimientoComparaElEjercicioNormalizadoYRegistraLosCuatroTipos() {
        DocentePruebas.crearSiFalta(usuarios, DOCENTE);
        String consigna = "Actividad auditoría " + UUID.randomUUID() + " ___";
        long id;
        try (var contexto = DocentePruebas.activar(DOCENTE)) {
            banco.guardar(null, actividad(consigna, "respuesta reservada"));
            id = banco.listar(null, null, Tipo.COMPLETAR, false).stream()
                    .filter(a -> a.ejercicio().consigna().equals(consigna)).findFirst().orElseThrow().id();
            banco.guardar(id, actividad(" " + consigna + " ", " respuesta reservada "));
            banco.guardar(id, actividad(consigna, "alternativa reservada"));
            var libre = banco.listar(null, null, Tipo.COMPLETAR, true).getFirst().id();
            banco.cambiarEstado(libre, false);
            banco.cambiarEstado(id, true);
            banco.cambiarEstado(id, false);
            banco.cambiarEstado(id, false);
            banco.cambiarEstado(libre, true);
        }
        var eventos = eventos(TipoObjeto.ACTIVIDAD_FORTALECIMIENTO, id);
        assertEquals(List.of(Operacion.DESACTIVACION, Operacion.ACTIVACION, Operacion.EDICION, Operacion.ALTA),
                eventos.stream().map(RegistroAuditoria::getOperacion).toList());
        assertEquals("RESPUESTA_CORRECTA", eventos.get(2).getCamposModificados());
        assertEquals("ACTIVO", eventos.getFirst().getCamposModificados());
    }

    @Test
    void sinActorPersistidoOConRolDiscordanteNoHayEscritura() {
        int cantidad = desafios.listarTodos().size();
        assertThrows(AccessDeniedException.class, () -> desafios.crear(formulario("sin actor")));
        assertThrows(AccessDeniedException.class, () -> banco.guardar(null, actividad("Sin actor ___", "respuesta")));
        try (var contexto = DocentePruebas.activar("no-existe@example.test")) {
            assertThrows(AccessDeniedException.class, () -> desafios.crear(formulario("sin cuenta")));
        }
        usuarios.saveAndFlush(new Usuario("Estudiante", "rol-discordante@example.test", "sin-login", Rol.ESTUDIANTE));
        try (var contexto = DocentePruebas.activar("rol-discordante@example.test")) {
            assertThrows(AccessDeniedException.class, () -> desafios.crear(formulario("sin rol")));
            assertThrows(AccessDeniedException.class, () -> desafios.importarBancoInicial(List.of(formulario("semilla"))));
        }
        assertEquals(cantidad, desafios.listarTodos().size());
    }

    @Test
    void siFallaLaAuditoriaSeRevierteElBancoYSeLimpiaElAuditor() {
        DocentePruebas.crearSiFalta(usuarios, DOCENTE);
        try (var contexto = DocentePruebas.activar(DOCENTE)) {
            var id = crearDesafio();
            doThrow(new IllegalStateException("Fallo de escritura simulado")).when(registros).save(any());
            assertThrows(IllegalStateException.class, () -> desafios.cambiarEstado(id, false));
            assertTrue(desafios.obtener(id).activo());
            assertEquals(1, eventos(TipoObjeto.DESAFIO, id).size());
        }
        assertTrue(auditor.getCurrentAuditor().isEmpty());
    }

    @Test
    void unRollbackPosteriorEliminaTambienElEventoYaPersistido() {
        DocentePruebas.crearSiFalta(usuarios, DOCENTE);
        try (var contexto = DocentePruebas.activar(DOCENTE)) {
            var id = crearDesafio();
            new TransactionTemplate(transacciones).executeWithoutResult(estado -> {
                desafios.cambiarEstado(id, false);
                assertEquals(2, eventos(TipoObjeto.DESAFIO, id).size());
                estado.setRollbackOnly();
            });
            assertTrue(desafios.obtener(id).activo());
            assertEquals(1, eventos(TipoObjeto.DESAFIO, id).size());
        }
    }

    private Void desactivar(long id) {
        try (var contexto = DocentePruebas.activar(DOCENTE)) {
            desafios.cambiarEstado(id, false);
        }
        return null;
    }

    private Long crearDesafio() {
        var titulo = "Desafío auditoría " + UUID.randomUUID();
        desafios.crear(formulario(titulo));
        return desafios.listarTodos().stream().filter(d -> d.titulo().equals(titulo)).findFirst().orElseThrow().id();
    }

    private static DesafioFormulario formulario(String titulo) {
        var datos = new DesafioFormulario();
        datos.setTitulo(titulo);
        datos.setEnunciado("Enunciado de prueba");
        datos.setOpcionA("Primera opción");
        datos.setOpcionB("Segunda opción");
        datos.setRespuestaCorrecta("A");
        datos.setHabilidadPrincipal(Habilidad.RAZONAMIENTO_LOGICO);
        return datos;
    }

    private static Formulario actividad(String consigna, String correcta) {
        return new Formulario(Habilidad.RAZONAMIENTO_LOGICO, Nivel.INICIAL, Tipo.COMPLETAR,
                consigna, "", "", "", correcta, "", "Explicación", "");
    }

    private List<RegistroAuditoria> eventos(TipoObjeto tipo, Long id) {
        return new TransactionTemplate(transacciones).execute(estado -> {
            var lista = registros.findByTipoObjetoAndObjetoIdOrderByFechaEventoDescIdDesc(tipo, id);
            lista.forEach(evento -> evento.getActor().getNombre());
            return lista;
        });
    }
}
