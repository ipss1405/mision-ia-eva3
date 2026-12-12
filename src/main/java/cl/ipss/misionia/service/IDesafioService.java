package cl.ipss.misionia.service;

import java.util.List;

import cl.ipss.misionia.dto.DesafioDocenteVista;
import cl.ipss.misionia.dto.DesafioFormulario;

public interface IDesafioService {
    List<DesafioDocenteVista> listarTodos();

    org.springframework.data.domain.Page<DesafioDocenteVista> pagina(String buscar, cl.ipss.misionia.entity.Habilidad habilidad,
            Boolean activo, org.springframework.data.domain.Pageable pagina);

    List<DesafioPublicado> listarDiagnostico();

    DesafioDocenteVista obtener(Long id);

    DesafioFormulario formulario(Long id);

    void crear(DesafioFormulario datos);

    void importarBancoInicial(List<DesafioFormulario> datos);

    void actualizar(Long id, DesafioFormulario datos);

    void cambiarEstado(Long id, boolean activo);
}
