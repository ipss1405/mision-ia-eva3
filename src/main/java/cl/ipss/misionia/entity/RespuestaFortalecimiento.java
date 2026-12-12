package cl.ipss.misionia.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class RespuestaFortalecimiento {
    @Column(nullable = false, length = 120)
    private String respuesta;

    @Column(nullable = false)
    private boolean correcta;

    protected RespuestaFortalecimiento() {}

    RespuestaFortalecimiento(String respuesta, boolean correcta) {
        this.respuesta = respuesta;
        this.correcta = correcta;
    }

    public String getRespuesta() { return respuesta; }
    public boolean esCorrecta() { return correcta; }
}
