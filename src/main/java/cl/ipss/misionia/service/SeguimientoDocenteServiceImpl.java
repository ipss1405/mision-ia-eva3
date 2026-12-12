package cl.ipss.misionia.service;

import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import cl.ipss.misionia.repository.BusquedaDocente;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cl.ipss.misionia.entity.Habilidad;
import cl.ipss.misionia.entity.IntentoDiagnostico;
import cl.ipss.misionia.entity.PracticaFortalecimiento;
import cl.ipss.misionia.entity.Rol;
import cl.ipss.misionia.entity.Usuario;
import cl.ipss.misionia.repository.IntentoDiagnosticoRepository;
import cl.ipss.misionia.repository.PracticaFortalecimientoRepository;
import cl.ipss.misionia.repository.UsuarioRepository;

@Service
@Transactional(readOnly = true)
public class SeguimientoDocenteServiceImpl implements ISeguimientoDocenteService {
    private final UsuarioRepository usuarios;
    private final IntentoDiagnosticoRepository intentos;
    private final PracticaFortalecimientoRepository practicas;
    private final IIntentoDiagnosticoService diagnosticos;

    public SeguimientoDocenteServiceImpl(UsuarioRepository usuarios, IntentoDiagnosticoRepository intentos,
            PracticaFortalecimientoRepository practicas, IIntentoDiagnosticoService diagnosticos) {
        this.usuarios = usuarios;
        this.intentos = intentos;
        this.practicas = practicas;
        this.diagnosticos = diagnosticos;
    }

    @Override
    public Resumen resumen() {
        var ids = intentos.findAllByCompletadoTrueAndPropietarioRolOrderByFechaFinDescIdDesc(Rol.ESTUDIANTE)
                .stream().map(IntentoDiagnostico::getId).toList();
        var resultados = diagnosticos.resultadosDocentes(ids).values();
        var habilidades = Arrays.stream(Habilidad.values()).map(habilidad -> {
            var valores = resultados.stream().flatMap(r -> r.indicadores().stream())
                    .filter(i -> i.nombre().equals(habilidad.getEtiqueta()) && i.porcentaje() != null)
                    .mapToInt(IIntentoDiagnosticoService.Indicador::porcentaje);
            return new Barra(habilidad.getEtiqueta(), redondear(valores.average()));
        }).toList();
        return new Resumen(usuarios.countByRol(Rol.ESTUDIANTE), resultados.size(), practicas.countByFechaFinIsNotNullAndPropietarioRol(Rol.ESTUDIANTE),
                redondear(resultados.stream().mapToDouble(this::porcentajeExacto).average()), habilidades);
    }

    @Override
    public List<Estudiante> estudiantes() {
        return estudiantes(usuarios.findByRolOrderByNombreAsc(Rol.ESTUDIANTE));
    }

    @Override
    public List<SelectorEstudiante> selectorEstudiantes() {
        return usuarios.findByRolOrderByNombreAscIdAsc(Rol.ESTUDIANTE).stream()
                .map(u -> new SelectorEstudiante(u.getId(), u.getNombre(), u.getCorreo())).toList();
    }

    @Override
    public Page<Estudiante> estudiantes(String buscar, Pageable pagina) {
        var seleccion = usuarios.findAll((u, consulta, cb) -> cb.and(
                cb.equal(u.get("rol"), Rol.ESTUDIANTE),
                BusquedaDocente.contiene(cb, cb.concat(cb.concat(u.get("nombre"), " "), u.get("correo")), buscar)), pagina);
        var calculados = estudiantes(seleccion.getContent()).iterator();
        return seleccion.map(usuario -> calculados.next());
    }

