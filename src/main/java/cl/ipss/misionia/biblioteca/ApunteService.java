package cl.ipss.misionia.biblioteca;

import java.time.Instant;
import java.util.NoSuchElementException;

import org.bson.types.ObjectId;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import cl.ipss.misionia.biblioteca.ApunteDtos.Formulario;
import cl.ipss.misionia.biblioteca.ApunteDtos.Vista;
import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.Rol;
import cl.ipss.misionia.entity.Usuario;
import cl.ipss.misionia.repository.UsuarioRepository;

@Service
@Profile("biblioteca")
class ApunteService implements IApunteService {

    private final ApunteRepository apuntes;
    private final UsuarioRepository usuarios;

    private final ObjectProvider<IdentidadBibliotecaLocal> identidadLocal;

    ApunteService(ApunteRepository apuntes, UsuarioRepository usuarios,
            ObjectProvider<IdentidadBibliotecaLocal> identidadLocal) {
        this.apuntes = apuntes;
        this.usuarios = usuarios;
        this.identidadLocal = identidadLocal;
    }

    @Override
    public Page<Vista> listar(String correo, String texto, Habilidad categoria, boolean archivado, Pageable pagina) {
        return apuntes.listar(propietario(correo), texto.strip(), categoria, archivado, pagina).map(Vista::desde);
    }

    @Override
    public Vista consultar(String correo, String id) {
        return apuntes.consultar(propietario(correo), identificador(id)).map(Vista::desde)
                .orElseThrow(NoSuchElementException::new);
    }

    @Override
    public Vista crear(String correo, Formulario formulario) {
        var datos = normalizar(formulario);
        var ahora = Instant.now();
        return Vista.desde(apuntes.insertar(new Apunte(new ObjectId(), propietario(correo), datos.titulo(),
                datos.contenido(), datos.categoria(), ahora, ahora, null)));
    }

    @Override
    public void editar(String correo, String id, Formulario formulario) {
        if (!apuntes.editar(propietario(correo), identificador(id), normalizar(formulario), Instant.now())) {
            throw new NoSuchElementException();
        }
    }

    @Override
    public void cambiarArchivo(String correo, String id, boolean archivar) {
        if (!apuntes.cambiarArchivo(propietario(correo), identificador(id), archivar, Instant.now())) {
            throw new NoSuchElementException();
        }
    }

    private Long propietario(String correo) {
        Usuario usuario = usuarios.findByCorreo(correo).filter(cuenta -> cuenta.getRol() == Rol.ESTUDIANTE)
                .orElseThrow(() -> new AccessDeniedException("Estudiante no disponible."));
        identidadLocal.ifAvailable(identidad -> identidad.comprobar(usuario));
        return usuario.getId();
    }

    private ObjectId identificador(String id) {
        if (!ObjectId.isValid(id)) {
            throw new NoSuchElementException();
        }
        return new ObjectId(id);
    }

    private Formulario normalizar(Formulario formulario) {
        return new Formulario(formulario.titulo().strip(), formulario.contenido().strip(), formulario.categoria());
    }
}
