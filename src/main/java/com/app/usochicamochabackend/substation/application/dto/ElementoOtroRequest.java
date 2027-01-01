package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * "Otro" en los elementos de un conjunto: el texto se guarda normalizado como un elemento de ese
 * conjunto (provisional, para revisión en Configuración) y el siguiente ya lo encuentra en la lista.
 */
public record ElementoOtroRequest(
        @Schema(description = "Conjunto donde se trabajó", example = "7") Long conjuntoId,
        @Schema(description = "Nombre del elemento, máx. 200", example = "Bornera auxiliar") String texto,
        @Schema(description = "Equipo donde se trabajó (Motor 3); null en conjuntos de un solo equipo o sin equipos cargados")
        Long equipoId,
        @Schema(description = "Cómo quedó: BUENO, REGULAR o MALO (V61); ver ElementoMarcadoRequest.estado", example = "BUENO")
        String estado,
        @Schema(description = "Conjunto por par (V61): a qué va el elemento nuevo, MOTOR, BOMBA o AMBOS; null = AMBOS",
                example = "BOMBA")
        String destino,
        @Schema(description = "Conjunto por par (V61): la línea marcada", example = "3") Long subsistemaId,
        @Schema(description = "Conjunto por par: en qué se trabajó de esa línea, MOTOR o BOMBA; null o AMBOS = los dos "
                + "(según destino). Ver ElementoMarcadoRequest.parte", example = "BOMBA") String parte
) {
    /** Sin decir en qué parte del par se trabajó (móviles anteriores). */
    public ElementoOtroRequest(Long conjuntoId, String texto, Long equipoId, String estado, String destino, Long subsistemaId) {
        this(conjuntoId, texto, equipoId, estado, destino, subsistemaId, null);
    }

    /** Fuera de un conjunto por par. */
    public ElementoOtroRequest(Long conjuntoId, String texto, Long equipoId, String estado) {
        this(conjuntoId, texto, equipoId, estado, null, null);
    }

    /** Sin estado (móviles anteriores a V61). */
    public ElementoOtroRequest(Long conjuntoId, String texto, Long equipoId) {
        this(conjuntoId, texto, equipoId, null, null, null);
    }
    /** Sin equipo (móviles anteriores a la hoja de vida). */
    public ElementoOtroRequest(Long conjuntoId, String texto) {
        this(conjuntoId, texto, null);
    }
}
