package cl.ipss.misionia.entity;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(name = "registro_auditoria", indexes = @Index(name = "idx_auditoria_historial_objeto",
        columnList = "tipo_objeto, objeto_id, fecha_evento, id"))
public class RegistroAuditoria {
    public enum TipoObjeto { DESAFIO, ACTIVIDAD_FORTALECIMIENTO }

    public enum Operacion { ALTA, EDICION, ACTIVACION, DESACTIVACION }

    public enum Campo {
        TITULO, ENUNCIADO, OPCIONES, RESPUESTA_CORRECTA, HABILIDADES, PUNTAJE, RETROALIMENTACION,
        PUBLICACION, ORDEN, MENSAJE_NIA, CONSIGNA, NIVEL, TIPO, ORIENTACION, ACTIVO
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @CreatedDate
    @Column(name = "fecha_evento", nullable = false, updatable = false)
    private Instant fechaEvento;

    @CreatedBy
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id", nullable = false, updatable = false)
    private Usuario actor;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_objeto", nullable = false, length = 32, updatable = false)
    private TipoObjeto tipoObjeto;

    // Junto con tipoObjeto identifica el objeto de origen sin una clave foránea.
    @Column(name = "objeto_id", nullable = false, updatable = false)
    private Long objetoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16, updatable = false)
    private Operacion operacion;

    @Column(name = "campos_modificados", nullable = false, length = 255, updatable = false)
    private String camposModificados;

    protected RegistroAuditoria() {}

    public RegistroAuditoria(TipoObjeto tipoObjeto, long objetoId, Operacion operacion, Set<Campo> campos) {
        if (objetoId <= 0 || campos.isEmpty()) {
            throw new IllegalArgumentException("Indica un objeto válido y los nombres de los campos modificados.");
        }
        this.tipoObjeto = Objects.requireNonNull(tipoObjeto);
        this.objetoId = objetoId;
        this.operacion = Objects.requireNonNull(operacion);
        this.camposModificados = campos.stream().map(Campo::name).sorted().collect(Collectors.joining(","));
    }

    public Long getId() { return id; }
    public Instant getFechaEvento() { return fechaEvento; }
    public Usuario getActor() { return actor; }
    public TipoObjeto getTipoObjeto() { return tipoObjeto; }
    public Long getObjetoId() { return objetoId; }
    public Operacion getOperacion() { return operacion; }
    public String getCamposModificados() { return camposModificados; }
}
