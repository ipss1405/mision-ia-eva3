package cl.ipss.misionia.biblioteca;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;

import cl.ipss.misionia.biblioteca.ApunteDtos.Formulario;
import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.Rol;
import cl.ipss.misionia.entity.Usuario;
import cl.ipss.misionia.repository.UsuarioRepository;

class ApunteServiceTest {

    private static final String ESTUDIANTE = "biblioteca-servicio@example.test";
    private static final Long PROPIETARIO = 42L;
    private static final Habilidad HABILIDAD = Habilidad.VERIFICACION_INFORMACION;

    private final ApunteRepository apuntes = mock(ApunteRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final ApunteService servicio = new ApunteService(apuntes, usuarios, new StaticListableBeanFactory().getBeanProvider(IdentidadBibliotecaLocal.class));

    @BeforeEach
    void autenticarEstudiante() {
        var usuario = mock(Usuario.class);
        when(usuario.getRol()).thenReturn(Rol.ESTUDIANTE);
        when(usuario.getId()).thenReturn(PROPIETARIO);
        when(usuarios.findByCorreo(ESTUDIANTE)).thenReturn(Optional.of(usuario));
    }

    @Test
    void normalizaYAsignaLaPropiedadAlCrearYEditar() {
        when(apuntes.insertar(any(Apunte.class))).thenAnswer(llamada -> {
            Apunte guardado = llamada.getArgument(0);
            assertEquals(PROPIETARIO, guardado.propietarioId());
            assertEquals(guardado.creadoEn(), guardado.actualizadoEn());
            assertNull(guardado.archivadoEn());
            return guardado;
        });
        var formulario = new Formulario("  Verificar fuentes  ", "  Revisar el origen.  ", HABILIDAD);
        var vista = servicio.crear(ESTUDIANTE, formulario);
        assertEquals("Verificar fuentes", vista.titulo());
        assertEquals("Revisar el origen.", vista.contenido());

        var id = new ObjectId(vista.id());
        var normalizado = new Formulario(vista.titulo(), vista.contenido(), HABILIDAD);
        when(apuntes.editar(eq(PROPIETARIO), eq(id), eq(normalizado), any(Instant.class))).thenReturn(true);
        servicio.editar(ESTUDIANTE, vista.id(), formulario);
        verify(apuntes).editar(eq(PROPIETARIO), eq(id), eq(normalizado), any(Instant.class));
    }

    @Test
    void aplicaPropiedadFiltrosYPaginacionEnLecturaYArchivo() {
        var id = new ObjectId();
        var ahora = Instant.now();
        var apunte = new Apunte(id, PROPIETARIO, "Fuente", "Contenido", HABILIDAD, ahora, ahora, ahora);
        var pagina = PageRequest.of(1, 2);
        when(apuntes.listar(PROPIETARIO, "Fuente", HABILIDAD, true, pagina))
                .thenReturn(new PageImpl<>(List.of(apunte), pagina, 3));
        when(apuntes.consultar(PROPIETARIO, id)).thenReturn(Optional.of(apunte));
        when(apuntes.cambiarArchivo(eq(PROPIETARIO), eq(id), anyBoolean(), any(Instant.class))).thenReturn(true);

        var resultado = servicio.listar(ESTUDIANTE, " Fuente ", HABILIDAD, true, pagina);
        assertEquals(3, resultado.getTotalElements());
        assertTrue(resultado.getContent().getFirst().archivado());
        assertEquals("Contenido", servicio.consultar(ESTUDIANTE, id.toHexString()).contenido());
        servicio.cambiarArchivo(ESTUDIANTE, id.toHexString(), true);
        servicio.cambiarArchivo(ESTUDIANTE, id.toHexString(), false);
        verify(apuntes).cambiarArchivo(eq(PROPIETARIO), eq(id), eq(true), any(Instant.class));
        verify(apuntes).cambiarArchivo(eq(PROPIETARIO), eq(id), eq(false), any(Instant.class));
    }

    @Test
    void rechazaRolIncorrectoEIdentificadorInvalidoAntesDeConsultarMongo() {
        var docente = mock(Usuario.class);
        when(docente.getRol()).thenReturn(Rol.DOCENTE);
        when(usuarios.findByCorreo("docente@example.test")).thenReturn(Optional.of(docente));
        assertThrows(AccessDeniedException.class, () -> servicio.consultar("docente@example.test", "invalido"));
        assertThrows(NoSuchElementException.class, () -> servicio.consultar(ESTUDIANTE, "invalido"));
        verifyNoInteractions(apuntes);
    }

    @Test
    void trataDocumentoAjenoONoDisponibleComoNoEncontrado() {
        var id = new ObjectId().toHexString();
        var formulario = new Formulario("Fuente", "Contenido", HABILIDAD);
        assertThrows(NoSuchElementException.class, () -> servicio.consultar(ESTUDIANTE, id));
        assertThrows(NoSuchElementException.class, () -> servicio.editar(ESTUDIANTE, id, formulario));
        assertThrows(NoSuchElementException.class, () -> servicio.cambiarArchivo(ESTUDIANTE, id, true));
    }
}
