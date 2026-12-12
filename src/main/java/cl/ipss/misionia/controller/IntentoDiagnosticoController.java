package cl.ipss.misionia.controller;

import java.security.Principal;
import java.util.NoSuchElementException;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import cl.ipss.misionia.service.IIntentoDiagnosticoService;
import cl.ipss.misionia.service.IIntentoDiagnosticoService.Confirmacion;
import cl.ipss.misionia.service.IIntentoDiagnosticoService.EstadoIntento;
import cl.ipss.misionia.service.IIntentoDiagnosticoService.Resultado;
import cl.ipss.misionia.service.IIntentoDiagnosticoService.Seleccion;

@RestController
@RequestMapping("/api/intentos")
public class IntentoDiagnosticoController {

    private final IIntentoDiagnosticoService service;

    public IntentoDiagnosticoController(IIntentoDiagnosticoService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<EstadoIntento> crear(Principal usuario) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(service.crear(usuario.getName()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<EstadoIntento> estado(@PathVariable UUID id, Principal usuario) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.obtenerEstado(id, usuario.getName()));
    }

    @PostMapping("/{id}/respuestas")
    public ResponseEntity<Confirmacion> confirmar(@PathVariable UUID id, Principal usuario, @RequestBody Seleccion seleccion) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.confirmar(id, usuario.getName(), seleccion));
    }

    @GetMapping("/{id}/resultado")
    public ResponseEntity<Resultado> resultado(@PathVariable UUID id, Principal usuario) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.obtenerResultado(id, usuario.getName()));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ProblemDetail> noDisponible() {
        return error(HttpStatus.NOT_FOUND, "El intento solicitado no está disponible.");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ProblemDetail> invalido(IllegalArgumentException ex) {
        return error(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ProblemDetail> conflicto(IllegalStateException ex) {
        return error(HttpStatus.CONFLICT, ex.getMessage());
    }

    private ResponseEntity<ProblemDetail> error(HttpStatus estado, String mensaje) {
        return ResponseEntity.status(estado).cacheControl(CacheControl.noStore())
                .body(ProblemDetail.forStatusAndDetail(estado, mensaje));
    }

}
