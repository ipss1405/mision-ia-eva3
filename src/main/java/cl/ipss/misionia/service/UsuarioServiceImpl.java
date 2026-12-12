package cl.ipss.misionia.service;

import java.util.Locale;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import cl.ipss.misionia.entity.Rol;
import cl.ipss.misionia.entity.Usuario;
import cl.ipss.misionia.repository.UsuarioRepository;

@Service
public class UsuarioServiceImpl implements IUsuarioService, UserDetailsService {
    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;

    public UsuarioServiceImpl(UsuarioRepository usuarios, PasswordEncoder encoder) {
        this.usuarios = usuarios;
        this.encoder = encoder;
    }

    @Override
    public UserDetails loadUserByUsername(String correo) {
        return usuarios.findByCorreo(normalizarCorreo(correo))
                .map(usuario -> User.withUsername(usuario.getCorreo()).password(usuario.getClaveHash())
                        .roles(usuario.getRol().name()).build())
                .orElseThrow(() -> new UsernameNotFoundException("Credenciales inválidas"));
    }

    @Override
    public boolean registrarEstudiante(String nombre, String correo, String clave) {
        String normalizado = normalizarCorreo(correo);
        if (usuarios.findByCorreo(normalizado).isPresent()) {
            return false;
        }
        try {
            guardar(nombre.strip(), normalizado, clave, Rol.ESTUDIANTE);
            return true;
        } catch (DataIntegrityViolationException ex) {
            if (usuarios.findByCorreo(normalizado).isPresent()) {
                return false;
            }
            throw ex;
        }
    }

    @Override
    public void crearDocenteInicial(String correo, String clave) {
        String normalizado = normalizarCorreo(correo);
        var existente = usuarios.findByCorreo(normalizado);
        if (existente.isPresent()) {
            if (existente.get().getRol() != Rol.DOCENTE) {
                throw new IllegalStateException("El correo del docente inicial ya pertenece a un estudiante.");
            }
            return;
        }
        if (usuarios.existsByRol(Rol.DOCENTE)) {
            throw new IllegalStateException("Ya existe una cuenta docente inicial.");
        }
        guardar("Docente", normalizado, clave, Rol.DOCENTE);
    }

    @Override
    public Optional<String> buscarNombrePorCorreo(String correo) {
        return usuarios.buscarNombrePorCorreo(correo);
    }

    private static String normalizarCorreo(String correo) {
        return correo.strip().toLowerCase(Locale.ROOT);
    }

    private void guardar(String nombre, String correo, String clave, Rol rol) {
        if (!PoliticaClave.esValida(clave)) {
            throw new IllegalArgumentException("La contraseña debe tener al menos 8 caracteres y ocupar como máximo 72 bytes.");
        }
        usuarios.saveAndFlush(new Usuario(nombre, correo, encoder.encode(clave), rol));
    }
}
