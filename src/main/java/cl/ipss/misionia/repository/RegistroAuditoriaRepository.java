package cl.ipss.misionia.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import cl.ipss.misionia.dto.EventoAuditoriaVista;
import cl.ipss.misionia.entity.RegistroAuditoria;
import cl.ipss.misionia.entity.RegistroAuditoria.Operacion;
import cl.ipss.misionia.entity.RegistroAuditoria.TipoObjeto;

public interface RegistroAuditoriaRepository extends Repository<RegistroAuditoria, Long> {
    RegistroAuditoria save(RegistroAuditoria registro);

    List<RegistroAuditoria> findByTipoObjetoAndObjetoIdOrderByFechaEventoDescIdDesc(TipoObjeto tipoObjeto,
            Long objetoId);

    @Query("""
            select new cl.ipss.misionia.dto.EventoAuditoriaVista(a.fechaEvento, actor.nombre,
                a.tipoObjeto, a.objetoId, a.operacion, a.camposModificados)
            from RegistroAuditoria a join a.actor actor
            where (:tipo is null or a.tipoObjeto = :tipo)
              and (:operacion is null or a.operacion = :operacion)
              and (:objetoId is null or a.objetoId = :objetoId)
              and (cast(:desde as Instant) is null or a.fechaEvento >= :desde)
              and (cast(:hasta as Instant) is null or a.fechaEvento < :hasta)
            order by a.fechaEvento desc, a.id desc
            """)
    Page<EventoAuditoriaVista> buscarHistorial(@Param("tipo") TipoObjeto tipo,
            @Param("operacion") Operacion operacion, @Param("objetoId") Long objetoId,
            @Param("desde") Instant desde, @Param("hasta") Instant hasta, Pageable pageable);
}
