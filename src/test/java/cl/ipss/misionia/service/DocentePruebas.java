package cl.ipss.misionia.service;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import cl.ipss.misionia.entity.Rol;
import cl.ipss.misionia.entity.Usuario;
import cl.ipss.misionia.repository.UsuarioRepository;

final class DocentePruebas {
    private DocentePruebas() {}

    static Usuario crearSiFalta(UsuarioRepository usuarios, String correo) {
        return usuarios.findByCorreo(correo).orElseGet(() ->
                usuarios.saveAndFlush(new Usuario("Docente de prueba", correo, "sin-login", Rol.DOCENTE)));
    }

    static Sesion activar(String correo) {
        var anterior = SecurityContextHolder.getContext();
        var contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                correo, null, AuthorityUtils.createAuthorityList("ROLE_DOCENTE")));
        SecurityContextHolder.setContext(contexto);
        return () -> SecurityContextHolder.setContext(anterior);
    }

    interface Sesion extends AutoCloseable {
        @Override void close();
    }
}
