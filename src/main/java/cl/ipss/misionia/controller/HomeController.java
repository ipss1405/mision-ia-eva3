package cl.ipss.misionia.controller;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    @GetMapping("/")
    public String inicio(HttpServletRequest request, Model model) {
        model.addAttribute("autenticado", request.getUserPrincipal() != null);
        model.addAttribute("docente", request.isUserInRole("DOCENTE"));
        return "index";
    }

    @GetMapping("/diagnostico")
    public String diagnostico() {
        return "diagnostico";
    }

    @GetMapping("/perfil")
    public String perfil() {
        return "perfil";
    }

    @GetMapping("/ruta")
    public String ruta() {
        return "fortalecimiento";
    }
}
