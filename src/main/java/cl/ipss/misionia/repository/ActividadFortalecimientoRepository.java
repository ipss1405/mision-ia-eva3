package cl.ipss.misionia.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import cl.ipss.misionia.entity.ActividadFortalecimiento;
import cl.ipss.misionia.entity.ActividadFortalecimiento.Tipo;
import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.PracticaFortalecimiento.Nivel;

public interface ActividadFortalecimientoRepository extends JpaRepository<ActividadFortalecimiento, Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<ActividadFortalecimiento> {
    interface ConsignaCandidata {
        Long getId();
        String getEjercicioJson();
    }

    @Query("""
            select a.id as id, a.ejercicioJson as ejercicioJson from ActividadFortalecimiento a
            where (:habilidad is null or a.habilidad = :habilidad)
              and (:nivel is null or a.nivel = :nivel)
              and (:tipo is null or a.tipo = :tipo)
              and (:activo is null or a.activo = :activo)
            """)
    List<ConsignaCandidata> candidatas(Habilidad habilidad, Nivel nivel, Tipo tipo, Boolean activo);

    List<ActividadFortalecimiento> findByClaveSemillaIsNotNull();

    List<ActividadFortalecimiento> findByActivoTrueOrderById();

    long countByTipoAndActivoTrue(Tipo tipo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from ActividadFortalecimiento a where a.claveSemilla = :clave")
    Optional<ActividadFortalecimiento> bloquearPorClaveSemilla(@Param("clave") String clave);

    @Query("""
            select a from ActividadFortalecimiento a
            where (:habilidad is null or a.habilidad = :habilidad)
              and (:nivel is null or a.nivel = :nivel)
              and (:tipo is null or a.tipo = :tipo)
              and (:activo is null or a.activo = :activo)
            order by a.id desc
            """)
    List<ActividadFortalecimiento> filtrar(@Param("habilidad") Habilidad habilidad, @Param("nivel") Nivel nivel,
            @Param("tipo") Tipo tipo, @Param("activo") Boolean activo);
}
