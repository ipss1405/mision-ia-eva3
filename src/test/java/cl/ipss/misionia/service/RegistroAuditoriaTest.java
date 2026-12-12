package cl.ipss.misionia.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;

import jakarta.persistence.EntityManager;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.annotation.Transactional;

import cl.ipss.misionia.entity.RegistroAuditoria;
import cl.ipss.misionia.entity.RegistroAuditoria.Campo;
import cl.ipss.misionia.entity.RegistroAuditoria.Operacion;
import cl.ipss.misionia.entity.RegistroAuditoria.TipoObjeto;
import cl.ipss.misionia.entity.Rol;
import cl.ipss.misionia.entity.Usuario;
import cl.ipss.misionia.repository.RegistroAuditoriaRepository;
import cl.ipss.misionia.repository.UsuarioRepository;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:misionia-registro-auditoria-test",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.sql.init.mode=never",
    "MISIONIA_DOCENTE_CORREO=",
    "MISIONIA_DOCENTE_CLAVE="
})
@Transactional
class RegistroAuditoriaTest {
    private static final Instant FECHA = Instant.parse("2025-01-01T12:00:00Z");

    @Autowired RegistroAuditoriaRepository registros;
    @Autowired AuditorDocente auditor;
    @Autowired UsuarioRepository usuarios;
    @Autowired EntityManager entidades;
    @Autowired JdbcTemplate jdbc;

    @BeforeAll
    static void instalarDdlRealEnMemoria(@Autowired JdbcTemplate jdbc, @Autowired DataSource dataSource) {
        jdbc.execute("DROP TABLE registro_auditoria");
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migraciones-manuales/V005__registro_auditoria.sql")).execute(dataSource);
    }

    @Test
    void persisteEnumsPorNombreYCargaActorEnFormaDiferida() {
        var actor = docente();
        var registro = new RegistroAuditoria(TipoObjeto.DESAFIO, 9001L,
                Operacion.EDICION, Set.of(Campo.TITULO, Campo.RESPUESTA_CORRECTA));
        auditor.durantePersistencia(actor, () -> registros.save(registro));
        assertNotNull(registro.getId());
        entidades.flush();
        entidades.clear();

        var leido = registros.findByTipoObjetoAndObjetoIdOrderByFechaEventoDescIdDesc(TipoObjeto.DESAFIO, 9001L)
                .getFirst();
        assertFalse(Hibernate.isInitialized(leido.getActor()));
        assertEquals(actor.getId(), leido.getActor().getId());
        assertEquals(registro.getFechaEvento(), leido.getFechaEvento());
        assertEquals(Operacion.EDICION, leido.getOperacion());
        assertEquals("RESPUESTA_CORRECTA,TITULO", leido.getCamposModificados());
        assertEquals("DESAFIO", jdbc.queryForObject(
                "select tipo_objeto from registro_auditoria where id = ?", String.class, registro.getId()));
    }

    @Test
    void historialFiltraTipoEIdentificadorYDesempataPorId() {
        var actor = docente();
        var primero = guardar(actor, TipoObjeto.DESAFIO, 50, FECHA);
        var segundo = guardar(actor, TipoObjeto.DESAFIO, 50, FECHA);
        var reciente = guardar(actor, TipoObjeto.DESAFIO, 50, FECHA.plusSeconds(1));
        guardar(actor, TipoObjeto.ACTIVIDAD_FORTALECIMIENTO, 50, FECHA);
        guardar(actor, TipoObjeto.DESAFIO, 51, FECHA);
        assertEquals(List.of(reciente.getId(), segundo.getId(), primero.getId()),
                registros.findByTipoObjetoAndObjetoIdOrderByFechaEventoDescIdDesc(TipoObjeto.DESAFIO, 50L)
                        .stream().map(RegistroAuditoria::getId).toList());
    }

    @Test
    void ddlExigeCamposObligatoriosValoresValidosYActorExistente() {
        long actor = docente().getId();
        Object[] datos = {Timestamp.from(FECHA), actor, "DESAFIO", 42L, "EDICION", "TITULO"};
        for (int i = 0; i < datos.length; i++) {
            Object[] sinCampo = datos.clone();
            sinCampo[i] = null;
            assertThrows(DataIntegrityViolationException.class, () -> insertar(sinCampo));
        }
        assertThrows(DataIntegrityViolationException.class,
                () -> insertar(Timestamp.from(FECHA), -1L, "DESAFIO", 42L, "EDICION", "TITULO"));
        assertThrows(DataIntegrityViolationException.class,
                () -> insertar(Timestamp.from(FECHA), actor, "DESAFIO", 0L, "EDICION", "TITULO"));
        assertThrows(DataIntegrityViolationException.class,
                () -> insertar(Timestamp.from(FECHA), actor, "DESAFIO", 42L, "EDICION", " "));
        assertThrows(DataIntegrityViolationException.class,
                () -> insertar(Timestamp.from(FECHA), actor, "DESAFIO", 42L, "INVALIDA", "TITULO"));
    }

    @Test
    void laFkProtegeAlActorSinBorrarElEventoEnCascada() {
        var actor = docente();
        var registro = guardar(actor, TipoObjeto.DESAFIO, 42L, FECHA);
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("delete from usuario where id = ?", actor.getId()));
        assertEquals(1, jdbc.queryForObject("select count(*) from registro_auditoria where id = ?",
                Integer.class, registro.getId()));
        assertEquals(1, jdbc.queryForObject("select count(*) from usuario where id = ?",
                Integer.class, actor.getId()));
    }

    private Usuario docente() {
        return usuarios.saveAndFlush(new Usuario("Docente de prueba", UUID.randomUUID() + "@example.test",
                "sin-login", Rol.DOCENTE));
    }

    private RegistroAuditoria guardar(Usuario actor, TipoObjeto tipo, long objeto, Instant fecha) {
        var registro = new RegistroAuditoria(tipo, objeto, Operacion.EDICION, Set.of(Campo.TITULO));
        auditor.durantePersistencia(actor, () -> registros.save(registro));
        jdbc.update("update registro_auditoria set fecha_evento = ? where id = ?", Timestamp.from(fecha), registro.getId());
        entidades.clear();
        return registro;
    }

    private void insertar(Object... valores) {
        jdbc.update("""
                insert into registro_auditoria
                (fecha_evento, actor_id, tipo_objeto, objeto_id, operacion, campos_modificados)
                values (?, ?, ?, ?, ?, ?)
                """, valores);
    }
}
