package cl.ipss.misionia.repository;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import cl.ipss.misionia.entity.Rol;
import cl.ipss.misionia.entity.Usuario;

public interface UsuarioRepository extends JpaRepository<Usuario, Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<Usuario> {
    interface OpcionEstudiante {
        Long getId();
        String getNombre();
        String getCorreo();
    }

    List<OpcionEstudiante> findByRolOrderByNombreAscIdAsc(Rol rol);

    Optional<Usuario> findByCorreo(String correo);
    boolean existsByRol(Rol rol);
    long countByRol(Rol rol);
    List<Usuario> findByRolOrderByNombreAsc(Rol rol);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Usuario> findOneByCorreo(String correo);

    @Query("select u.nombre from Usuario u where u.correo = :correo")
    Optional<String> buscarNombrePorCorreo(@Param("correo") String correo);
}
