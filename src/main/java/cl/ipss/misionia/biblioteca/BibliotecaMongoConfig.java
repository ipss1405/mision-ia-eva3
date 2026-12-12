package cl.ipss.misionia.biblioteca;

import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.data.mongodb.core.MongoTemplate;

@Configuration(proxyBeanMethods = false)
@Profile("biblioteca")
class BibliotecaMongoConfig {

    @Bean(destroyMethod = "close")
    MongoClient bibliotecaMongoClient(Environment entorno) {
        ConnectionString conexion = conexion(entorno);
        return MongoClients.create(MongoClientSettings.builder()
                .applyConnectionString(conexion)
                .applyToClusterSettings(config -> config.serverSelectionTimeout(5, TimeUnit.SECONDS))
                .build());
    }

    @Bean
    MongoTemplate bibliotecaMongoTemplate(MongoClient bibliotecaMongoClient, Environment entorno) {
        return new MongoTemplate(bibliotecaMongoClient, base(entorno));
    }

    static String base(Environment entorno) {
        boolean prod = entorno.matchesProfiles("prod");
        boolean pruebas = entorno.matchesProfiles("biblioteca-test");
        if (prod && pruebas) {
            throw new IllegalStateException("Los ambientes MongoDB de producción y pruebas son incompatibles.");
        }
        return "misionia_biblioteca_" + (prod ? "prod" : pruebas ? "test" : "dev");
    }

    static ConnectionString conexion(Environment entorno) {
        return conexion(entorno, ConnectionString::new);
    }

    static ConnectionString conexion(Environment entorno, Function<String, ConnectionString> interpretarUri) {
        String base = base(entorno);
        boolean prod = entorno.matchesProfiles("prod");
        String variable = prod ? "MISIONIA_MONGO_PROD_URI"
                : entorno.matchesProfiles("biblioteca-test") ? "MISIONIA_MONGO_TEST_URI" : "MISIONIA_MONGO_DEV_URI";
        String uri = entorno.getProperty(variable, "");
        if (uri.isBlank()) {
            throw new IllegalStateException("Falta configurar " + variable + ".");
        }
        boolean local = entorno.matchesProfiles("demo-local & !prod & !biblioteca-test");
        if (local && !uri.startsWith("mongodb://")) {
            throw new IllegalStateException("Biblioteca local requiere una conexión directa de loopback.");
        }
        ConnectionString conexion;
        try {
            conexion = interpretarUri.apply(uri);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Formato inválido en " + variable + ".");
        }
        if (!base.equals(conexion.getDatabase()) || Boolean.TRUE.equals(conexion.getSslInvalidHostnameAllowed())
                || (local && (conexion.getHosts().size() != 1
                        || !conexion.getHosts().getFirst().matches("127[.]0[.]0[.]1:(27018|27028)")
                        || !Boolean.TRUE.equals(conexion.isDirectConnection())
                        || conexion.getCredential() == null
                        || !"eva3_biblioteca_local".equals(conexion.getCredential().getUserName())
                        || !base.equals(conexion.getCredential().getSource())))
                || (prod && (!uri.startsWith("mongodb+srv://") || conexion.getCredential() == null
                        || !Boolean.TRUE.equals(conexion.getSslEnabled())))) {
            throw new IllegalStateException("La conexión MongoDB no cumple los requisitos del ambiente activo.");
        }
        return conexion;
    }
}
