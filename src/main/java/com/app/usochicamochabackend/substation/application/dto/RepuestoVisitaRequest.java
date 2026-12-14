package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/**
 * Un repuesto cambiado en la visita (paso «Repuestos» del móvil). Va uno de tres: {@code repuestoId}
 * (botón del catálogo), {@code elementoCompleto} («Se cambió completo») o {@code repuestoOtro} («Otro»,
 * queda «Por revisar» en Configuración).
 */
public record RepuestoVisitaRequest(
        @Schema(description = "Equipo (Motor 3); null en conjuntos de un solo equipo o sin equipos cargados", example = "31") Long equipoId,
        @Schema(description = "Conjunto de la parte", example = "7") Long conjuntoId,
        @Schema(description = "Elemento (la parte que se tocó)", example = "4") Long elementoId,
        @Schema(description = "Repuesto del catálogo; null si es «Se cambió completo» u «Otro»", example = "12") Long repuestoId,
        @Schema(description = "«Se cambió completo»: el repuesto es el elemento mismo") Boolean elementoCompleto,
        @Schema(description = "«Otro»: lo que escribió el operario (máx. 200)", example = "Terminal 4/0 grande") String repuestoOtro,
        @Schema(description = "Cantidad (> 0)", example = "1") BigDecimal cantidad,
        @Schema(description = "Conjunto por par (V61): la línea donde se cambió; el servidor elige motor o bomba según "
                + "el destino del elemento. null fuera de un par o si ya viene equipoId", example = "3")
        Long subsistemaId
) {
    /** Sin línea (móviles anteriores a V61). */
    public RepuestoVisitaRequest(Long equipoId, Long conjuntoId, Long elementoId, Long repuestoId,
            Boolean elementoCompleto, String repuestoOtro, BigDecimal cantidad) {
        this(equipoId, conjuntoId, elementoId, repuestoId, elementoCompleto, repuestoOtro, cantidad, null);
    }
}
