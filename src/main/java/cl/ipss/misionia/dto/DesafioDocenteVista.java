package cl.ipss.misionia.dto;

import cl.ipss.misionia.entity.Habilidad;

public record DesafioDocenteVista(Long id, String titulo, String enunciado,
        String opcionA, String opcionB, String opcionC, String opcionD, String respuestaCorrecta,
        Habilidad habilidadPrincipal, Habilidad habilidadSecundaria, Integer puntajeJuego,
        String feedbackCorrecto, String feedbackIncorrecto, boolean activo, boolean publicadoDiagnostico,
        Integer ordenDiagnostico, String mensajeNia) {}
