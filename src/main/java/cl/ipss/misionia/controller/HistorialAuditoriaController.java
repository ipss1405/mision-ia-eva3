package cl.ipss.misionia.controller;

import java.time.LocalDate;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import cl.ipss.misionia.entity.RegistroAuditoria.Operacion;
import cl.ipss.misionia.entity.RegistroAuditoria.TipoObjeto;
import cl.ipss.misionia.service.IHistorialAuditoriaService;

@Controller
public class HistorialAuditoriaController {
    private final IHistorialAuditoriaService historial;

    public HistorialAuditoriaController(IHistorialAuditoriaService historial) {
        this.historial = historial;
    }

    @GetMapping("/admin/auditoria")
    public String consultar(@RequestParam(required = false) TipoObjeto tipo,
            @RequestParam(required = false) Operacion operacion,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam(required = false) Long objetoId, @PageableDefault(size = 20) Pageable pagina,
            HttpServletResponse respuesta, Model modelo) {
        respuesta.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        modelo.addAttribute("eventos", historial.consultar(tipo, operacion, fecha, objetoId, pagina));
        modelo.addAttribute("tipo", tipo);
        modelo.addAttribute("operacion", operacion);
        modelo.addAttribute("fecha", fecha);
        modelo.addAttribute("objetoId", objetoId);
        return "admin/auditoria";
    }
}
