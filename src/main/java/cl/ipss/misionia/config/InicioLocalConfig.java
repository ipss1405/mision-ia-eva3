package cl.ipss.misionia.config;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ClassPathResource;

import cl.ipss.misionia.dto.DesafioFormulario;
import cl.ipss.misionia.service.IBancoFortalecimiento;
import cl.ipss.misionia.service.IDesafioService;
import cl.ipss.misionia.service.PoliticaClave;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
class InicioLocalConfig {
    @Bean
    @Profile({"demo-local", "preparar-demo"})
    static BeanFactoryPostProcessor validarConfiguracionLocal(Environment entorno) {
        return factory -> {
            if (!"never".equalsIgnoreCase(entorno.getProperty("spring.sql.init.mode"))) {
                throw new IllegalStateException("Los perfiles locales requieren spring.sql.init.mode=never.");
            }
            boolean preparar = entorno.matchesProfiles("preparar-demo");
            if (preparar && entorno.matchesProfiles("demo-local")) {
                throw new IllegalStateException("Usa un solo perfil local a la vez.");
            }
            String esquema = preparar ? "update" : "validate";
            if (!esquema.equalsIgnoreCase(entorno.getProperty("spring.jpa.hibernate.ddl-auto"))) {
                throw new IllegalStateException("Este perfil local requiere ddl-auto=" + esquema + ".");
            }
            if (preparar) {
                if (!"jdbc:h2:file:./data/misionia".equals(entorno.getProperty("spring.datasource.url"))
                        || !Files.notExists(Path.of("data", "misionia.mv.db"), LinkOption.NOFOLLOW_LINKS)) {
                    throw new IllegalStateException("La preparación requiere que data/misionia.mv.db aún no exista.");
                }
                if (entorno.getProperty("MISIONIA_DOCENTE_CORREO", "").isBlank()
                        || !PoliticaClave.esValida(entorno.getProperty("MISIONIA_DOCENTE_CLAVE", ""))) {
                    throw new IllegalStateException("Configura las credenciales privadas del docente inicial.");
                }
            }
        };
    }

    @Bean
    @Profile({"!demo-local & !prod", "prod & aprovisionar-prod & !demo-local & !preparar-demo"})
    ApplicationListener<ApplicationReadyEvent> importarFortalecimiento(IBancoFortalecimiento banco) {
        return evento -> banco.importarBancoInicial();
    }

    @Bean
    @Profile({"preparar-demo", "prod & aprovisionar-prod & !demo-local & !preparar-demo"})
    ApplicationRunner prepararDiagnostico(IDesafioService desafios, ObjectMapper json) {
        return args -> {
            List<DesafioFormulario> inicial;
            try (var archivo = new ClassPathResource("diagnostico/banco-inicial.json").getInputStream()) {
                inicial = json.readValue(archivo, new TypeReference<>() {});
            }
            if (!inicial.stream().map(DesafioFormulario::getOrdenDiagnostico).toList()
                    .equals(IntStream.rangeClosed(1, 8).boxed().toList())) {
                throw new IllegalStateException("El banco inicial debe contener las ocho misiones en orden.");
            }
            desafios.importarBancoInicial(inicial);
        };
    }
}
