package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Una clase de máquina con sus componentes y su preventivo vigentes (V61). */
public record TipoEquipoResponse(
        @Schema(example = "2") Long id,
        @Schema(example = "Bomba de eje horizontal") String nombre,
        Boolean activo,
        List<Componente> componentes,
        List<Preventivo> preventivo,
        @Schema(description = "Equipos activos de este tipo") Long equipos
) {
    public record Componente(Long id, String codigo, String descripcion, String cantidad) {
    }

    public record Preventivo(
            Long id,
            String actividad,
            @Schema(description = "Lo que sale en la ficha: la del repuesto si tiene («Cada 5000 horas»), si no la escrita",
                    example = "Cada 5000 horas") String periodicidad,
            String materiales,
            Long repuestoId,
            @Schema(example = "6313-C3") String repuestoNombre
    ) {
    }
}
