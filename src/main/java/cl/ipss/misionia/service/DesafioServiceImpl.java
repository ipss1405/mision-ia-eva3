package cl.ipss.misionia.service;

import java.sql.SQLException;
import java.util.EnumSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cl.ipss.misionia.dto.DesafioDocenteVista;
import cl.ipss.misionia.dto.DesafioFormulario;
import cl.ipss.misionia.entity.Desafio;
import cl.ipss.misionia.entity.RegistroAuditoria.Campo;
import cl.ipss.misionia.entity.RegistroAuditoria.Operacion;
import cl.ipss.misionia.entity.RegistroAuditoria.TipoObjeto;
import cl.ipss.misionia.repository.DesafioRepository;

@Service
@Transactional(readOnly = true)
public class DesafioServiceImpl implements IDesafioService {

    private final DesafioRepository repository;
    private final AuditorDocente auditor;
    private final RegistroCambiosDocentes cambios;

    public DesafioServiceImpl(DesafioRepository repository, AuditorDocente auditor, RegistroCambiosDocentes cambios) {
        this.repository = repository;
        this.auditor = auditor;
        this.cambios = cambios;
    }

    @Override
    public List<DesafioDocenteVista> listarTodos() {
        return repository.findAllByOrderByIdAsc().stream().map(DesafioServiceImpl::vistaDocente).toList();
    }

    @Override
    public org.springframework.data.domain.Page<DesafioDocenteVista> pagina(String buscar,
            cl.ipss.misionia.entity.Habilidad habilidad, Boolean activo, org.springframework.data.domain.Pageable pagina) {
        return repository.findAll((d, consulta, cb) -> cb.and(
                habilidad == null ? cb.conjunction() : cb.equal(d.get("habilidadPrincipal"), habilidad),
                activo == null ? cb.conjunction() : cb.equal(d.get("activo"), activo),
                cl.ipss.misionia.repository.BusquedaDocente.contiene(cb,
                        cb.concat(cb.concat(d.get("titulo"), " "), d.get("enunciado")), buscar)), pagina)
                .map(DesafioServiceImpl::vistaDocente);
    }

    @Override
    public List<DesafioPublicado> listarDiagnostico() {
        return repository.findAllByActivoTrueAndPublicadoDiagnosticoTrueOrderByOrdenDiagnosticoAsc().stream()
                .map(DesafioPublicado::desde).toList();
    }

    @Override
    public DesafioDocenteVista obtener(Long id) {
        return vistaDocente(exigirDesafio(id, repository.findById(id)));
    }

    @Override
    public DesafioFormulario formulario(Long id) {
        var desafio = exigirDesafio(id, repository.findById(id));
        var datos = new DesafioFormulario();
        datos.setTitulo(desafio.getTitulo());
        datos.setEnunciado(desafio.getEnunciado());
        datos.setOpcionA(desafio.getOpcionA());
        datos.setOpcionB(desafio.getOpcionB());
        datos.setOpcionC(desafio.getOpcionC());
        datos.setOpcionD(desafio.getOpcionD());
        datos.setRespuestaCorrecta(desafio.getRespuestaCorrecta());
        datos.setHabilidadPrincipal(desafio.getHabilidadPrincipal());
        datos.setHabilidadSecundaria(desafio.getHabilidadSecundaria());
        datos.setPuntajeJuego(desafio.getPuntajeJuego());
        datos.setFeedbackCorrecto(desafio.getFeedbackCorrecto());
        datos.setFeedbackIncorrecto(desafio.getFeedbackIncorrecto());
        datos.setPublicadoDiagnostico(desafio.isPublicadoDiagnostico());
        datos.setOrdenDiagnostico(desafio.getOrdenDiagnostico());
        datos.setMensajeNia(desafio.getMensajeNia());
        return datos;
    }

    @Override
    @Transactional
    public void crear(DesafioFormulario datos) {
        var actor = auditor.exigirDocente();
        var desafio = new Desafio();
        var campos = EnumSet.of(Campo.ACTIVO, Campo.PUBLICACION, Campo.PUNTAJE);
        var antes = vistaDocente(desafio);
        aplicar(desafio, datos);
        campos.addAll(camposEditados(antes, vistaDocente(desafio)));
        guardar(desafio);
        cambios.registrar(actor, TipoObjeto.DESAFIO, desafio.getId(), Operacion.ALTA, campos);
    }

