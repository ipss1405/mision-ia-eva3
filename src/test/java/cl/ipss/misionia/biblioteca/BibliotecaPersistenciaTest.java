package cl.ipss.misionia.biblioteca;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;

import com.mongodb.client.MongoClients;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.mock.env.MockEnvironment;

import cl.ipss.misionia.biblioteca.ApunteDtos.Formulario;
import cl.ipss.misionia.entity.Habilidad;

@EnabledIfEnvironmentVariable(named = "MISIONIA_MONGO_TEST_URI", matches = ".+")
class BibliotecaPersistenciaTest {

    @Test
    void guardaBuscaPaginaYArchivaSinPermitirAccesoAjeno() {
        var entorno = new MockEnvironment().withProperty("MISIONIA_MONGO_TEST_URI", System.getenv("MISIONIA_MONGO_TEST_URI"));
        entorno.setActiveProfiles("biblioteca-test");
        long propietario = java.util.concurrent.ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);
        long otro = propietario - 1;
        var habilidad = Habilidad.VERIFICACION_INFORMACION;
        try (var cliente = MongoClients.create(BibliotecaMongoConfig.conexion(entorno))) {
            var mongo = new MongoTemplate(cliente, BibliotecaMongoConfig.base(entorno));
            var repo = new ApunteRepository(mongo);
            var fecha = Instant.now();
            var id = new ObjectId();
            try {
                repo.insertar(new Apunte(id, propietario, "Fuente [primaria]", "Una fuente comprobable", habilidad,
                        fecha, fecha, null));
                repo.insertar(new Apunte(new ObjectId(), propietario, "Fuente secundaria", "Otra nota", habilidad,
                        fecha, fecha, null));
                var pagina = PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, "actualizadoEn", "id"));
                assertEquals(2, repo.listar(propietario, "fuente", habilidad, false, pagina).getTotalElements());
                assertEquals(1, repo.listar(propietario, "fuente", habilidad, false, pagina.next()).getNumberOfElements());
                assertEquals(1, repo.listar(propietario, "[primaria]", habilidad, false, pagina).getTotalElements());
                assertTrue(repo.consultar(otro, id).isEmpty());
                assertTrue(repo.listar(otro, "fuente", habilidad, false, pagina).isEmpty());
                var nueva = new Formulario("Revisado", "Texto persistido", habilidad);
                assertFalse(repo.editar(otro, id, nueva, fecha));
                assertFalse(repo.cambiarArchivo(otro, id, true, fecha));
                assertTrue(repo.editar(propietario, id, nueva, fecha));
                assertEquals("Texto persistido", repo.consultar(propietario, id).orElseThrow().contenido());
                assertTrue(repo.cambiarArchivo(propietario, id, true, fecha));
                assertFalse(repo.editar(propietario, id, nueva, fecha));
                assertEquals(1, repo.listar(propietario, "", habilidad, true, pagina).getTotalElements());
                assertFalse(repo.cambiarArchivo(otro, id, false, fecha));
                assertTrue(repo.cambiarArchivo(propietario, id, false, fecha));
                assertTrue(repo.listar(propietario, "", habilidad, true, pagina).isEmpty());
            } finally {
                mongo.remove(org.springframework.data.mongodb.core.query.Query.query(
                        org.springframework.data.mongodb.core.query.Criteria.where("propietarioId").is(propietario)), Apunte.class);
            }
        }
    }
}
