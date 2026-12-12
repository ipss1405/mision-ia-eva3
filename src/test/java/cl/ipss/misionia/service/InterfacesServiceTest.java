package cl.ipss.misionia.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.transaction.interceptor.TransactionAttributeSource;

import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.PracticaFortalecimiento.Nivel;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "server.address=127.0.0.1",
    "spring.datasource.url=jdbc:h2:mem:misionia-interfaces-test",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.sql.init.mode=always",
    "MISIONIA_DOCENTE_CORREO=",
    "MISIONIA_DOCENTE_CLAVE="
})
@Import(InterfacesServiceTest.FalloDePrueba.class)
class InterfacesServiceTest {
    @TestComponent
    @RestController
    static class FalloDePrueba {
        @GetMapping("/admin/fallo-exclusivo-de-prueba")
        void fallar() {
            throw new IllegalStateException("mensaje-interno-no-publico");
        }
    }
    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");
    private static final String CLAVE = "Clave-local-prueba-42";

    @Autowired ApplicationContext contexto;
    @Autowired IUsuarioService usuarios;
    @Autowired IDesafioService desafios;
    @Autowired TransactionAttributeSource transacciones;
    @LocalServerPort int puerto;

    @Test
    void springResuelveLasSieteInterfacesYConservaUnSoloServicioDeAutenticacion() {
        Map<Class<?>, Class<?>> servicios = Map.of(
                ICampusService.class, CampusServiceImpl.class,
                IUsuarioService.class, UsuarioServiceImpl.class,
                IDesafioService.class, DesafioServiceImpl.class,
                IIntentoDiagnosticoService.class, IntentoDiagnosticoServiceImpl.class,
                IFortalecimientoService.class, FortalecimientoServiceImpl.class,
                IBancoFortalecimiento.class, BancoFortalecimientoImpl.class,
                ISeguimientoDocenteService.class, SeguimientoDocenteServiceImpl.class);
        servicios.forEach((contrato, implementacion) -> {
            var beans = contexto.getBeansOfType(contrato);
            assertEquals(1, beans.size(), contrato.getSimpleName());
            assertEquals(implementacion, AopUtils.getTargetClass(beans.values().iterator().next()));
        });
        assertEquals(1, contexto.getBeansOfType(UserDetailsService.class).size());
        assertSame(usuarios, contexto.getBean(UserDetailsService.class));
    }

    @Test
    void losContratosMantienenLecturasYEscriturasTransaccionales() throws Exception {
        verificarTransaccion(ICampusService.class, "consultar", true, String.class);
        verificarTransaccion(IDesafioService.class, "listarTodos", true);
        verificarTransaccion(IDesafioService.class, "cambiarEstado", false, Long.class, boolean.class);
        verificarTransaccion(IIntentoDiagnosticoService.class, "buscarPendienteId", true, String.class);
        verificarTransaccion(IIntentoDiagnosticoService.class, "crear", false, String.class);
        verificarTransaccion(IIntentoDiagnosticoService.class, "confirmar", false, UUID.class, String.class,
                IIntentoDiagnosticoService.Seleccion.class);
        verificarTransaccion(IBancoFortalecimiento.class, "seleccionar", true,
                Habilidad.class, Nivel.class, List.class);
        verificarTransaccion(IBancoFortalecimiento.class, "cambiarEstado", false, Long.class, boolean.class);
        verificarTransaccion(IFortalecimientoService.class, "consultarProgreso", true, UUID.class, String.class);
        verificarTransaccion(IFortalecimientoService.class, "repetir", false, UUID.class, String.class);
        verificarTransaccion(ISeguimientoDocenteService.class, "resumen", true);
    }