    @Override
    @Transactional
    public void importarBancoInicial(List<DesafioFormulario> datos) {
        if (SecurityContextHolder.getContext().getAuthentication() != null) {
            throw new AccessDeniedException("La importación inicial no admite una sesión de usuario.");
        }
        if (repository.count() != 0) {
            throw new IllegalStateException("La preparación solo admite un banco de desafíos vacío.");
        }
        for (var formulario : datos) {
            var desafio = new Desafio();
            aplicar(desafio, formulario);
            guardar(desafio);
        }
    }

    @Override
    @Transactional
    public void actualizar(Long id, DesafioFormulario datos) {
        var actor = auditor.exigirDocente();
        Desafio desafio = exigirDesafio(id, repository.findOneById(id));
        var antes = vistaDocente(desafio);
        aplicar(desafio, datos);
        var campos = camposEditados(antes, vistaDocente(desafio));
        if (!campos.isEmpty()) {
            guardar(desafio);
            cambios.registrar(actor, TipoObjeto.DESAFIO, id, Operacion.EDICION, campos);
        }
    }

    private void aplicar(Desafio desafio, DesafioFormulario datos) {
        aplicarPublicacion(desafio, datos);
        desafio.setTitulo(datos.getTitulo());
        desafio.setEnunciado(datos.getEnunciado());
        desafio.setOpcionA(datos.getOpcionA());
        desafio.setOpcionB(datos.getOpcionB());
        desafio.setOpcionC(datos.getOpcionC());
        desafio.setOpcionD(datos.getOpcionD());
        desafio.setRespuestaCorrecta(datos.getRespuestaCorrecta());
        desafio.setHabilidadPrincipal(datos.getHabilidadPrincipal());
        desafio.setHabilidadSecundaria(datos.getHabilidadSecundaria());
        desafio.setPuntajeJuego(datos.getPuntajeJuego());
        desafio.setFeedbackCorrecto(datos.getFeedbackCorrecto());
        desafio.setFeedbackIncorrecto(datos.getFeedbackIncorrecto());
    }

    @Override
    @Transactional
    public void cambiarEstado(Long id, boolean activo) {
        var actor = auditor.exigirDocente();
        Desafio desafio = exigirDesafio(id, repository.findOneById(id));
        if (desafio.isActivo() != activo) {
            desafio.setActivo(activo);
            cambios.registrar(actor, TipoObjeto.DESAFIO, id,
                    activo ? Operacion.ACTIVACION : Operacion.DESACTIVACION, Set.of(Campo.ACTIVO));
        }
    }

    private static Set<Campo> camposEditados(DesafioDocenteVista anterior, DesafioDocenteVista actual) {
        var campos = EnumSet.noneOf(Campo.class);
        marcar(campos, Campo.TITULO, anterior.titulo(), actual.titulo());
        marcar(campos, Campo.ENUNCIADO, anterior.enunciado(), actual.enunciado());
        marcar(campos, Campo.OPCIONES, anterior.opcionA(), actual.opcionA());
        marcar(campos, Campo.OPCIONES, anterior.opcionB(), actual.opcionB());
        marcar(campos, Campo.OPCIONES, anterior.opcionC(), actual.opcionC());
        marcar(campos, Campo.OPCIONES, anterior.opcionD(), actual.opcionD());
        marcar(campos, Campo.RESPUESTA_CORRECTA, anterior.respuestaCorrecta(), actual.respuestaCorrecta());
        marcar(campos, Campo.HABILIDADES, anterior.habilidadPrincipal(), actual.habilidadPrincipal());
        marcar(campos, Campo.HABILIDADES, anterior.habilidadSecundaria(), actual.habilidadSecundaria());
        marcar(campos, Campo.PUNTAJE, anterior.puntajeJuego(), actual.puntajeJuego());
        marcar(campos, Campo.RETROALIMENTACION, anterior.feedbackCorrecto(), actual.feedbackCorrecto());
        marcar(campos, Campo.RETROALIMENTACION, anterior.feedbackIncorrecto(), actual.feedbackIncorrecto());
        marcar(campos, Campo.PUBLICACION, anterior.publicadoDiagnostico(), actual.publicadoDiagnostico());
        marcar(campos, Campo.ORDEN, anterior.ordenDiagnostico(), actual.ordenDiagnostico());
        marcar(campos, Campo.MENSAJE_NIA, anterior.mensajeNia(), actual.mensajeNia());
        return campos;
    }

