package cl.ipss.misionia.service;

import java.util.Optional;

public interface IUsuarioService {
    boolean registrarEstudiante(String nombre, String correo, String clave);

    void crearDocenteInicial(String correo, String clave);

    Optional<String> buscarNombrePorCorreo(String correo);
}
