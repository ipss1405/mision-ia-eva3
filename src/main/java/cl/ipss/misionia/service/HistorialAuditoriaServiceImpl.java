package cl.ipss.misionia.service;

import java.time.LocalDate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cl.ipss.misionia.dto.EventoAuditoriaVista;
import cl.ipss.misionia.entity.RegistroAuditoria.Operacion;
import cl.ipss.misionia.entity.RegistroAuditoria.TipoObjeto;
import cl.ipss.misionia.repository.RegistroAuditoriaRepository;

@Service
public class HistorialAuditoriaServiceImpl implements IHistorialAuditoriaService {
    private final RegistroAuditoriaRepository registros;
    private final AuditorDocente auditor;

    public HistorialAuditoriaServiceImpl(RegistroAuditoriaRepository registros, AuditorDocente auditor) {
        this.registros = registros;
        this.auditor = auditor;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<EventoAuditoriaVista> consultar(TipoObjeto tipo, Operacion operacion, LocalDate fecha,
            Long objetoId, Pageable pagina) {
        auditor.exigirDocente();
        var desde = fecha == null ? null : fecha.atStartOfDay(EventoAuditoriaVista.ZONA).toInstant();
        var hasta = fecha == null ? null : fecha.plusDays(1).atStartOfDay(EventoAuditoriaVista.ZONA).toInstant();
        var paginacion = pagina.isUnpaged() ? PageRequest.of(0, 20)
                : PageRequest.of(pagina.getPageNumber(), Math.min(pagina.getPageSize(), 100));
        return registros.buscarHistorial(tipo, operacion, objetoId, desde, hasta, paginacion);
    }
}
