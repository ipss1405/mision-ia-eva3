package cl.ipss.misionia.biblioteca;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.function.Function;

import com.mongodb.ConnectionString;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class BibliotecaMongoConfigTest {

    @Test
    void seleccionaLaBaseDelAmbienteYRechazaCruces() {
        var entorno = new MockEnvironment()
                .withProperty("MISIONIA_MONGO_DEV_URI", "mongodb://127.0.0.1/misionia_biblioteca_dev")
                .withProperty("MISIONIA_MONGO_TEST_URI", "mongodb://127.0.0.1/misionia_biblioteca_test");
        assertEquals("misionia_biblioteca_dev", BibliotecaMongoConfig.conexion(entorno).getDatabase());
        entorno.setActiveProfiles("biblioteca-test");
        assertEquals("misionia_biblioteca_test", BibliotecaMongoConfig.conexion(entorno).getDatabase());
        entorno.setProperty("MISIONIA_MONGO_TEST_URI", entorno.getProperty("MISIONIA_MONGO_DEV_URI"));
        assertThrows(IllegalStateException.class, () -> BibliotecaMongoConfig.conexion(entorno));
        entorno.setActiveProfiles("biblioteca-test", "prod");
        assertThrows(IllegalStateException.class, () -> BibliotecaMongoConfig.base(entorno));
    }

    @Test
    void exigeConexionDeProduccionAutenticadaYConTls() {
        String variable = "MISIONIA_MONGO_PROD_URI";
        String uri = "mongodb+srv://ejemplo:prueba@atlas.example.test/misionia_biblioteca_prod";
        var entorno = new MockEnvironment().withProperty(variable, uri);
        entorno.setActiveProfiles("prod");
        Function<String, ConnectionString> interpretarUri = valor -> new ConnectionString(valor, (nombre, tipo) -> switch (tipo) {
            case "TXT" -> {
                assertEquals("atlas.example.test", nombre);
                yield List.of("authSource=admin");
            }
            default -> throw new AssertionError("Consulta DNS inesperada: " + tipo);
        });

        var conexion = BibliotecaMongoConfig.conexion(entorno, interpretarUri);
        assertTrue(conexion.getSslEnabled());
        assertEquals("misionia_biblioteca_prod", conexion.getDatabase());
        assertEquals("ejemplo", conexion.getCredential().getUserName());
        assertEquals("admin", conexion.getCredential().getSource());

        for (String invalida : List.of(uri + "?tls=false", uri + "?tlsAllowInvalidHostnames=true",
                uri.replace("ejemplo:prueba@", ""), uri.replace("misionia_biblioteca_prod", "misionia_biblioteca_test"),
                "mongodb://ejemplo:prueba@127.0.0.1/misionia_biblioteca_prod?tls=true")) {
            entorno.setProperty(variable, invalida);
            assertThrows(IllegalStateException.class, () -> BibliotecaMongoConfig.conexion(entorno, interpretarUri));
        }
    }

    @Test
    void exigeLoopbackAutenticadoYConexionDirectaParaDemoLocal() {
        String variable = "MISIONIA_MONGO_DEV_URI";
        String local = "mongodb://eva3_biblioteca_local:prueba@127.0.0.1:27018/misionia_biblioteca_dev"
                + "?authSource=misionia_biblioteca_dev&directConnection=true";
        var entorno = new MockEnvironment().withProperty(variable, local);
        entorno.setActiveProfiles("demo-local", "biblioteca");
        assertEquals(List.of("127.0.0.1:27018"), BibliotecaMongoConfig.conexion(entorno).getHosts());

        for (String invalida : List.of(local.replace("127.0.0.1", "atlas.example.test"),
                local.replace("27018", "27017"), local.replace("directConnection=true", "directConnection=false"),
                local.replace("eva3_biblioteca_local:prueba@", ""))) {
            entorno.setProperty(variable, invalida);
            assertThrows(IllegalStateException.class, () -> BibliotecaMongoConfig.conexion(entorno));
        }
    }
}
