package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * «Cómo se registra» una disciplina (Configuración › Disciplinas): lo que el celular le pregunta al
 * operario. Cada campo null = no cambia. El código, el nombre, la sigla y el orden no se editan aquí.
 */
public record DisciplinaRequest(
        @Schema(description = "Los operarios la registran desde el celular") Boolean capturaMovil,
        @Schema(description = "Conjuntos en «¿Qué se intervino?»: NO, OPCIONAL u OBLIGATORIO", example = "OBLIGATORIO")
        String conjuntos,
        @Schema(description = "Sus equipos tienen hoja de vida (pide conjuntos)") Boolean usaEquipos,
        @Schema(description = "Paso «Repuestos» y horas del horómetro (pide equipos)") Boolean usaRepuestos,
        @Schema(description = "«¿Se intervino algún componente crítico?» (pide elementos)") Boolean usaCriticos,
        @Schema(description = "Bueno / Regular / Malo por elemento marcado (pide elementos)") Boolean usaEstado
) {
}
