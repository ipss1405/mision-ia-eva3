package cl.ipss.misionia.service;

import java.util.List;

public record PreguntaDiagnostico(int orden, String titulo, String enunciado, List<DesafioPublicado.Opcion> opciones) {

    public static PreguntaDiagnostico desde(DesafioPublicado desafio) {
        return new PreguntaDiagnostico(desafio.orden(), desafio.titulo(), desafio.enunciado(), desafio.opciones());
    }
}
