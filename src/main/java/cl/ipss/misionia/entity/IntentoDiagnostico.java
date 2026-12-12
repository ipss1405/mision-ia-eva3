package cl.ipss.misionia.entity;

import cl.ipss.misionia.config.TextoJsonJdbc;
import org.hibernate.annotations.JdbcTypeCode;

import java.util.Map;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;


@Entity
@DiscriminatorValue("DIAGNOSTICO")
public class IntentoDiagnostico extends EvaluacionEstudiante {

    private boolean completado;
    private int puntajeJuego;
    private int respuestasCorrectas;
    private int mejorRacha;
    private int razonamientoLogico;
    private int pensamientoCritico;
    private int verificacionInformacion;
    private int resolucionProblemas;
    private int autonomiaIa;
    @JdbcTypeCode(TextoJsonJdbc.CODIGO)
    private String desafiosJson;

    protected IntentoDiagnostico() {}

    public IntentoDiagnostico(String desafiosJson, Usuario propietario) {
        super(propietario);
        this.desafiosJson = desafiosJson;
    }

    public boolean isCompletado() { return completado; }
    public int getPuntajeJuego() { return puntajeJuego; }
    public int getRespuestasCorrectas() { return respuestasCorrectas; }
    public int getMejorRacha() { return mejorRacha; }
    public String getDesafiosJson() { return desafiosJson; }

    public int puntos(Habilidad habilidad) {
        return switch (habilidad) {
            case RAZONAMIENTO_LOGICO -> razonamientoLogico;
            case PENSAMIENTO_CRITICO -> pensamientoCritico;
            case VERIFICACION_INFORMACION -> verificacionInformacion;
            case RESOLUCION_PROBLEMAS -> resolucionProblemas;
            case AUTONOMIA_IA -> autonomiaIa;
        };
    }

    public void completar(int puntaje, int correctas, int racha, Map<Habilidad, Integer> puntos) {
        puntajeJuego = puntaje;
        respuestasCorrectas = correctas;
        mejorRacha = racha;
        razonamientoLogico = puntos.getOrDefault(Habilidad.RAZONAMIENTO_LOGICO, 0);
        pensamientoCritico = puntos.getOrDefault(Habilidad.PENSAMIENTO_CRITICO, 0);
        verificacionInformacion = puntos.getOrDefault(Habilidad.VERIFICACION_INFORMACION, 0);
        resolucionProblemas = puntos.getOrDefault(Habilidad.RESOLUCION_PROBLEMAS, 0);
        autonomiaIa = puntos.getOrDefault(Habilidad.AUTONOMIA_IA, 0);
        registrarFechaFin();
        completado = true;
    }
}
