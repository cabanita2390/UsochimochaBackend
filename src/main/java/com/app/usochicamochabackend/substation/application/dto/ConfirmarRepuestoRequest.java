package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Confirmar un repuesto «Por revisar». */
public record ConfirmarRepuestoRequest(
        @Schema(description = "El nombre corregido; null = como lo escribió el operario", example = "6311 ZZ")
        @Size(max = 200) String nombre,
        @Schema(description = "Cada cuántos meses se cambia (con cambiarVidaUtil); null si va por horas o no tiene", example = "12")
        @Positive Integer vidaUtilMeses,
        @Schema(description = "Cada cuántas horas se cambia (con cambiarVidaUtil); null si va por meses o no tiene", example = "2000")
        @Positive Integer vidaUtilHoras,
        @Schema(description = "true = la vida útil es la que viene (los dos null = sin vida útil: no avisará cambios). "
                + "null o false = la deja como estaba (clientes anteriores)")
        Boolean cambiarVidaUtil
) {
    /** Solo el nombre (web anterior a la vida útil al confirmar). */
    public ConfirmarRepuestoRequest(String nombre) {
        this(nombre, null, null, null);
    }
}
