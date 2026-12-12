package cl.ipss.misionia.controller;

import java.util.NoSuchElementException;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

@ControllerAdvice(assignableTypes = {ActividadFortalecimientoController.class, SeguimientoDocenteController.class})
public class ManejoGlobalExcepciones {

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Void> recursoNoDisponible() {
        return ResponseEntity.notFound().build();
    }
}
