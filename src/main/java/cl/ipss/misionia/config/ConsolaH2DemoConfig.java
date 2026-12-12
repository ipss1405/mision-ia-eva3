package cl.ipss.misionia.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.security.autoconfigure.web.servlet.PathRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.IpAddressAuthorizationManager;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;

@Configuration(proxyBeanMethods = false)
@Profile("demo-local")
class ConsolaH2DemoConfig {
    private final HttpSessionRequestCache solicitudesConsola = new HttpSessionRequestCache();

    ConsolaH2DemoConfig() {
        solicitudesConsola.setSessionAttrName("MISIONIA_H2_SAVED_REQUEST");
        solicitudesConsola.setRequestMatcher(request -> HttpMethod.GET.matches(request.getMethod()));
    }

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    SecurityFilterChain seguridadConsolaH2(HttpSecurity http) throws Exception {
        return http
                .securityMatcher(PathRequest.toH2Console())
                .requestCache(cache -> cache.requestCache(solicitudesConsola))
                .authorizeHttpRequests(reglas -> reglas.anyRequest().access(AuthorizationManagers.allOf(
                        IpAddressAuthorizationManager.hasIpAddress("127.0.0.1"),
                        AuthorityAuthorizationManager.hasRole("DOCENTE"))))
                .exceptionHandling(errores -> errores
                        .authenticationEntryPoint(new LoginUrlAuthenticationEntryPoint("/login")))
                .csrf(AbstractHttpConfigurer::disable)
                .headers(headers -> headers.frameOptions(frames -> frames.sameOrigin()))
                .build();
    }

    @Bean
    AuthenticationSuccessHandler regresoConsolaH2(@Value("${spring.h2.console.path:/h2-console}") String ruta) {
        var normal = redireccionFija("/sesion");
        var consola = redireccionFija(ruta.endsWith("/") ? ruta : ruta + "/");

        return (request, response, autenticacion) -> {
            var pendiente = solicitudesConsola.getRequest(request, response);
            solicitudesConsola.removeRequest(request, response);

            boolean docente = autenticacion.getAuthorities().stream()
                    .anyMatch(autoridad -> "ROLE_DOCENTE".equals(autoridad.getAuthority()));
            var destino = pendiente != null && docente ? consola : normal;
            destino.onAuthenticationSuccess(request, response, autenticacion);
        };
    }
    private static SavedRequestAwareAuthenticationSuccessHandler redireccionFija(String ruta) {
        var manejador = new SavedRequestAwareAuthenticationSuccessHandler();
        manejador.setDefaultTargetUrl(ruta);
        manejador.setAlwaysUseDefaultTargetUrl(true);
        return manejador;
    }
}
