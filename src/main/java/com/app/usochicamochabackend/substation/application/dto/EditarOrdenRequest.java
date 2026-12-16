package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

/** Solo mientras la orden está ASIGNADA: reasignar, cambiar plazo, prioridad, actividad o instrucciones. */
public record EditarOrdenRequest(
        @Schema(example = "MEDIA") String prioridad,
        @Schema(example = "2026-11-05") LocalDate fechaLimite,
        @Schema(example = "12") Long asignadoAId,
        @Schema(description = "true = pasarla a cualquier operario (excluye asignadoAId)") Boolean paraCualquiera,
        @Schema(example = "5") Long actividadId,
        String instrucciones,
        @Schema(description = "Actividad escrita, de un solo uso (V61); solo sin actividadId. null = no se cambia",
                example = "Cambio de la válvula de pie")
        String actividadTexto,
        @Schema(description = "Versión de la orden que se leyó (V66). Si otra persona la editó después, 409. "
                + "null = no se comprueba (clientes anteriores)", example = "2")
        Integer version
) {
    /** Sin versión (clientes anteriores a V66): no se comprueba. */
    public EditarOrdenRequest(String prioridad, LocalDate fechaLimite, Long asignadoAId, Boolean paraCualquiera,
            Long actividadId, String instrucciones, String actividadTexto) {
        this(prioridad, fechaLimite, asignadoAId, paraCualquiera, actividadId, instrucciones, actividadTexto, null);
    }

    /** Sin actividad escrita (clientes anteriores a V61). */
    public EditarOrdenRequest(String prioridad, LocalDate fechaLimite, Long asignadoAId, Boolean paraCualquiera,
            Long actividadId, String instrucciones) {
        this(prioridad, fechaLimite, asignadoAId, paraCualquiera, actividadId, instrucciones, null, null);
    }
}
