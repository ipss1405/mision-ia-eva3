package cl.ipss.misionia.controller;

import java.security.Principal;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import cl.ipss.misionia.service.ICampusService;

@Controller
public class CampusController {
    private final ICampusService campusService;

    public CampusController(ICampusService campusService) {
        this.campusService = campusService;
    }

    // Comparte la ruta que Spring Security ya reserva al rol ESTUDIANTE.
    @GetMapping(value = "/ruta", params = "vista=campus")
    public String campus(Principal estudiante, Model model) {
        var resumen = campusService.consultar(estudiante.getName());
        model.addAttribute("estudiante", resumen.estudiante());
        model.addAttribute("diagnosticoId", resumen.diagnosticoId());
        model.addAttribute("diagnosticoPendienteId", resumen.diagnosticoPendienteId());
        model.addAttribute("practicaRealizada", resumen.practicaRealizada());
        model.addAttribute("practicaCompletada", resumen.practicaCompletada());
        return "campus";
    }
}
