package cl.ipss.misionia.repository;

import java.util.List;
import java.util.Optional;
import cl.ipss.misionia.entity.Rol;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import cl.ipss.misionia.entity.IntentoDiagnostico;

public interface IntentoDiagnosticoRepository extends JpaRepository<IntentoDiagnostico, UUID> {
    Optional<IntentoDiagnostico> findByIdAndPropietarioCorreo(UUID id, String correo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<IntentoDiagnostico> findOneByIdAndPropietarioCorreo(UUID id, String correo);

    List<IntentoDiagnostico> findAllByIdInAndCompletadoTrueAndPropietarioRol(java.util.Collection<UUID> ids, Rol rol);

    List<IntentoDiagnostico> findAllByCompletadoTrueAndPropietarioRolOrderByFechaFinDescIdDesc(Rol rol);

    List<IntentoDiagnostico> findAllByCompletadoTrueAndPropietarioRolAndPropietarioIdInOrderByFechaFinDescIdDesc(
            Rol rol, java.util.Collection<Long> propietarios);

    Optional<IntentoDiagnostico> findFirstByPropietarioCorreoAndCompletadoFalseAndDesafiosJsonIsNotNullOrderByFechaInicioDesc(String correo);

    Optional<IntentoDiagnostico> findFirstByPropietarioCorreoAndCompletadoTrueOrderByFechaFinDesc(String correo);
}
