package cl.ipss.misionia.service;

import java.util.Optional;

import org.springframework.data.domain.AuditorAware;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import cl.ipss.misionia.entity.Rol;
import cl.ipss.misionia.entity.Usuario;
import cl.ipss.misionia.repository.UsuarioRepository;

@Component
public class AuditorDocente implements AuditorAware<Usuario> {
    private final UsuarioRepository usuarios;
    private final ThreadLocal<Usuario> actorEnPersistencia = new ThreadLocal<>();

    public AuditorDocente(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    Usuario exigirDocente() {
        var autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion == null || !autenticacion.isAuthenticated()
                || autenticacion instanceof AnonymousAuthenticationToken
                || autenticacion.getAuthorities().stream().noneMatch(a -> "ROLE_DOCENTE".equals(a.getAuthority()))) {
            throw new AccessDeniedException("Se requiere una cuenta docente autenticada.");
        }
        return usuarios.findByCorreo(autenticacion.getName()).filter(u -> u.getRol() == Rol.DOCENTE)
                .orElseThrow(() -> new AccessDeniedException("Se requiere una cuenta docente vigente."));
    }

    void durantePersistencia(Usuario actor, Runnable escritura) {
        var anterior = actorEnPersistencia.get();
        actorEnPersistencia.set(actor);
        try {
            escritura.run();
        } finally {
            if (anterior == null) {
                actorEnPersistencia.remove();
            } else {
                actorEnPersistencia.set(anterior);
            }
        }
    }

    @Override
    public Optional<Usuario> getCurrentAuditor() {
        return Optional.ofNullable(actorEnPersistencia.get());
    }
}
