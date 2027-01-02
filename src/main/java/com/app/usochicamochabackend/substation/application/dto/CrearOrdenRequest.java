package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

public record CrearOrdenRequest(
        @Schema(description = "Ejecución con el hallazgo que se corrige", example = "1234") Long ejecucionOrigenId,
        @Schema(description = "ALTA o MEDIA", example = "ALTA") String prioridad,
        @Schema(description = "Fecha límite (hoy o después)", example = "2026-10-25") LocalDate fechaLimite,
        @Schema(description = "Operario (usuario OPERARIO activo) que la ejecuta; null si es para cualquiera", example = "12") Long asignadoAId,
        @Schema(description = "true = la ven todos los operarios y queda a nombre del primero que la ejecute (sin asignadoAId)", example = "false") Boolean paraCualquiera,
        @Schema(description = "Actividad del catálogo con la que se registra la corrección (misma disciplina del hallazgo)", example = "5") Long actividadId,
        @Schema(description = "Qué hay que hacer", example = "Sellar la fisura del muro norte con mortero epóxico.") String instrucciones,
        @Schema(description = "Actividad escrita, de un solo uso (V61): cuando ninguna del catálogo sirve. Solo sin actividadId; "
                + "máx. 200. No aparece en ninguna lista ni la ofrece la próxima orden", example = "Cambio de la válvula de pie")
        String actividadTexto
) {
    /** Sin actividad escrita (clientes anteriores a V61). */
    public CrearOrdenRequest(Long ejecucionOrigenId, String prioridad, LocalDate fechaLimite, Long asignadoAId,
            Boolean paraCualquiera, Long actividadId, String instrucciones) {
        this(ejecucionOrigenId, prioridad, fechaLimite, asignadoAId, paraCualquiera, actividadId, instrucciones, null);
    }
}
