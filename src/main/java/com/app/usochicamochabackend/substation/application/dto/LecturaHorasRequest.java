package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Horas de funcionamiento leídas en el horómetro de un equipo. */
public record LecturaHorasRequest(
        @Schema(description = "Equipo que lleva horas (motor)", example = "31") Long equipoId,
        @Schema(description = "Horas del horómetro (≥ 0)", example = "1240") Integer horas
) {
}
