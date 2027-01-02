package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Una clase de máquina con sus componentes y su preventivo vigentes (V61); desde V74, la plantilla de sus equipos. */
public record TipoEquipoResponse(
        @Schema(example = "2") Long id,
        @Schema(example = "Bomba de eje horizontal") String nombre,
        Boolean activo,
        List<Componente> componentes,
        List<Preventivo> preventivo,
        @Schema(description = "Equipos activos de este tipo") Long equipos,
        @Schema(description = "V74: MOTOR, BOMBA, VALVULA o null") String rol,
        @Schema(description = "V74: la que se manda al editar") Integer version,
        @Schema(description = "V74: dónde se ven sus componentes ahora (conjunto, disciplina y equipos de este tipo ahí)")
        List<UsadoEn> usadoEn
) {
    /** Sin plantilla (anterior a V74). */
    public TipoEquipoResponse(Long id, String nombre, Boolean activo, List<Componente> componentes,
            List<Preventivo> preventivo, Long equipos) {
        this(id, nombre, activo, componentes, preventivo, equipos, null, 0, List.of());
    }

    public record Componente(
            Long id,
            String codigo,
            String descripcion,
            String cantidad,
            @Schema(description = "V74: disciplinas donde aparece (vacía = solo en el F18)") List<String> disciplinas,
            Boolean pideDetalle,
            Boolean pasoPropio,
            Integer vidaUtilMeses,
            Integer vidaUtilHoras,
            @Schema(description = "V74: sus repuestos (referencias), los «Por revisar» incluidos") List<RepuestoResponse> repuestos,
            @Schema(description = "V74: lo que se mide, cada una con su disciplina") List<Medida> medidas,
            @Schema(description = "V74: se cambia (tiene repuestos o vida útil de cambio total)") Boolean seCambia,
            @Schema(description = "V75: sale en «Componentes» del F18; false = solo se pregunta en la visita") Boolean saleEnF18
    ) {
        /** Solo la ficha del F18 (anterior a V74). */
        public Componente(Long id, String codigo, String descripcion, String cantidad) {
            this(id, codigo, descripcion, cantidad, List.of(), false, false, null, null, List.of(), List.of(), false, true);
        }
    }

    public record Medida(Long id, String disciplina, String nombre, String tipo, String unidad, java.math.BigDecimal minimo,
            java.math.BigDecimal maximo, Boolean entero, List<String> opciones, String grupo) {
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

    /** Un conjunto donde se ven sus componentes (V74). */
    public record UsadoEn(Long conjuntoId, String conjuntoNombre, String disciplina, Long equipos,
            @Schema(description = "Es el tipo por defecto del conjunto (los equipos que nacen en la primera visita)")
            Boolean porDefecto) {
    }
}