    private static void marcar(Set<Campo> campos, Campo campo, Object anterior, Object actual) {
        if (!Objects.equals(anterior, actual)) {
            campos.add(campo);
        }
    }

    private static DesafioDocenteVista vistaDocente(Desafio desafio) {
        return new DesafioDocenteVista(desafio.getId(), desafio.getTitulo(), desafio.getEnunciado(),
                desafio.getOpcionA(), desafio.getOpcionB(), desafio.getOpcionC(), desafio.getOpcionD(),
                desafio.getRespuestaCorrecta(), desafio.getHabilidadPrincipal(), desafio.getHabilidadSecundaria(),
                desafio.getPuntajeJuego(), desafio.getFeedbackCorrecto(), desafio.getFeedbackIncorrecto(),
                desafio.isActivo(), desafio.isPublicadoDiagnostico(), desafio.getOrdenDiagnostico(),
                desafio.getMensajeNia());
    }

    private void aplicarPublicacion(Desafio desafio, DesafioFormulario datos) {
        boolean publicar = datos.isPublicadoDiagnostico();
        Integer orden = datos.getOrdenDiagnostico();
        if (publicar) {
            if (orden == null || orden < 1) {
                throw new PublicacionInvalidaException("ordenDiagnostico", "Asigna una posición positiva para publicar.");
            }
            if (repository.findByOrdenDiagnostico(orden).stream().anyMatch(otro -> !Objects.equals(otro.getId(), desafio.getId()))) {
                throw ordenOcupado();
            }
            if (!Integer.valueOf(350).equals(datos.getPuntajeJuego())) {
                throw new PublicacionInvalidaException("puntajeJuego", "Cada desafío publicado otorga 350 puntos.");
            }
            if (orden == 5 && (sinTexto(datos.getOpcionC()) || sinTexto(datos.getOpcionD()))) {
                throw new PublicacionInvalidaException("ordenDiagnostico", "La misión 5 requiere cuatro fragmentos.");
            }
            if (orden == 6 && (!contieneBloque(datos.getEnunciado(), "Texto original:") ||
                    !contieneBloque(datos.getEnunciado(), "Resumen de IA:"))) {
                throw new PublicacionInvalidaException("enunciado",
                        "La misión 6 debe incluir los párrafos «Texto original:» y «Resumen de IA:», ambos con texto.");
            }
        }
        if (desafio.isPublicadoDiagnostico() != publicar) {
            desafio.setPublicadoDiagnostico(publicar);
        }
        desafio.setOrdenDiagnostico(publicar ? orden : null);
        desafio.setMensajeNia(datos.getMensajeNia());
    }

    private boolean contieneBloque(String enunciado, String prefijo) {
        for (String parrafo : enunciado.strip().split("\\R(?:[ \\t]*\\R)+")) {
            String texto = parrafo.strip();
            if (texto.startsWith(prefijo) && !texto.substring(prefijo.length()).isBlank()) {
                return true;
            }
        }
        return false;
    }

    private boolean sinTexto(String texto) {
        return texto == null || texto.isBlank();
    }

    private void guardar(Desafio desafio) {
        try {
            repository.saveAndFlush(desafio);
        } catch (DataIntegrityViolationException ex) {
            if (ex.getMostSpecificCause() instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                throw ordenOcupado();
            }
            throw ex;
        }
    }

    private PublicacionInvalidaException ordenOcupado() {
        return new PublicacionInvalidaException("ordenDiagnostico", "Ya hay un desafío publicado en esa posición.");
    }

    private Desafio exigirDesafio(Long id, Optional<Desafio> resultado) {
        return resultado.orElseThrow(() -> new NoSuchElementException("No se encontró el desafío #" + id + "."));
    }
}
