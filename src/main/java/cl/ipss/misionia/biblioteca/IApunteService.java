package cl.ipss.misionia.biblioteca;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import cl.ipss.misionia.biblioteca.ApunteDtos.Formulario;
import cl.ipss.misionia.biblioteca.ApunteDtos.Vista;
import cl.ipss.misionia.entity.Habilidad;

interface IApunteService {
    Page<Vista> listar(String correo, String texto, Habilidad categoria, boolean archivado, Pageable pagina);
    Vista consultar(String correo, String id);
    Vista crear(String correo, Formulario formulario);
    void editar(String correo, String id, Formulario formulario);
    void cambiarArchivo(String correo, String id, boolean archivar);
}
