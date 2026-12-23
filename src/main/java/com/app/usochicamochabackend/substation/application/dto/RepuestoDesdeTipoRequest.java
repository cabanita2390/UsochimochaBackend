package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Un componente del tipo de equipo que pasa a ser repuesto de un elemento del conjunto (p. ej. «Rodamiento 6313-C3»
 * del tipo «Bomba centrífuga» → repuesto «6313-C3» de Rodamientos): así sale en el paso «Repuestos» del móvil.
 */
public record RepuestoDesdeTipoRequest(
        @Schema(description = "Conjunto del elemento", example = "11") @NotNull Long conjuntoId,
        @Schema(description = "Elemento dentro de ese conjunto", example = "100") @NotNull Long elementoId,
        @Schema(description = "Nombre del repuesto (la referencia)", example = "6313-C3") @NotBlank @Size(max = 200) String nombre,
        @Schema(description = "Unidad; null = «unidad»", example = "unidad") @Size(max = 30) String unidad,
        @Schema(description = "Cada cuántos meses se cambia; null si no aplica") Integer vidaUtilMeses,
        @Schema(description = "Cada cuántas horas se cambia; null si no aplica", example = "5000") Integer vidaUtilHoras
) {
}
