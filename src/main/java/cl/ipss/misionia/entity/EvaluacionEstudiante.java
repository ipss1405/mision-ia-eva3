package cl.ipss.misionia.entity;

import java.time.LocalDateTime;
import java.util.UUID;


import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Table;

@Entity
@Table(name = "evaluacion_estudiante", indexes = @Index(name = "idx_evaluacion_historial",
        columnList = "propietario_id, fecha_inicio, id"), check = {
            @CheckConstraint(name = "ck_evaluacion_tipo", constraint = "tipo IN ('DIAGNOSTICO', 'PRACTICA')"),
            @CheckConstraint(name = "ck_evaluacion_practica_datos", constraint =
                    "tipo <> 'PRACTICA' OR (propietario_id IS NOT NULL AND fecha_inicio IS NOT NULL)")
        })
@Inheritance(strategy = InheritanceType.JOINED)
@DiscriminatorColumn(name = "tipo", length = 16)
public abstract class EvaluacionEstudiante {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "propietario_id")
    private Usuario propietario;

    @Column(name = "fecha_inicio")
    private LocalDateTime fechaInicio = LocalDateTime.now();

    @Column(name = "fecha_fin")
    private LocalDateTime fechaFin;

    protected EvaluacionEstudiante() {}

    protected EvaluacionEstudiante(Usuario propietario) {
        this.propietario = propietario;
    }

    public UUID getId() { return id; }
    public Usuario getPropietario() { return propietario; }
    public LocalDateTime getFechaFin() { return fechaFin; }

    protected void registrarFechaFin() {
        fechaFin = LocalDateTime.now();
    }
}
