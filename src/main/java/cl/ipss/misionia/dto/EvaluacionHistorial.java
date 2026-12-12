package cl.ipss.misionia.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record EvaluacionHistorial(UUID id, String tipo, LocalDateTime fechaInicio, LocalDateTime fechaFin) {}
