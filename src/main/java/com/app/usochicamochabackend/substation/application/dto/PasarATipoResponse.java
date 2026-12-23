package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Lo que hizo (o haría, con simular) el asistente «Pasar a tipo» (V74). */
public record PasarATipoResponse(
        Boolean simulado,
        String nombre,
        @Schema(description = "Componentes del tipo nuevo, con sus disciplinas y cuántos repuestos y medidas llevan")
        List<Componente> componentes,
        @Schema(description = "Equipos que toman el tipo") List<String> equipos,
        @Schema(description = "Elementos que se quedan solo en el conjunto (de la línea o del lugar)") List<String> quedanEnElConjunto,
        @Schema(description = "El tipo creado; null al simular") TipoEquipoResponse tipo,
        @Schema(description = "Equipos de esos conjuntos que no lo toman, con el porqué: «Motor 2 (Ayalas): ya es «Motor WEG»»")
        List<String> equiposQueNoLoToman
) {
    public record Componente(String nombre, List<String> disciplinas, Integer repuestos, Integer medidas) {
    }
}
