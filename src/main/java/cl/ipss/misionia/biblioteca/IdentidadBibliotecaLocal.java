package cl.ipss.misionia.biblioteca;

import static com.mongodb.client.model.Filters.eq;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import com.mongodb.MongoWriteException;
import org.bson.Document;
import org.springframework.context.annotation.Profile;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import cl.ipss.misionia.entity.Usuario;

@Component
@Profile("demo-local & biblioteca & !prod & !biblioteca-test")
class IdentidadBibliotecaLocal {
    private final MongoTemplate mongo;

    IdentidadBibliotecaLocal(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    void comprobar(Usuario usuario) {
        var filtro = eq("_id", usuario.getId());
        var identidades = mongo.getCollection("identidades_biblioteca_local");
        String esperada = huella(usuario);
        var identidad = identidades.find(filtro).first();
        if (identidad == null) {
            // Los apuntes sin vínculo requieren reconciliación explícita.
            if (mongo.getCollection("apuntes_estudiante").find(eq("propietarioId", usuario.getId())).first() != null) {
                throw denegada();
            }
            try {
                identidades.insertOne(new Document("_id", usuario.getId()).append("huella", esperada));
                return;
            } catch (MongoWriteException ex) {
                if (ex.getError().getCode() != 11000) {
                    throw ex;
                }
                identidad = identidades.find(filtro).first();
            }
        }
        if (identidad == null || !esperada.equals(identidad.getString("huella"))) {
            throw denegada();
        }
    }

    private static AccessDeniedException denegada() {
        return new AccessDeniedException("La identidad local de Biblioteca requiere revisión.");
    }

    private static String huella(Usuario usuario) {
        try {
            var valor = usuario.getId() + "\0" + usuario.getCorreo() + "\0" + usuario.getClaveHash();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(valor.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 no está disponible.", ex);
        }
    }
}
