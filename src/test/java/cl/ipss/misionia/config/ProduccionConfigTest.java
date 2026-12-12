package cl.ipss.misionia.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Profiles;
import org.springframework.mock.env.MockEnvironment;

class ProduccionConfigTest {
    @Test
    void rechazaH2CredencialesLocalesYConfiguracionesQueModificanElEsquema() {
        assertThrows(IllegalStateException.class, () -> ProduccionConfig.validar(entorno()
                .withProperty("spring.datasource.url", "jdbc:h2:mem:produccion")));
        assertThrows(IllegalStateException.class, () -> ProduccionConfig.validar(entorno()
                .withProperty("spring.datasource.username", "sa")));
        assertThrows(IllegalStateException.class, () -> ProduccionConfig.validar(entorno()
                .withProperty("spring.datasource.password", "")));
        assertThrows(IllegalStateException.class, () -> ProduccionConfig.validar(entorno()
                .withProperty("spring.datasource.url", "jdbc:postgresql://localhost/base?user=otro")));
        assertThrows(IllegalStateException.class, () -> ProduccionConfig.validar(entorno()
                .withProperty("spring.jpa.hibernate.ddl-auto", "update")));
        var combinados = entorno();
        combinados.setActiveProfiles("prod", "demo-local");
        assertThrows(IllegalStateException.class, () -> ProduccionConfig.validar(combinados));
        assertDoesNotThrow(() -> ProduccionConfig.validar(entorno()));
    }

    @Test
    void produccionExigeAprovisionamientoExplicitoParaDocenteYAmbosBancos() {
        validarPerfilDeBean(SeguridadConfig.class, "docenteInicial");
        validarPerfilDeBean(InicioLocalConfig.class, "prepararDiagnostico");
        validarPerfilDeBean(InicioLocalConfig.class, "importarFortalecimiento");
    }

    private static void validarPerfilDeBean(Class<?> configuracion, String nombre) {
        var metodo = java.util.Arrays.stream(configuracion.getDeclaredMethods())
                .filter(m -> m.getName().equals(nombre)).findFirst().orElseThrow();
        var perfiles = Profiles.of(metodo.getAnnotation(Profile.class).value());
        var entorno = entorno();
        assertFalse(entorno.acceptsProfiles(perfiles), nombre);
        entorno.addActiveProfile("aprovisionar-prod");
        assertTrue(entorno.acceptsProfiles(perfiles), nombre);
    }

    private static MockEnvironment entorno() {
        var entorno = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:postgresql://localhost/base?currentSchema=misionia&sslmode=verify-full")
                .withProperty("spring.datasource.username", "rol-de-prueba")
                .withProperty("spring.datasource.password", "valor-ficticio-de-prueba")
                .withProperty("spring.datasource.driver-class-name", "org.postgresql.Driver")
                .withProperty("spring.jpa.hibernate.ddl-auto", "validate")
                .withProperty("spring.sql.init.mode", "never")
                .withProperty("spring.h2.console.enabled", "false");
        entorno.setActiveProfiles("prod");
        return entorno;
    }
}
