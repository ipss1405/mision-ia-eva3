package cl.ipss.misionia.biblioteca;

import java.time.Instant;
import java.util.Optional;
import java.util.regex.Pattern;

import org.bson.types.ObjectId;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.biblioteca.ApunteDtos.Formulario;

@Repository
@Profile("biblioteca")
class ApunteRepository {

    private final MongoTemplate mongo;

    ApunteRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    Apunte insertar(Apunte apunte) {
        return mongo.insert(apunte);
    }

    Optional<Apunte> consultar(Long propietario, ObjectId id) {
        return Optional.ofNullable(mongo.findOne(Query.query(propiedad(propietario, id)), Apunte.class));
    }

    Page<Apunte> listar(Long propietario, String texto, Habilidad categoria, boolean archivado, Pageable pagina) {
        Criteria filtros = Criteria.where("propietarioId").is(propietario);
        estado(filtros, archivado);
        if (categoria != null) {
            filtros.and("categoria").is(categoria);
        }
        if (!texto.isBlank()) {
            filtros.and("titulo").regex(Pattern.compile(Pattern.quote(texto),
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
        }
        Query consulta = Query.query(filtros);
        long total = mongo.count(consulta, Apunte.class);
        consulta.with(pagina);
        consulta.fields().exclude("contenido");
        return new PageImpl<>(mongo.find(consulta, Apunte.class), pagina, total);
    }

    boolean editar(Long propietario, ObjectId id, Formulario datos, Instant ahora) {
        return modificar(estado(propiedad(propietario, id), false),
                new Update().set("titulo", datos.titulo()).set("contenido", datos.contenido())
                        .set("categoria", datos.categoria()).set("actualizadoEn", ahora));
    }

    boolean cambiarArchivo(Long propietario, ObjectId id, boolean archivar, Instant ahora) {
        return modificar(estado(propiedad(propietario, id), !archivar),
                new Update().set("archivadoEn", archivar ? ahora : null).set("actualizadoEn", ahora));
    }

    private boolean modificar(Criteria criterios, Update cambios) {
        return mongo.updateFirst(Query.query(criterios), cambios, Apunte.class).getMatchedCount() == 1;
    }

    private Criteria propiedad(Long propietario, ObjectId id) {
        return Criteria.where("propietarioId").is(propietario).and("_id").is(id);
    }

    private Criteria estado(Criteria criterios, boolean archivado) {
        return archivado ? criterios.and("archivadoEn").ne(null) : criterios.and("archivadoEn").is(null);
    }
}
