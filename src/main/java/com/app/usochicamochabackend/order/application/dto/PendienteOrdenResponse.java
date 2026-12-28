package com.app.usochicamochabackend.order.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/** Algo que necesita una orden de trabajo y todavía no la tiene (reunión 2026-12-28). */
public record PendienteOrdenResponse(
        @Schema(description = "Clave única de la fila", example = "MAQUINARIA-15-Sistema Frenos") String clave,
        @Schema(description = "MAQUINARIA, VEHICULO, MOTO o ESTACION") String modulo,
        @Schema(description = "Máquina, placa o estación", example = "Retroexcavadora 420E") String activo,
        @Schema(description = "Identificación, marca y tipo, o disciplina") String detalle,
        @Schema(description = "Qué está mal; es el título de la columna en su inspección", example = "Sistema Frenos") String area,
        @Schema(description = "Cómo se reportó", example = "Malo") String estado,
        @Schema(description = "MALO o REGULAR: el color y el orden") String nivel,
        LocalDateTime fecha,
        String reportadoPor,
        String observaciones,
        @Schema(description = "Inspección de máquina o de vehículo a la que se le crea la orden; null en estaciones") Long inspeccionId,
        @Schema(description = "La inspección de la máquina fue un imprevisto") Boolean imprevisto,
        @Schema(description = "Visita con el hallazgo; solo en estaciones") Long ejecucionId
) {
}
