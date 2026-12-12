package cl.ipss.misionia.biblioteca;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;

import com.mongodb.client.result.UpdateResult;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.UpdateDefinition;

import cl.ipss.misionia.biblioteca.ApunteDtos.Formulario;
import cl.ipss.misionia.entity.Habilidad;

class ApunteRepositoryTest {

    @Test
    void consultaYModificaSiemprePorApunteYPropietario() {
        var mongo = mock(MongoTemplate.class);
        var repo = new ApunteRepository(mongo);
        var id = new ObjectId();
        var formulario = new Formulario("Fuente", "Datos", Habilidad.VERIFICACION_INFORMACION);
        when(mongo.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(Apunte.class)))
                .thenReturn(UpdateResult.acknowledged(0, 0L, null));

        assertTrue(repo.consultar(7L, id).isEmpty());
        assertFalse(repo.editar(7L, id, formulario, Instant.now()));
        assertFalse(repo.cambiarArchivo(7L, id, true, Instant.now()));
        assertFalse(repo.cambiarArchivo(7L, id, false, Instant.now()));

        var consultas = ArgumentCaptor.forClass(Query.class);
        verify(mongo).findOne(consultas.capture(), eq(Apunte.class));
        verify(mongo, times(3)).updateFirst(consultas.capture(), any(UpdateDefinition.class), eq(Apunte.class));
        for (var consulta : consultas.getAllValues()) {
            assertEquals(7L, consulta.getQueryObject().get("propietarioId"));
            assertEquals(id, consulta.getQueryObject().get("_id"));
        }
    }

    @Test
    void filtraPorPropietarioCategoriaEstadoYBuscaComoTextoLiteral() {
        var mongo = mock(MongoTemplate.class);
        var repo = new ApunteRepository(mongo);
        when(mongo.find(any(Query.class), eq(Apunte.class))).thenReturn(List.of());
        repo.listar(7L, "dato[1]", Habilidad.PENSAMIENTO_CRITICO, false,
                PageRequest.of(1, 12, Sort.by(Sort.Direction.DESC, "actualizadoEn", "id")));
        var consulta = ArgumentCaptor.forClass(Query.class);
        verify(mongo).find(consulta.capture(), eq(Apunte.class));
        var pagina = consulta.getValue();
        assertEquals(12, pagina.getSkip());
        assertEquals(12, pagina.getLimit());
        assertEquals(7L, pagina.getQueryObject().get("propietarioId"));
        assertTrue(pagina.getQueryObject().containsKey("archivadoEn"));
        assertEquals(Habilidad.PENSAMIENTO_CRITICO, pagina.getQueryObject().get("categoria"));
        var expresion = (java.util.regex.Pattern) pagina.getQueryObject().get("titulo");
        assertTrue(expresion.matcher("DATO[1]").find());
        assertFalse(expresion.matcher("dato1").find());
    }
}
