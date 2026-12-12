package cl.ipss.misionia.service;

import java.util.UUID;

public record ResumenCampus(String estudiante, UUID diagnosticoId, UUID diagnosticoPendienteId, boolean practicaRealizada,
        boolean practicaCompletada) {}
