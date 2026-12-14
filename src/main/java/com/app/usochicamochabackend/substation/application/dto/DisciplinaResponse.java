package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import io.swagger.v3.oas.annotations.media.Schema;

/** Una disciplina y lo que la web y el móvil deben hacer con ella. */
public record DisciplinaResponse(
        @Schema(example = "ELECTRICO") String codigo,
        @Schema(example = "Eléctrico") String nombre,
        @Schema(description = "Letra de las celdas del cronograma", example = "E") String sigla,
        @Schema(description = "Orden en listas y filtros", example = "2") Integer orden,
        @Schema(description = "El móvil permite registrar visitas de esta disciplina") Boolean capturaMovil,
        @Schema(description = "Conjuntos en \"¿Qué se intervino?\": NO, OPCIONAL u OBLIGATORIO", example = "OPCIONAL")
        String conjuntos,
        @Schema(description = "\"¿Qué se intervino?\" pide también elementos") Boolean usaElementos,
        @Schema(description = "La visita marca equipos (Electromecánico)") Boolean usaEquipos,
        @Schema(description = "Sin uso desde V59: los controles son medidas de los elementos (D13)")
        Boolean usaControles,
        @Schema(description = "La visita pregunta por repuestos cambiados y horas de funcionamiento (hoja de vida)")
        Boolean usaRepuestos,
        @Schema(description = "El paso Resultado pregunta «¿Se intervino algún componente crítico?» (V59)")
        Boolean usaCriticos,
        @Schema(description = "Cada elemento marcado dice cómo quedó: Bueno, Regular o Malo (V61)") Boolean usaEstado
) {
    public static DisciplinaResponse fromEntity(DisciplinaEntity d) {
        return new DisciplinaResponse(d.getCodigo(), d.getNombre() != null ? d.getNombre() : d.getCodigo(),
                d.getSigla() != null ? d.getSigla() : d.getCodigo().substring(0, 1),
                d.getOrden(), d.getCapturaMovil(), d.getConjuntos(), d.getUsaElementos(), d.getUsaEquipos(),
                d.getUsaControles(), d.getUsaRepuestos(), d.getUsaCriticos(),
                Boolean.TRUE.equals(d.getUsaEstado()));
    }
}
