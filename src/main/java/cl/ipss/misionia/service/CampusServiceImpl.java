package cl.ipss.misionia.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CampusServiceImpl implements ICampusService {
    private final IUsuarioService usuarios;
    private final IIntentoDiagnosticoService diagnosticos;
    private final IFortalecimientoService fortalecimiento;

    public CampusServiceImpl(IUsuarioService usuarios, IIntentoDiagnosticoService diagnosticos,
            IFortalecimientoService fortalecimiento) {
        this.usuarios = usuarios;
        this.diagnosticos = diagnosticos;
        this.fortalecimiento = fortalecimiento;
    }

    @Override
    @Transactional(readOnly = true)
    public ResumenCampus consultar(String correo) {
        var diagnostico = diagnosticos.buscarUltimoCompletadoId(correo);
        var pendiente = diagnosticos.buscarPendienteId(correo);
        var nombre = usuarios.buscarNombrePorCorreo(correo).orElse("Explorador");
        var progreso = diagnostico.map(id -> fortalecimiento.consultarProgreso(id, correo))
                .orElse(new IFortalecimientoService.Progreso(false, false));
        return new ResumenCampus(nombre, diagnostico.orElse(null), pendiente.orElse(null),
                progreso.realizada(), progreso.completada());
    }
}
