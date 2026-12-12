package cl.ipss.misionia.controller;

import java.security.Principal;
import java.util.NoSuchElementException;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import cl.ipss.misionia.service.IFortalecimientoService;
import cl.ipss.misionia.service.IFortalecimientoService.Estado;

@Controller
public class FortalecimientoController {
    private final IFortalecimientoService servicio;

    public FortalecimientoController(IFortalecimientoService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/fortalecimiento")
    public String pagina() {
        return "fortalecimiento";
    }

    @GetMapping("/api/fortalecimiento/preparacion")
    public ResponseEntity<IFortalecimientoService.Preparacion> preparar(Principal estudiante,
            @RequestParam UUID diagnostico) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(servicio.preparar(diagnostico, estudiante.getName()));
    }

    @PostMapping("/api/fortalecimiento")
    public ResponseEntity<Estado> iniciar(Principal estudiante, @Valid @RequestBody Inicio inicio) {
        return respuesta(servicio.iniciar(inicio.diagnosticoId(), estudiante.getName()));
    }

    @GetMapping("/api/fortalecimiento/{id}")
    public ResponseEntity<Estado> consultar(Principal estudiante, @PathVariable UUID id) {
        return respuesta(servicio.consultar(id, estudiante.getName()));
    }

    @PostMapping("/api/fortalecimiento/{id}/respuestas")
    public ResponseEntity<Estado> responder(Principal estudiante, @PathVariable UUID id,
            @Valid @RequestBody Respuesta respuesta) {
        return respuesta(servicio.responder(id, estudiante.getName(), respuesta.actividad(), respuesta.respuesta()));
    }

    @PostMapping("/api/fortalecimiento/{id}/repetir")
    public ResponseEntity<Estado> repetir(Principal estudiante, @PathVariable UUID id) {
        return respuesta(servicio.repetir(id, estudiante.getName()));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ProblemDetail> noDisponible() {
        return error(HttpStatus.NOT_FOUND, "El diagnóstico o la práctica no están disponibles.");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ProblemDetail> invalida(IllegalArgumentException ex) {
        return error(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> datosDeFormularioInvalidos() {
        return error(HttpStatus.BAD_REQUEST, "Selecciona una alternativa o escribe una respuesta de hasta 120 caracteres.");
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ProblemDetail> fueraDeSecuencia(IllegalStateException ex) {
        return error(HttpStatus.CONFLICT, ex.getMessage());
    }

    private static ResponseEntity<Estado> respuesta(Estado estado) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(estado);
    }

    private static ResponseEntity<ProblemDetail> error(HttpStatus codigo, String mensaje) {
        return ResponseEntity.status(codigo).cacheControl(CacheControl.noStore())
                .body(ProblemDetail.forStatusAndDetail(codigo, mensaje));
    }

    public record Inicio(@NotNull UUID diagnosticoId) {}
    public record Respuesta(@NotNull @Min(1) @Max(4) Integer actividad, @NotBlank @Size(max = 120) String respuesta) {}
}
