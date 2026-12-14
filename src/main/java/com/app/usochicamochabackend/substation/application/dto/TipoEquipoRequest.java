package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Una clase de máquina (V61): «Bomba de eje horizontal», «Motor eléctrico». Sus componentes y su mantenimiento
 * preventivo salen en la ficha F18 de cada equipo de ese tipo. Las listas reemplazan las anteriores: lo que no venga
 * se quita (no se borra).
 */
public record TipoEquipoRequest(
        @Schema(example = "Bomba de eje horizontal") @NotBlank @Size(max = 120) String nombre,
        @Schema(description = "Componentes, en orden; null = no se cambian (solo al editar)") @Valid List<Componente> componentes,
        @Schema(description = "Mantenimiento preventivo necesario, en orden; null = no se cambia (solo al editar)")
        @Valid List<Preventivo> preventivo
) {
    public record Componente(
            @Schema(description = "Uno existente; null para uno nuevo", example = "3") Long id,
            @Schema(example = "B-01") @Size(max = 40) String codigo,
            @Schema(example = "Impulsor") @NotBlank @Size(max = 300) String descripcion,
            @Schema(description = "Texto, como en el papel", example = "1") @Size(max = 40) String cantidad
    ) {
    }

    public record Preventivo(
            @Schema(description = "Uno existente; null para uno nuevo", example = "5") Long id,
            @Schema(example = "Cambio de rodamientos") @NotBlank @Size(max = 300) String actividad,
            @Schema(description = "Texto libre; con repuestoId se ignora (sale de la vida útil del repuesto)",
                    example = "Cada 6 meses") @Size(max = 80) String periodicidad,
            @Schema(example = "Rodamientos 6313-C3") @Size(max = 300) String materiales,
            @Schema(description = "Repuesto cuya vida útil es la periodicidad («Cada 5000 horas»): así la ficha y el próximo "
                    + "cambio nunca se contradicen. null = la periodicidad escrita", example = "12") Long repuestoId
    ) {
    }
}
