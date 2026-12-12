package cl.ipss.misionia.dto;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import cl.ipss.misionia.entity.RegistroAuditoria.Operacion;
import cl.ipss.misionia.entity.RegistroAuditoria.TipoObjeto;

public record EventoAuditoriaVista(Instant fechaEvento, String responsable, TipoObjeto tipoObjeto,
        Long objetoId, Operacion operacion, String camposModificados) {
    public static final ZoneId ZONA = ZoneId.of("America/Santiago");
    private static final DateTimeFormatter FORMATO = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss").withZone(ZONA);

    public String fechaLocal() { return FORMATO.format(fechaEvento); }

    public String banco() {
        return switch (tipoObjeto) {
            case DESAFIO -> "Diagnóstico";
            case ACTIVIDAD_FORTALECIMIENTO -> "Fortalecimiento";
        };
    }

    public String accion() {
        return switch (operacion) {
            case ALTA -> "Alta";
            case EDICION -> "Edición";
            case ACTIVACION -> "Reactivación";
            case DESACTIVACION -> "Desactivación";
        };
    }
}
