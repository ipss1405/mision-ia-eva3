package cl.ipss.misionia.controller;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import java.util.NoSuchElementException;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import cl.ipss.misionia.dto.DesafioFormulario;
import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.service.IDesafioService;
import cl.ipss.misionia.service.PublicacionInvalidaException;

@Controller
@RequestMapping("/admin/desafios")
public class DesafioController {

    private static final String LISTA = "admin/desafios/lista";
    private static final String FORMULARIO = "admin/desafios/formulario";
    private static final String VOLVER_A_LISTA = "redirect:/admin/desafios";
    private final IDesafioService service;

    public DesafioController(IDesafioService service) {
        this.service = service;
    }

    @InitBinder("desafio")
    public void limitarCamposEditables(WebDataBinder binder) {
        binder.setAllowedFields("titulo", "enunciado", "opcionA", "opcionB", "opcionC", "opcionD",
                "respuestaCorrecta", "habilidadPrincipal", "habilidadSecundaria", "puntajeJuego",
                "feedbackCorrecto", "feedbackIncorrecto", "publicadoDiagnostico", "ordenDiagnostico", "mensajeNia");
    }

    @ModelAttribute("habilidades")
    public Habilidad[] habilidades() {
        return Habilidad.values();
    }

    @GetMapping
    public String listar(@RequestParam(defaultValue = "") String buscar,
            @RequestParam(required = false) Habilidad habilidad, @RequestParam(required = false) Boolean activo,
            @RequestParam(defaultValue = "0") int page, Model model) {
        var pagina = service.pagina(buscar, habilidad, activo, PageRequest.of(Math.max(0, page), 12, Sort.by("id")));
        model.addAttribute("pagina", pagina);
        model.addAttribute("desafios", pagina.getContent());
        model.addAttribute("buscar", buscar);
        model.addAttribute("filtroHabilidad", habilidad);
        model.addAttribute("filtroActivo", activo);
        return LISTA;
    }

    @GetMapping("/nuevo")
    public String nuevo(Model model) {
        model.addAttribute("desafio", new DesafioFormulario());
        return FORMULARIO;
    }

    @GetMapping("/{id}")
    public String detalle(@PathVariable Long id, Model model) {
        model.addAttribute("desafio", service.obtener(id));
        return "admin/desafios/detalle";
    }

    @PostMapping
    public String crear(@Valid @ModelAttribute("desafio") DesafioFormulario desafio,
            BindingResult errores, RedirectAttributes redirect) {
        if (errores.hasErrors()) {
            return FORMULARIO;
        }
        try {
            service.crear(desafio);
        } catch (PublicacionInvalidaException ex) {
            errores.rejectValue(ex.getCampo(), "publicacion.invalida", ex.getMessage());
            return FORMULARIO;
        }
        redirect.addFlashAttribute("mensaje", "Desafío creado correctamente.");
        return VOLVER_A_LISTA;
    }

    @GetMapping("/{id}/editar")
    public String editar(@PathVariable Long id, Model model) {
        model.addAttribute("desafio", service.formulario(id));
        model.addAttribute("idEdicion", id);
        return FORMULARIO;
    }

    @PostMapping("/{id}")
    public String actualizar(@PathVariable Long id, @Valid @ModelAttribute("desafio") DesafioFormulario desafio,
            BindingResult errores, Model model, RedirectAttributes redirect) {
        if (errores.hasErrors()) {
            service.obtener(id);
            model.addAttribute("idEdicion", id);
            return FORMULARIO;
        }
        try {
            service.actualizar(id, desafio);
        } catch (PublicacionInvalidaException ex) {
            errores.rejectValue(ex.getCampo(), "publicacion.invalida", ex.getMessage());
            model.addAttribute("idEdicion", id);
            return FORMULARIO;
        }
        redirect.addFlashAttribute("mensaje", "Cambios guardados correctamente.");
        return VOLVER_A_LISTA;
    }

    @PostMapping("/{id}/estado")
    public String cambiarEstado(@PathVariable Long id, @RequestParam boolean activo, RedirectAttributes redirect) {
        service.cambiarEstado(id, activo);
        redirect.addFlashAttribute("mensaje", activo ? "Desafío reactivado." : "Desafío desactivado.");
        return VOLVER_A_LISTA;
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ModelAndView desafioNoEncontrado(NoSuchElementException excepcion) {
        var modelo = new org.springframework.ui.ExtendedModelMap();
        listar("", null, null, 0, modelo);
        modelo.addAttribute("habilidades", habilidades());
        modelo.addAttribute("error", excepcion.getMessage());
        return new ModelAndView(LISTA, modelo, HttpStatus.NOT_FOUND);
    }
}
