package cl.ipss.misionia.biblioteca;

import java.security.Principal;
import java.util.NoSuchElementException;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import cl.ipss.misionia.biblioteca.ApunteDtos.Formulario;
import cl.ipss.misionia.entity.Habilidad;

@Controller
@Profile("biblioteca")
@RequestMapping("/biblioteca")
class BibliotecaController {

    private static final String FORMULARIO = "biblioteca/formulario";
    private static final String LISTA = "redirect:/biblioteca";
    private final IApunteService apuntes;

    BibliotecaController(IApunteService apuntes) {
        this.apuntes = apuntes;
    }

    @ModelAttribute
    void protegerDatos(HttpServletResponse respuesta, Model modelo) {
        respuesta.setHeader("Cache-Control", "no-store");
        modelo.addAttribute("habilidades", Habilidad.values());
    }

    @GetMapping
    String listar(Principal usuario, @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) Habilidad categoria, @RequestParam(defaultValue = "false") boolean archivado,
            @RequestParam(defaultValue = "0") int pagina, Model modelo) {
        if (q.length() > 120 || pagina < 0 || pagina > 10000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        var orden = Sort.by(Sort.Direction.DESC, "actualizadoEn", "id");
        modelo.addAttribute("apuntes", apuntes.listar(usuario.getName(), q, categoria, archivado,
                PageRequest.of(pagina, 12, orden)));
        modelo.addAttribute("q", q);
        modelo.addAttribute("categoria", categoria);
        modelo.addAttribute("archivado", archivado);
        return "biblioteca/lista";
    }

    @GetMapping("/nuevo")
    String nuevo(Model modelo) {
        modelo.addAttribute("formulario", new Formulario("", "", null));
        return FORMULARIO;
    }

    @PostMapping
    String crear(Principal usuario, @Valid @ModelAttribute("formulario") Formulario formulario, BindingResult errores,
            RedirectAttributes mensaje) {
        if (errores.hasErrors()) {
            return FORMULARIO;
        }
        var creado = apuntes.crear(usuario.getName(), formulario);
        mensaje.addFlashAttribute("mensaje", "Apunte creado.");
        return "redirect:/biblioteca/" + creado.id();
    }

    @GetMapping("/{id}")
    String consultar(Principal usuario, @PathVariable String id, Model modelo) {
        modelo.addAttribute("apunte", apuntes.consultar(usuario.getName(), id));
        return "biblioteca/detalle";
    }

    @GetMapping("/{id}/editar")
    String editar(Principal usuario, @PathVariable String id, Model modelo) {
        var apunte = apuntes.consultar(usuario.getName(), id);
        if (apunte.archivado()) {
            throw new NoSuchElementException();
        }
        modelo.addAttribute("idApunte", id);
        modelo.addAttribute("formulario", new Formulario(apunte.titulo(), apunte.contenido(), apunte.categoria()));
        return FORMULARIO;
    }

    @PostMapping("/{id}/editar")
    String guardar(Principal usuario, @PathVariable String id, @Valid @ModelAttribute("formulario") Formulario formulario,
            BindingResult errores, Model modelo, RedirectAttributes mensaje) {
        if (errores.hasErrors()) {
            if (apuntes.consultar(usuario.getName(), id).archivado()) {
                throw new NoSuchElementException();
            }
            modelo.addAttribute("idApunte", id);
            return FORMULARIO;
        }
        apuntes.editar(usuario.getName(), id, formulario);
        mensaje.addFlashAttribute("mensaje", "Cambios guardados.");
        return "redirect:/biblioteca/" + id;
    }

    @PostMapping("/{id}/archivar")
    String archivar(Principal usuario, @PathVariable String id, RedirectAttributes mensaje) {
        apuntes.cambiarArchivo(usuario.getName(), id, true);
        mensaje.addFlashAttribute("mensaje", "Apunte archivado.");
        return LISTA;
    }

    @PostMapping("/{id}/recuperar")
    String recuperar(Principal usuario, @PathVariable String id, RedirectAttributes mensaje) {
        apuntes.cambiarArchivo(usuario.getName(), id, false);
        mensaje.addFlashAttribute("mensaje", "Apunte recuperado.");
        return "redirect:/biblioteca/" + id;
    }

    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    String noDisponible() {
        return "biblioteca/no-disponible";
    }
}
