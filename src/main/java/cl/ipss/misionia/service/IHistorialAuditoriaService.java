package cl.ipss.misionia.service;

import java.time.LocalDate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import cl.ipss.misionia.dto.EventoAuditoriaVista;
import cl.ipss.misionia.entity.RegistroAuditoria.Operacion;
import cl.ipss.misionia.entity.RegistroAuditoria.TipoObjeto;

public interface IHistorialAuditoriaService {
    Page<EventoAuditoriaVista> consultar(TipoObjeto tipo, Operacion operacion, LocalDate fecha,
            Long objetoId, Pageable pagina);
}
