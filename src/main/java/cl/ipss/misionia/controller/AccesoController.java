package cl.ipss.misionia.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

import cl.ipss.misionia.service.IUsuarioService;
import cl.ipss.misionia.service.PoliticaClave;
import cl.ipss.misionia.validation.ClavesCoincidentes;

@Controller
public class AccesoController {
    private final IUsuarioService usuarios;

    public AccesoController(IUsuarioService usuarios) {
        this.usuarios = usuarios;
    }

    @GetMapping("/login")
    public String login() {
        return "acceso";
    }

    @GetMapping("/registro")
    public String registro(Model model) {
        model.addAttribute("registro", new Registro("", "", "", ""));
        return "acceso";
    }

    @PostMapping("/registro")
    public String registrar(@Valid @ModelAttribute("registro") Registro datos, BindingResult errores) {
        if (!errores.hasFieldErrors("clave") && !PoliticaClave.esValida(datos.clave())) {
            errores.rejectValue("clave", "registro.clave", "Usa al menos 8 caracteres y un máximo de 72 bytes.");
        }
        if (errores.hasErrors()) {
            return "acceso";
        }
        if (!usuarios.registrarEstudiante(datos.nombre(), datos.correo(), datos.clave())) {
            errores.rejectValue("correo", "registro.correo", "El correo ya está registrado.");
            return "acceso";
        }
        return "redirect:/login?registrado";
    }

    @GetMapping("/sesion")
    public String sesion(HttpServletRequest request) {
        return request.isUserInRole("DOCENTE") ? "redirect:/admin/resumen" : "redirect:/ruta?vista=campus";
    }

    @PostMapping("/sesion/vigente")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void sesionVigente() {}

    @ClavesCoincidentes
    public record Registro(
            @NotBlank(message = "Ingresa tu nombre.") @Size(max = 120) String nombre,
            @NotBlank(message = "Ingresa tu correo.") @Email(message = "Ingresa un correo válido.") @Size(max = 254) String correo,
            @NotBlank(message = "Ingresa una contraseña.") @Size(max = 72) String clave,
            @NotBlank(message = "Confirma la contraseña.") @Size(max = MAX_LONGITUD_CONFIRMACION) String confirmacion) {
        public static final int MAX_LONGITUD_CONFIRMACION = 72;
    }
}