    @Test
    void autenticacionHttpDeAmbosRolesCampusCrudDocenteEInformePdf() throws Exception {
        String correoEstudiante = "estudiante-interfaces@example.test";
        String correoDocente = "docente-interfaces@example.test";
        assertTrue(usuarios.registrarEstudiante("Estudiante de interfaces", correoEstudiante, CLAVE));
        usuarios.crearDocenteInicial(correoDocente, CLAVE);

        try (var estudiante = cliente(); var docente = cliente()) {
            iniciarSesion(estudiante, correoEstudiante, "/ruta?vista=campus");
            var campus = get(estudiante, "/ruta?vista=campus");
            assertEquals(200, campus.statusCode());
            assertTrue(campus.body().contains("Estudiante de interfaces"));
            assertTrue(campus.body().contains(">COMENZAR</a>"));
            verificarPaginaError(estudiante, "/admin/desafios", 403, "Acceso restringido");
            verificarPaginaError(estudiante, "/fuera-de-las-rutas-permitidas", 403, "Acceso restringido");
            assertEquals(403, post(estudiante, "/api/intentos", Map.of()).statusCode());

            iniciarSesion(docente, correoDocente, "/admin/resumen");
            assertEquals(200, get(docente, "/admin/resumen").statusCode());
            verificarPaginaError(docente, "/ruta?vista=campus", 403, "Acceso restringido");
            verificarPaginaError(docente, "/admin/pagina-inexistente", 404, "Recurso no encontrado");
            var informeNoDisponible = get(docente, "/admin/informes/tipo-inexistente/pdf");
            assertEquals(404, informeNoDisponible.statusCode());
            assertTrue(informeNoDisponible.body().isEmpty());
            verificarPaginaError(docente, "/admin/fallo-exclusivo-de-prueba", 500, "Error interno del sistema");
            try (var anonimo = cliente()) {
                assertEquals(401, get(anonimo, "/api/intentos").statusCode());
            }

            String nuevo = "Desafío de integración de interfaces";
            var formulario = get(docente, "/admin/desafios/nuevo");
            assertEquals(200, formulario.statusCode());
            assertRedireccion(post(docente, "/admin/desafios", datosDesafio(nuevo, csrf(formulario.body()))),
                    "/admin/desafios");
            var creado = desafios.listarTodos().stream().filter(d -> nuevo.equals(d.titulo()))
                    .findFirst().orElseThrow();
            var ruta = "/admin/desafios/" + creado.id();
            assertTrue(get(docente, ruta).body().contains(nuevo));

            String editado = "Desafío de integración editado";
            var edicion = get(docente, ruta + "/editar");
            assertEquals(200, edicion.statusCode());
            assertRedireccion(post(docente, ruta, datosDesafio(editado, csrf(edicion.body()))), "/admin/desafios");
            assertEquals(editado, desafios.obtener(creado.id()).titulo());
            assertRedireccion(post(docente, ruta + "/estado", Map.of(
                    "_csrf", csrf(get(docente, "/admin/desafios").body()), "activo", "false")), "/admin/desafios");
            assertFalse(desafios.obtener(creado.id()).activo());

            var pdf = get(docente, "/admin/informes/general/pdf");
            assertEquals(200, pdf.statusCode());
            assertEquals("application/pdf", pdf.headers().firstValue("Content-Type").orElseThrow());
            assertTrue(pdf.body().startsWith("%PDF-"));
        }
    }

    private void verificarTransaccion(Class<?> contrato, String metodo, boolean soloLectura, Class<?>... parametros)
            throws Exception {
        var bean = contexto.getBean(contrato);
        assertTrue(AopUtils.isAopProxy(bean), contrato.getSimpleName());
        var atributo = transacciones.getTransactionAttribute(
                contrato.getMethod(metodo, parametros), AopUtils.getTargetClass(bean));
        assertNotNull(atributo, metodo);
        assertEquals(soloLectura, atributo.isReadOnly(), metodo);
    }

    private void verificarPaginaError(HttpClient cliente, String ruta, int estado, String titulo) throws Exception {
        var solicitud = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta))
                .header("Accept", "text/html").GET().build();
        var respuesta = cliente.send(solicitud, HttpResponse.BodyHandlers.ofString());
        assertEquals(estado, respuesta.statusCode());
        assertTrue(respuesta.body().contains("<h1>" + titulo + "</h1>"));
        assertFalse(respuesta.body().contains("mensaje-interno-no-publico"));
    }

    private void iniciarSesion(HttpClient cliente, String correo, String destino) throws Exception {
        var acceso = get(cliente, "/login");
        assertEquals(200, acceso.statusCode());
        assertRedireccion(post(cliente, "/login",
                Map.of("correo", correo, "password", CLAVE, "_csrf", csrf(acceso.body()))), "/sesion");
        assertRedireccion(get(cliente, "/sesion"), destino);
    }

    private static HttpClient cliente() {
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER))
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    private HttpResponse<String> get(HttpClient cliente, String ruta) throws Exception {
        return cliente.send(HttpRequest.newBuilder(uri(ruta)).timeout(Duration.ofSeconds(10)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(HttpClient cliente, String ruta, Map<String, String> campos) throws Exception {
        var datos = campos.entrySet().stream().map(campo -> campo.getKey() + "="
                + URLEncoder.encode(campo.getValue(), StandardCharsets.UTF_8)).collect(Collectors.joining("&"));
        return cliente.send(HttpRequest.newBuilder(uri(ruta)).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(datos)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String ruta) {
        return URI.create("http://127.0.0.1:" + puerto + ruta);
    }

    private static String csrf(String html) {
        var token = CSRF.matcher(html);
        assertTrue(token.find(), "Debe existir el token CSRF del formulario");
        return token.group(1);
    }

    private static void assertRedireccion(HttpResponse<String> respuesta, String destino) {
        assertEquals(302, respuesta.statusCode());
        var ubicacion = URI.create(respuesta.headers().firstValue("Location").orElseThrow());
        assertEquals(destino, ubicacion.getRawPath() +
                (ubicacion.getRawQuery() == null ? "" : "?" + ubicacion.getRawQuery()));
    }

    private static Map<String, String> datosDesafio(String titulo, String csrf) {
        return Map.of("_csrf", csrf, "titulo", titulo, "enunciado", "Selecciona una alternativa.",
                "opcionA", "Primera", "opcionB", "Segunda", "respuestaCorrecta", "A",
                "habilidadPrincipal", "RAZONAMIENTO_LOGICO", "puntajeJuego", "350");
    }
}
