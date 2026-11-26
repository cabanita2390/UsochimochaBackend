package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

/** El repuesto de un equipo al que antes le toca cambio (según la vida útil configurada). */
public record HojaVidaProximoCambio(
        @Schema(example = "Terminal de ojo 4/0") String repuestoNombre,
        @Schema(example = "Borneras de potencia") String elementoNombre,
        @Schema(description = "Fecha del próximo cambio; null si va por horas") LocalDate fecha,
        @Schema(description = "Horas del próximo cambio; null si va por fecha") Integer horas,
        @Schema(description = "Ya llegó o pasó") Boolean vencido,
        @Schema(description = "Vence en lo que queda del mes en curso") Boolean esteMes
) {
}
