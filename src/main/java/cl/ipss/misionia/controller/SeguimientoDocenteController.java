package cl.ipss.misionia.controller;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import cl.ipss.misionia.service.ISeguimientoDocenteService;

@Controller
@RequestMapping("/admin")
public class SeguimientoDocenteController {
    private final ISeguimientoDocenteService seguimiento;

    public SeguimientoDocenteController(ISeguimientoDocenteService seguimiento) {
        this.seguimiento = seguimiento;
    }

    @ModelAttribute
    void protegerCache(HttpServletResponse respuesta) {
        respuesta.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
    }

    @GetMapping({"", "/resumen"})
    public String resumen(Model modelo) {
        modelo.addAttribute("resumen", seguimiento.resumen());
        return "admin/resumen";
    }

    @GetMapping("/resultados")
    public String resultados(@RequestParam(defaultValue = "") String buscar,
            @RequestParam(defaultValue = "0") int page, Model modelo) {
        var pagina = seguimiento.estudiantes(buscar, PageRequest.of(Math.max(0, page), 12, Sort.by("nombre", "id")));
        modelo.addAttribute("pagina", pagina);
        modelo.addAttribute("buscar", buscar);
        modelo.addAttribute("estudiantes", pagina.getContent());
        return "admin/resultados";
    }

    @GetMapping("/resultados/{id}")
    public String detalle(@PathVariable long id, Model modelo) {
        modelo.addAttribute("detalle", seguimiento.detalle(id));
        return "admin/resultado";
    }

    @GetMapping("/informes")
    public String informes(@RequestParam(required = false) Long estudiante, Model modelo) {
        modelo.addAttribute("estudiantes", seguimiento.selectorEstudiantes());
        modelo.addAttribute("seleccion", estudiante);
        return "admin/informes";
    }

    @GetMapping("/informes/{tipo}")
    public String informe(@PathVariable String tipo, @RequestParam(required = false) Long estudiante, Model modelo) {
        var informe = construirInforme(tipo, estudiante);
        modelo.addAttribute("informe", informe);
        modelo.addAttribute("tipo", tipo);
        modelo.addAttribute("seleccion", estudiante);
        return "admin/informe";
    }

    @GetMapping("/informes/{tipo}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable String tipo, @RequestParam(required = false) Long estudiante) {
        var informe = construirInforme(tipo, estudiante);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("mision-ia-" + tipo + ".pdf").build().toString())
                .body(InformeDocentePdf.generar(informe.titulo(), informe.lineas()));
    }

    private Informe construirInforme(String tipo, Long id) {
        var lineas = new ArrayList<String>();
        if ("general".equals(tipo)) {
            seguimiento.estudiantes().forEach(e -> {
                lineas.add(e.nombre() + " · " + e.correo());
                lineas.add("Diagnóstico: " + porcentaje(e.diagnostico()) + " | Fortalecimiento: " + puntaje(e.practica()));
                lineas.add("");
            });
            return new Informe("Informe general de estudiantes", lineas);
        }
        if (!List.of("diagnostico", "fortalecimiento").contains(tipo)) throw new NoSuchElementException();
        if (id == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona un estudiante.");
        var detalle = seguimiento.detalle(id);
        var estudiante = detalle.estudiante();
        lineas.add(estudiante.nombre() + " · " + estudiante.correo());
        lineas.add("");
        if ("diagnostico".equals(tipo)) {
            if (detalle.diagnostico() == null) {
                lineas.add("Sin diagnóstico completado.");
            } else {
                var r = detalle.diagnostico();
                lineas.add("Aciertos: " + r.respuestasCorrectas() + " / " + r.respuestas().size()
                        + " (" + porcentaje(estudiante.diagnostico()) + ")");
                lineas.add("Puntaje: " + r.puntajeJuego() + " / " + r.puntajeMaximo());
                lineas.add("");
                r.indicadores().forEach(i -> lineas.add(i.nombre() + ": "
                        + (i.porcentaje() == null ? i.nivel() : i.porcentaje() + " % · " + i.nivel())));
                lineas.add("");
                detalle.respuestas().forEach(respuesta -> lineas.add("Misión " + respuesta.orden()
                        + " · " + respuesta.titulo() + " | Alternativa " + respuesta.alternativa()
                        + (respuesta.correcta() ? " · Correcta" : " · Incorrecta")));
            }
            return new Informe("Informe individual de diagnóstico", lineas);
        }
        if (detalle.practicas().isEmpty()) lineas.add("Sin prácticas registradas.");
        detalle.practicas().forEach(p -> lineas.add(p.habilidad() + " · Ronda " + p.ronda() + " · "
                + p.respondidas() + "/" + p.total() + " actividades · " + puntaje(p)));
        return new Informe("Informe de fortalecimiento", lineas);
    }

    private static String porcentaje(Long valor) {
        return valor == null ? "Pendiente" : valor + " %";
    }

    private static String puntaje(ISeguimientoDocenteService.Practica practica) {
        return practica == null ? "Pendiente" : practica.puntaje() + "/" + practica.maximo()
                + (practica.completa() ? " · Completado" : " · En curso");
    }


    public record Informe(String titulo, List<String> lineas) {}
}