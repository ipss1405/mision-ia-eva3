package cl.ipss.misionia.config;

import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;

import cl.ipss.misionia.service.IUsuarioService;
import cl.ipss.misionia.service.PoliticaClave;

@Configuration
public class SeguridadConfig {
    @Bean
    SecurityFilterChain seguridad(HttpSecurity http,
            @Qualifier("regresoConsolaH2") ObjectProvider<AuthenticationSuccessHandler> regresoConsola) throws Exception {
        return http
                .authorizeHttpRequests(reglas -> reglas
                        .requestMatchers("/", "/login", "/registro", "/error", "/css/**", "/img/**", "/js/**", "/favicon.ico").permitAll()
                        .requestMatchers("/h2-console", "/h2-console/**").denyAll()
                        .requestMatchers("/admin", "/admin/**").hasRole("DOCENTE")
                        .requestMatchers("/diagnostico", "/perfil", "/ruta", "/fortalecimiento", "/biblioteca", "/biblioteca/**", "/api/**").hasRole("ESTUDIANTE")
                        .requestMatchers("/sesion", "/sesion/vigente").authenticated()
                        .anyRequest().denyAll())
                .exceptionHandling(errores -> errores.defaultAuthenticationEntryPointFor(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                        PathPatternRequestMatcher.withDefaults().matcher("/api/**"))
                        .defaultAuthenticationEntryPointFor(new LoginUrlAuthenticationEntryPoint("/login"),
                                AnyRequestMatcher.INSTANCE))
                .formLogin(login -> {
                    login.loginPage("/login").usernameParameter("correo")
                            .defaultSuccessUrl("/sesion", true).permitAll();
                    regresoConsola.ifAvailable(login::successHandler);
                })
                .logout(salida -> salida
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessUrl("/"))
                .httpBasic(AbstractHttpConfigurer::disable)
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    @Profile({"!demo-local & !prod", "prod & aprovisionar-prod & !demo-local & !preparar-demo"})
    ApplicationRunner docenteInicial(IUsuarioService usuarios, Validator validador,
            @Value("${MISIONIA_DOCENTE_CORREO:}") String correo,
            @Value("${MISIONIA_DOCENTE_CLAVE:}") String clave) {
        return args -> {
            if (correo.isEmpty() && clave.isEmpty()) {
                return;
            }
            var datos = new CorreoDocente(correo.strip());
            if (!validador.validate(datos).isEmpty() || !PoliticaClave.esValida(clave)) {
                throw new IllegalStateException("Revisa las variables de la cuenta docente inicial.");
            }
            usuarios.crearDocenteInicial(datos.correo(), clave);
        };
    }

    private record CorreoDocente(@NotBlank @Email @Size(max = 254) String correo) {}
}
