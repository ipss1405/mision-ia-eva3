package cl.ipss.misionia.biblioteca;

import java.time.Instant;

import org.bson.types.ObjectId;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import cl.ipss.misionia.entity.Habilidad;

@Document("apuntes_estudiante")
record Apunte(@Id ObjectId id, Long propietarioId, String titulo, String contenido, Habilidad categoria,
        Instant creadoEn, Instant actualizadoEn, Instant archivadoEn) {}
