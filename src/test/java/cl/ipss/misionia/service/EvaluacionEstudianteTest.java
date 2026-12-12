package cl.ipss.misionia.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import cl.ipss.misionia.dto.EvaluacionHistorial;
import cl.ipss.misionia.entity.ActividadFortalecimiento;
import cl.ipss.misionia.entity.EvaluacionEstudiante;
import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.IntentoDiagnostico;
import cl.ipss.misionia.entity.PracticaFortalecimiento;
import cl.ipss.misionia.entity.PracticaFortalecimiento.Nivel;
import cl.ipss.misionia.entity.Rol;
import cl.ipss.misionia.entity.Usuario;
import cl.ipss.misionia.repository.EvaluacionEstudianteRepository;
import cl.ipss.misionia.repository.ActividadFortalecimientoRepository;
import cl.ipss.misionia.repository.IntentoDiagnosticoRepository;
import cl.ipss.misionia.repository.PracticaFortalecimientoRepository;
import cl.ipss.misionia.repository.UsuarioRepository;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:misionia-joined-test",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.sql.init.mode=never",
    "MISIONIA_DOCENTE_CORREO=",
    "MISIONIA_DOCENTE_CLAVE="
})
@Transactional
class EvaluacionEstudianteTest {
    @Autowired EntityManager entidades;
    @Autowired JdbcTemplate jdbc;
    @Autowired UsuarioRepository usuarios;
    @Autowired IntentoDiagnosticoRepository intentos;
    @Autowired PracticaFortalecimientoRepository practicas;
    @Autowired EvaluacionEstudianteRepository evaluaciones;
    @Autowired ActividadFortalecimientoRepository actividades;

    @Test
    void conservaCapturasUnicodeLargasYElNuloLegado() {
        String captura = "{\"texto\":\"" + "Árbol, ñ, 🧪, e\u0301 ".repeat(4000) + "\"}";
        var propietario = estudiante();
        var intento = intentos.save(new IntentoDiagnostico(captura, propietario));
        var legado = intentos.save(new IntentoDiagnostico(null, propietario));
        var practica = practicas.save(new PracticaFortalecimiento(propietario, intento,
                Habilidad.RAZONAMIENTO_LOGICO, 25, Nivel.INICIAL, 1, captura));
        var actividad = actividades.save(new ActividadFortalecimiento(Habilidad.RAZONAMIENTO_LOGICO,
                Nivel.INICIAL, ActividadFortalecimiento.Tipo.COMPLETAR, captura, null));
        entidades.flush();
        entidades.clear();

        assertEquals(captura, intentos.findById(intento.getId()).orElseThrow().getDesafiosJson());
        assertNull(intentos.findById(legado.getId()).orElseThrow().getDesafiosJson());
        assertEquals(captura, practicas.findById(practica.getId()).orElseThrow().getActividadesJson());
        assertEquals(captura, actividades.findById(actividad.getId()).orElseThrow().getEjercicioJson());
    }

    @Test
    void persisteLosDosSubtiposConElMismoUuidDeSuFilaRaiz() {
        var propietario = estudiante();
        var intento = intento(propietario);
        var practica = practica(propietario, intento, 1);
        entidades.clear();

        assertNotNull(intento.getId());
        assertInstanceOf(IntentoDiagnostico.class, entidades.find(EvaluacionEstudiante.class, intento.getId()));
        var leida = assertInstanceOf(PracticaFortalecimiento.class,
                entidades.find(EvaluacionEstudiante.class, practica.getId()));
        assertEquals(intento.getId(), leida.getDiagnostico().getId());
        assertEquals("PRACTICA", jdbc.queryForObject(
                "select tipo from evaluacion_estudiante where id = ?", String.class, practica.getId()));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from practica_fortalecimiento where id = ?", Integer.class, practica.getId()));
    }

    @Test
    void historialProyectaAmbosTiposYFiltraAlPropietarioConOrdenDeterminista() {
        var propietario = estudiante();
        var otro = estudiante();
        var intento = intento(propietario);
        var empate = practica(propietario, intento, 1);
        var reciente = practica(propietario, intento, 2);
        intento(otro);
        LocalDateTime inicio = LocalDateTime.of(2026, 1, 1, 10, 0);
        fechar(intento.getId(), inicio);
        fechar(empate.getId(), inicio);
        fechar(reciente.getId(), inicio.plusDays(1));
        var historial = evaluaciones.buscarHistorialPorPropietario(propietario.getId());
        var ordenEmpatado = List.of(intento.getId(), empate.getId()).stream()
                .sorted((a, b) -> b.toString().compareTo(a.toString())).toList();
        assertEquals(List.of(reciente.getId(), ordenEmpatado.get(0), ordenEmpatado.get(1)),
                historial.stream().map(EvaluacionHistorial::id).toList());
        assertEquals(List.of("DIAGNOSTICO", "PRACTICA", "PRACTICA"),
                historial.stream().map(EvaluacionHistorial::tipo).sorted().toList());
    }

    @Test
    void generaLosDosChecksConSusNombresYRechazaTiposInvalidos() {
        var restricciones = jdbc.queryForList("""
                select constraint_name from information_schema.table_constraints
                where table_name = 'EVALUACION_ESTUDIANTE' and constraint_type = 'CHECK'
                """, String.class);
        assertTrue(restricciones.contains("CK_EVALUACION_TIPO"));
        assertTrue(restricciones.contains("CK_EVALUACION_PRACTICA_DATOS"));
        var diagnostico = intento(estudiante());
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "update evaluacion_estudiante set tipo = 'INVALIDO' where id = ?", diagnostico.getId()));
    }

    @Test
    void permiteNulosLegadosDelDiagnosticoPeroNoDeLaPractica() {
        var propietario = estudiante();
        var intento = intento(propietario);
        var practica = practica(propietario, intento, 1);
        jdbc.update("update evaluacion_estudiante set propietario_id = null, fecha_inicio = null where id = ?",
                intento.getId());
        entidades.clear();
        assertNull(intentos.findById(intento.getId()).orElseThrow().getPropietario());
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "update evaluacion_estudiante set propietario_id = null where id = ?", practica.getId()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "update evaluacion_estudiante set fecha_inicio = null where id = ?", practica.getId()));
    }

    @Test
    void unaPracticaSoloPuedeApuntarAUnDiagnosticoYNoDuplicaRondas() {
        var propietario = estudiante();
        var intento = intento(propietario);
        var practica = practica(propietario, intento, 1);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "update practica_fortalecimiento set diagnostico_id = ? where id = ?",
                practica.getId(), practica.getId()));
        assertThrows(DataIntegrityViolationException.class, () -> practica(propietario, intento, 1));
    }

    private Usuario estudiante() {
        return usuarios.saveAndFlush(new Usuario("Estudiante JOINED", UUID.randomUUID() + "@example.test",
                "sin-login", Rol.ESTUDIANTE));
    }

    private IntentoDiagnostico intento(Usuario usuario) {
        return intentos.saveAndFlush(new IntentoDiagnostico("[]", usuario));
    }

    private PracticaFortalecimiento practica(Usuario usuario, IntentoDiagnostico intento, int ronda) {
        return practicas.saveAndFlush(new PracticaFortalecimiento(usuario, intento, Habilidad.RAZONAMIENTO_LOGICO,
                25, Nivel.INICIAL, ronda, "[]"));
    }

    private void fechar(UUID id, LocalDateTime inicio) {
        jdbc.update("update evaluacion_estudiante set fecha_inicio = ? where id = ?", inicio, id);
    }
}
