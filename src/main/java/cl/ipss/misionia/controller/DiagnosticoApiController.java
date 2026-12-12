package cl.ipss.misionia.controller;

import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import cl.ipss.misionia.service.IDesafioService;
import cl.ipss.misionia.service.PreguntaDiagnostico;

@RestController
public class DiagnosticoApiController {

    private final IDesafioService service;

    public DiagnosticoApiController(IDesafioService service) {
        this.service = service;
    }

    @GetMapping("/api/desafios/diagnostico")
    public ResponseEntity<List<PreguntaDiagnostico>> diagnostico() {
        List<PreguntaDiagnostico> publicados = service.listarDiagnostico().stream()
                .map(PreguntaDiagnostico::desde)
                .toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(publicados);
    }
}
