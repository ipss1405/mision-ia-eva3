{
    // Ejecutar con mongosh conectado a la base del ambiente y una cuenta de inicialización.
    const bases = ["misionia_biblioteca_dev", "misionia_biblioteca_test", "misionia_biblioteca_prod"];
    if (!bases.includes(db.getName())) {
        throw new Error("Selecciona una base de Biblioteca reconocida.");
    }

    const nombre = "apuntes_estudiante";
    const validador = {
        $jsonSchema: {
            bsonType: "object",
            required: ["propietarioId", "titulo", "contenido", "categoria", "creadoEn", "actualizadoEn"],
            properties: {
                _id: {bsonType: "objectId"},
                propietarioId: {bsonType: "long", minimum: 1},
                titulo: {bsonType: "string", minLength: 1, maxLength: 120},
                contenido: {bsonType: "string", minLength: 1, maxLength: 5000},
                categoria: {enum: ["RAZONAMIENTO_LOGICO", "PENSAMIENTO_CRITICO", "VERIFICACION_INFORMACION",
                    "RESOLUCION_PROBLEMAS", "AUTONOMIA_IA"]},
                creadoEn: {bsonType: "date"},
                actualizadoEn: {bsonType: "date"},
                archivadoEn: {bsonType: ["date", "null"]}
            }
        }
    };

    const opciones = {validator: validador, validationLevel: "strict", validationAction: "error"};
    const resultado = db.getCollectionInfos({name: nombre}).length === 0
        ? db.createCollection(nombre, opciones)
        : db.runCommand({collMod: nombre, ...opciones});
    if (resultado.ok !== 1) {
        throw new Error("No se pudo aplicar el validador de Biblioteca.");
    }

    db.getCollection(nombre).createIndex(
        {propietarioId: 1, archivadoEn: 1, actualizadoEn: -1, _id: -1},
        {name: "apunte_propietario_estado_fecha"});
}
