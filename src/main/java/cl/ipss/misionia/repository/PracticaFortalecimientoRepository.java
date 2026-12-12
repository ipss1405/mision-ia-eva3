package cl.ipss.misionia.repository;

import java.util.List;
import java.util.Optional;
import cl.ipss.misionia.entity.Rol;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import cl.ipss.misionia.entity.PracticaFortalecimiento;

public interface PracticaFortalecimientoRepository extends JpaRepository<PracticaFortalecimiento, UUID> {
    long countByFechaFinIsNotNullAndPropietarioRol(Rol rol);
    List<PracticaFortalecimiento> findAllByPropietarioRolAndPropietarioIdInOrderByFechaInicioDescIdDesc(
            Rol rol, java.util.Collection<Long> propietarios);

    interface ConteoRonda {
        UUID getId();
        long getRespondidas();
    }

    @org.springframework.data.jpa.repository.Query("""
            select p.id as id, count(index(r)) as respondidas
            from PracticaFortalecimiento p join p.respuestas r
            where p.id in :ids group by p.id
            """)
    List<ConteoRonda> contarRespuestas(java.util.Collection<UUID> ids);
    List<PracticaFortalecimiento> findByPropietarioIdOrderByFechaInicioDesc(Long id);

    Optional<PracticaFortalecimiento> findByIdAndPropietarioCorreo(UUID id, String correo);

    Optional<PracticaFortalecimiento> findFirstByDiagnosticoIdAndPropietarioCorreoOrderByRondaDesc(
            UUID diagnosticoId, String correo);

    List<PracticaFortalecimiento> findAllByDiagnosticoIdAndPropietarioCorreoOrderByRondaAsc(UUID diagnosticoId, String correo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PracticaFortalecimiento> findOneByIdAndPropietarioCorreo(UUID id, String correo);

    boolean existsByDiagnosticoIdAndPropietarioCorreoAndRespuestasIsNotEmpty(UUID diagnosticoId, String correo);
}
