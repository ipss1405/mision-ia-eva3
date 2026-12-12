package cl.ipss.misionia.entity;

import cl.ipss.misionia.config.TextoJsonJdbc;
import org.hibernate.annotations.JdbcTypeCode;

import cl.ipss.misionia.entity.PracticaFortalecimiento.Nivel;
import jakarta.persistence.*;

@Entity
@Table(name = "actividad_fortalecimiento")
public class ActividadFortalecimiento {
    public enum Tipo {
        ALTERNATIVA("Alternativa"), COMPLETAR("Completar oración");

        private final String etiqueta;

        Tipo(String etiqueta) { this.etiqueta = etiqueta; }
        public String getEtiqueta() { return etiqueta; }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Habilidad habilidad;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Nivel nivel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Tipo tipo;

    @Column(nullable = false)
    private boolean activo = true;

    @JdbcTypeCode(TextoJsonJdbc.CODIGO)
    @Column(nullable = false)
    private String ejercicioJson;

    @Column(unique = true, length = 80, updatable = false)
    private String claveSemilla;

    protected ActividadFortalecimiento() {}

    public ActividadFortalecimiento(Habilidad habilidad, Nivel nivel, Tipo tipo, String ejercicioJson,
            String claveSemilla) {
        actualizar(habilidad, nivel, tipo, ejercicioJson);
        this.claveSemilla = claveSemilla;
    }

    public void actualizar(Habilidad habilidad, Nivel nivel, Tipo tipo, String ejercicioJson) {
        this.habilidad = habilidad;
        this.nivel = nivel;
        this.tipo = tipo;
        this.ejercicioJson = ejercicioJson;
    }

    public Long getId() { return id; }
    public Habilidad getHabilidad() { return habilidad; }
    public Nivel getNivel() { return nivel; }
    public Tipo getTipo() { return tipo; }
    public boolean isActivo() { return activo; }
    public String getEjercicioJson() { return ejercicioJson; }
    public String getClaveSemilla() { return claveSemilla; }
    public void setActivo(boolean activo) { this.activo = activo; }
}
