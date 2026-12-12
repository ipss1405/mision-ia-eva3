package cl.ipss.misionia.controller;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import jakarta.validation.Valid;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import cl.ipss.misionia.entity.ActividadFortalecimiento.Tipo;
import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.PracticaFortalecimiento.Nivel;
import cl.ipss.misionia.service.IBancoFortalecimiento;
import cl.ipss.misionia.service.IBancoFortalecimiento.Formulario;
import cl.ipss.misionia.service.PublicacionInvalidaException;

@Controller
@RequestMapping("/admin/fortalecimiento")
public class ActividadFortalecimientoController {
    private static final String LISTA = "admin/fortalecimiento/lista";
    private static final String FORMULARIO = "admin/fortalecimiento/formulario";
    private static final String REDIRECCION = "redirect:/admin/fortalecimiento";
    private final IBancoFortalecimiento banco;

    public ActividadFortalecimientoController(IBancoFortalecimiento banco) {
        this.banco = banco;
    }

    @ModelAttribute("habilidades")
    public Habilidad[] habilidades() { return Habilidad.values(); }

    @ModelAttribute("niveles")
    public Nivel[] niveles() { return Nivel.values(); }

    @ModelAttribute("tipos")
    public Tipo[] tipos() { return Tipo.values(); }

    @GetMapping
    public String listar(@RequestParam(required = false) Habilidad habilidad,
            @RequestParam(required = false) Nivel nivel, @RequestParam(required = false) Tipo tipo,
            @RequestParam(defaultValue = "true") boolean activo, @RequestParam(defaultValue = "") String buscar,
            @RequestParam(defaultValue = "0") int page, Model modelo) {
        var pagina = banco.pagina(habilidad, nivel, tipo, activo, buscar,
                PageRequest.of(Math.max(0, page), 12, Sort.by(Sort.Direction.DESC, "id")));
        modelo.addAttribute("pagina", pagina);
        modelo.addAttribute("buscar", buscar);
        modelo.addAttribute("actividades", pagina.getContent());
        modelo.addAttribute("filtroHabilidad", habilidad);
        modelo.addAttribute("filtroNivel", nivel);
        modelo.addAttribute("filtroTipo", tipo);
        modelo.addAttribute("filtroActivo", activo);
        return LISTA;
    }

    @GetMapping("/nueva")
    public String nueva(Model modelo) {
        modelo.addAttribute("actividad", new Formulario(null, null, Tipo.ALTERNATIVA, "", "", "", "", "", "", "", ""));
        return FORMULARIO;
    }

    @GetMapping("/{id}/editar")
    public String editar(@PathVariable Long id, Model modelo) {
        modelo.addAttribute("idEdicion", id);
        modelo.addAttribute("actividad", banco.formulario(id));
        return FORMULARIO;
    }

    @GetMapping("/{id}")
    public String ver(@PathVariable Long id, Model modelo) {
        var actividad = banco.obtener(id);
        modelo.addAttribute("actividad", actividad);
        modelo.addAttribute("ejercicio", actividad.ejercicio());
        return "admin/fortalecimiento/detalle";
    }

    @PostMapping({"", "/{id}"})
    public String guardar(@PathVariable(required = false) Long id, @Valid @ModelAttribute("actividad") Formulario datos,
            BindingResult errores, @RequestParam(defaultValue = "guardar") String accion, Model modelo,
            RedirectAttributes redireccion) {
        modelo.addAttribute("idEdicion", id);
        if (errores.hasErrors()) {
            return FORMULARIO;
        }
        try {
            if ("vista".equals(accion)) {
                modelo.addAttribute("vistaPrevia", banco.validar(datos));
                return FORMULARIO;
            }
            banco.guardar(id, datos);
        } catch (PublicacionInvalidaException ex) {
            errores.rejectValue(ex.getCampo(), "actividad.invalida", ex.getMessage());
            return FORMULARIO;
        }
        redireccion.addFlashAttribute("mensaje", id == null ? "Actividad creada en Archivadas. Puedes activarla cuando haya cupo." : "Cambios guardados.");
        redireccion.addAttribute("activo", id != null && banco.obtener(id).activo());
        return REDIRECCION;
    }

    @PostMapping("/{id}/estado")
    public String cambiarEstado(@PathVariable Long id, @RequestParam boolean activo, RedirectAttributes redireccion) {
        try {
            banco.cambiarEstado(id, activo);
        } catch (IllegalStateException ex) {
            redireccion.addFlashAttribute("error", ex.getMessage());
            redireccion.addAttribute("activo", !activo);
            return REDIRECCION;
        }
        redireccion.addFlashAttribute("mensaje", activo ? "Actividad activada." : "Actividad archivada.");
        redireccion.addAttribute("activo", activo);
        return REDIRECCION;
    }

}
