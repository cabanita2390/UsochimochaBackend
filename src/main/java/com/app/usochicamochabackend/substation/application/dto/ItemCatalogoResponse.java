package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ElementoEntity;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Conjunto o elemento del catálogo (formulario eléctrico, preguntas 9 y 11). */
public record ItemCatalogoResponse(
        @Schema(example = "3") Long id,
        @Schema(example = "Breaker") String nombre,
        @Schema(example = "ELECTRICO") String disciplina,
        @Schema(description = "Activo", example = "true") Boolean activa,
        @Schema(description = "Ya lo marcó alguna visita: su disciplina ya no se puede cambiar", example = "false") Boolean enUso,
        @Schema(description = "Solo conjuntos: código del ícono del móvil; null = genérico (y siempre null en elementos)", example = "GABINETE") String icono,
        @Schema(description = "Solo conjuntos: los elementos que tiene adentro, en orden; null en elementos")
        List<ElementoDeConjuntoResponse> elementos,
        @Schema(description = "Solo conjuntos: varios equipos por instalación (el móvil pregunta «¿Cuál?»); null en elementos")
        Boolean variosEquipos,
        @Schema(description = "Solo conjuntos: sus equipos registran horas de funcionamiento; null en elementos")
        Boolean llevaHoras,
        @Schema(description = "Solo conjuntos: versión actual (se manda de vuelta al guardar para detectar cambios de otra persona); null en elementos",
                example = "3")
        Integer version,
        @Schema(description = "Solo conjuntos: por par motor-bomba (V61); null en elementos") Boolean esPar
) {
    /** Sin equipos (clientes anteriores a la hoja de vida). */
    public ItemCatalogoResponse(Long id, String nombre, String disciplina, Boolean activa, Boolean enUso, String icono,
            List<ElementoDeConjuntoResponse> elementos) {
        this(id, nombre, disciplina, activa, enUso, icono, elementos, null, null, null, null);
    }

    public static ItemCatalogoResponse fromEntity(ConjuntoEntity c, Boolean enUso, List<ElementoDeConjuntoResponse> elementos) {
        return new ItemCatalogoResponse(c.getId(), c.getNombre(), c.getDisciplina().getCodigo(), c.getStatus(), enUso,
                c.getIcono(), elementos, c.getVariosEquipos(), c.getLlevaHoras(), c.getVersion(),
                Boolean.TRUE.equals(c.getEsPar()));
    }

    public static ItemCatalogoResponse fromEntity(ElementoEntity e, Boolean enUso) {
        return new ItemCatalogoResponse(e.getId(), e.getNombre(), e.getDisciplina().getCodigo(), e.getStatus(), enUso,
                null, null, null, null, null, null);
    }
}