    private List<Estudiante> estudiantes(List<Usuario> seleccion) {
        if (seleccion.isEmpty()) return List.of();
        var ids = seleccion.stream().map(Usuario::getId).toList();
        var ultimos = new LinkedHashMap<Long, UUID>();
        for (var intento : intentos.findAllByCompletadoTrueAndPropietarioRolAndPropietarioIdInOrderByFechaFinDescIdDesc(
                Rol.ESTUDIANTE, ids)) {
            ultimos.putIfAbsent(intento.getPropietario().getId(), intento.getId());
        }
        var resultados = diagnosticos.resultadosDocentes(ultimos.values());
        var ultimasPracticas = new LinkedHashMap<Long, PracticaFortalecimiento>();
        for (var practica : practicas.findAllByPropietarioRolAndPropietarioIdInOrderByFechaInicioDescIdDesc(
                Rol.ESTUDIANTE, ids)) {
            ultimasPracticas.putIfAbsent(practica.getPropietario().getId(), practica);
        }
        var conteos = contar(List.copyOf(ultimasPracticas.values()));
        return seleccion.stream().map(usuario -> {
            var resultado = ultimos.containsKey(usuario.getId()) ? resultados.get(ultimos.get(usuario.getId())) : null;
            var practica = ultimasPracticas.get(usuario.getId());
            return new Estudiante(usuario.getId(), usuario.getNombre(), usuario.getCorreo(),
                    resultado == null ? null : Math.round(porcentajeExacto(resultado)),
                    practica == null ? null : vistaPractica(practica, conteos));
        }).toList();
    }

    @Override
    public Detalle detalle(long id) {
        var usuario = usuarios.findById(id).filter(u -> u.getRol() == Rol.ESTUDIANTE)
                .orElseThrow(NoSuchElementException::new);
        var oficial = intentos.findFirstByPropietarioCorreoAndCompletadoTrueOrderByFechaFinDesc(usuario.getCorreo())
                .map(this::resultado).orElse(null);
        var guardadas = practicas.findByPropietarioIdOrderByFechaInicioDesc(id);
        var conteos = contar(guardadas);
        var rondas = guardadas.stream().map(p -> vistaPractica(p, conteos)).toList();
        var estudiante = new Estudiante(id, usuario.getNombre(), usuario.getCorreo(),
                oficial == null ? null : Math.round(porcentajeExacto(oficial)), rondas.isEmpty() ? null : rondas.getFirst());
        var respuestas = oficial == null ? List.<Respuesta>of() : oficial.respuestas().stream().map(r -> {
            var desafio = oficial.desafios().stream().filter(d -> d.orden() == r.ordenDesafio()).findFirst();
            return new Respuesta(r.ordenDesafio(), desafio.map(DesafioPublicado::titulo).orElse(""),
                    r.opcionSeleccionada(), r.correcta());
        }).toList();
        return new Detalle(estudiante, oficial, respuestas, rondas);
    }

    private IIntentoDiagnosticoService.Resultado resultado(IntentoDiagnostico intento) {
        return diagnosticos.obtenerResultado(intento.getId(), intento.getPropietario().getCorreo());
    }

    private double porcentajeExacto(IIntentoDiagnosticoService.Resultado r) {
        return 100.0 * r.respuestasCorrectas() / r.respuestas().size();
    }

    private static Long redondear(java.util.OptionalDouble promedio) {
        return promedio.isPresent() ? Math.round(promedio.getAsDouble()) : null;
    }

    private Map<UUID, Long> contar(List<PracticaFortalecimiento> rondas) {
        if (rondas.isEmpty()) return Map.of();
        return practicas.contarRespuestas(rondas.stream().map(PracticaFortalecimiento::getId).toList()).stream()
                .collect(Collectors.toMap(PracticaFortalecimientoRepository.ConteoRonda::getId,
                        PracticaFortalecimientoRepository.ConteoRonda::getRespondidas));
    }

    private Practica vistaPractica(PracticaFortalecimiento practica, Map<UUID, Long> conteos) {
        return new Practica(practica.getHabilidad().getEtiqueta(), practica.getRonda(),
                conteos.getOrDefault(practica.getId(), 0L).intValue(), PracticaFortalecimiento.TOTAL_ACTIVIDADES, practica.getPuntaje(),
                PracticaFortalecimiento.TOTAL_ACTIVIDADES * PracticaFortalecimiento.PUNTOS_POR_ACIERTO,
                practica.estaCompletada());
    }
}
