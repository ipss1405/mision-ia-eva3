package cl.ipss.misionia.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "usuario")
public class Usuario {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(nullable = false, unique = true, length = 254)
    private String correo;

    @Column(nullable = false, length = 60)
    private String claveHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Rol rol;

    protected Usuario() {}

    public Usuario(String nombre, String correo, String claveHash, Rol rol) {
        this.nombre = nombre;
        this.correo = correo;
        this.claveHash = claveHash;
        this.rol = rol;
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public String getCorreo() { return correo; }
    public String getClaveHash() { return claveHash; }
    public Rol getRol() { return rol; }
}
