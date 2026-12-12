package cl.ipss.misionia.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

@Profile("prod")
@Configuration(proxyBeanMethods = false)
class ProduccionConfig {
    @Bean
    static BeanFactoryPostProcessor validarConfiguracionProd(Environment entorno) {
        return factory -> validar(entorno);
    }

    static void validar(Environment entorno) {
        var url = entorno.getProperty("spring.datasource.url", "");
        var usuario = entorno.getProperty("spring.datasource.username", "");
        var clave = entorno.getProperty("spring.datasource.password", "");
        if (entorno.matchesProfiles("demo-local", "preparar-demo")
                || !url.matches("jdbc:postgresql://[^/?@\\s]+/[^/?\\s]+(?:\\?[^\\s]*)?")
                || url.matches("(?is).*[?&](user|password)=.*")
                || usuario.isBlank() || "sa".equalsIgnoreCase(usuario.strip()) || clave.isBlank()) {
            throw new IllegalStateException("prod requiere PostgreSQL y credenciales independientes en las variables de conexión.");
        }
        if (!"validate".equalsIgnoreCase(entorno.getProperty("spring.jpa.hibernate.ddl-auto"))
                || !"never".equalsIgnoreCase(entorno.getProperty("spring.sql.init.mode"))
                || !"false".equalsIgnoreCase(entorno.getProperty("spring.h2.console.enabled"))
                || !"org.postgresql.Driver".equals(entorno.getProperty("spring.datasource.driver-class-name"))) {
            throw new IllegalStateException("prod requiere el controlador PostgreSQL, validación del esquema y consola H2 deshabilitada.");
        }
    }
}
