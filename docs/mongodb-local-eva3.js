const root = db.getSiblingDB("admin");
const database = db.getSiblingDB("misionia_biblioteca_dev");
const admin = "eva3_local_admin";
const app = "eva3_biblioteca_local";
const adminKey = process.env.EVA3_MONGO_ADMIN_KEY;
const appKey = process.env.EVA3_MONGO_APP_KEY;

if (!adminKey || !appKey) throw new Error("Faltan las claves locales.");
if (process.env.EVA3_MONGO_OPERATION === "crear-admin") {
    root.createUser({user: admin, pwd: adminKey, roles: ["root"]});
} else {
    if (root.auth(admin, adminKey).ok !== 1) throw new Error("MongoDB local rechazó la autenticación.");
    if (process.env.EVA3_MONGO_OPERATION === "cerrar") {
        try { root.adminCommand({shutdown: 1}); }
        catch (e) { if (e.name !== "MongoNetworkError") throw e; }
    } else {
        const rol = "biblioteca_local";
        const privilegios = [
            {resource: {db: database.getName(), collection: "apuntes_estudiante"}, actions: ["find", "insert", "update"]},
            {resource: {db: database.getName(), collection: "identidades_biblioteca_local"}, actions: ["find", "insert"]}
        ];
        if (!database.getRole(rol)) database.createRole({role: rol, privileges: privilegios, roles: []});
        else database.updateRole(rol, {privileges: privilegios, roles: []});
        if (!database.getUser(app)) database.createUser({user: app, pwd: appKey, roles: [rol]});
        db = database;
        load(process.env.EVA3_MONGO_INIT);
        if (!database.getCollectionNames().includes("identidades_biblioteca_local")) {
            database.createCollection("identidades_biblioteca_local");
        }
        const local = new Mongo("mongodb://127.0.0.1:" + process.env.EVA3_MONGO_PORT);
        const limitado = local.getDB(database.getName());
        if (limitado.auth(app, appKey).ok !== 1 || limitado.runCommand({ping: 1}).ok !== 1) {
            throw new Error("La cuenta de Biblioteca local no está lista.");
        }
        limitado.apuntes_estudiante.findOne({}, {_id: 1});
    }
}
