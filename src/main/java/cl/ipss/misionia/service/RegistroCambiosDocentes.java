package cl.ipss.misionia.service;

import java.util.Set;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import cl.ipss.misionia.entity.RegistroAuditoria;
import cl.ipss.misionia.entity.RegistroAuditoria.Campo;
import cl.ipss.misionia.entity.RegistroAuditoria.Operacion;
import cl.ipss.misionia.entity.RegistroAuditoria.TipoObjeto;
import cl.ipss.misionia.entity.Usuario;
import cl.ipss.misionia.repository.RegistroAuditoriaRepository;

@Service
public class RegistroCambiosDocentes {
    private final AuditorDocente auditor;
    private final RegistroAuditoriaRepository registros;
    private final EntityManager entidades;

    public RegistroCambiosDocentes(AuditorDocente auditor, RegistroAuditoriaRepository registros,
            EntityManager entidades) {
        this.auditor = auditor;
        this.registros = registros;
        this.entidades = entidades;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(Usuario actor, TipoObjeto tipo, long id, Operacion operacion, Set<Campo> campos) {
        auditor.durantePersistencia(actor, () -> {
            registros.save(new RegistroAuditoria(tipo, id, operacion, campos));
            entidades.flush();
        });
    }
}
