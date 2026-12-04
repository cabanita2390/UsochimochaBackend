package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Lo que tiene adentro un conjunto (Configuración), en el orden en que se muestra. Reemplaza la lista
 * completa: lo que no venga se quita del conjunto (no se borra: las visitas viejas lo siguen usando).
 */
public record ConjuntoElementosRequest(
        @Schema(description = "Elementos del conjunto, en orden") @NotNull @Valid List<Item> elementos,
        @Schema(description = "La versión del conjunto que se vio al abrirlo; si otra persona guardó después, responde 409. "
                + "null = no se revisa (clientes anteriores)", example = "3")
        Integer version
) {
    /** Sin versión (clientes anteriores a la página por conjunto): no se revisa. */
    public ConjuntoElementosRequest(List<Item> elementos) {
        this(elementos, null);
    }

    /** Un elemento existente (elementoId) o uno nuevo por nombre (se reutiliza si ya existe escrito igual). */
    public record Item(
            @Schema(description = "ID de un elemento existente; null para crear o reutilizar por nombre", example = "4")
            Long elementoId,
            @Schema(description = "Nombre, cuando elementoId es null", example = "Fusibles") @Size(max = 200) String nombre,
            @Schema(description = "Al marcarlo se escribe cómo se encuentra", example = "false") Boolean pideDetalle,
            @Schema(description = "Repuestos del elemento en este conjunto, en orden. null = no se cambian (clientes anteriores); lista vacía = se quitan todos")
            @Valid List<RepuestoItem> repuestos,
            @Schema(description = "«Se cambió completo»: cada cuántos meses se cambia el elemento entero; null si no aplica. "
                    + "Solo se toma cuando vienen los repuestos", example = "24") Integer vidaUtilMeses,
            @Schema(description = "«Se cambió completo»: cada cuántas horas; null si no aplica. Solo se toma cuando vienen los repuestos")
            Integer vidaUtilHoras,
            @Schema(description = "Lo que se mide al marcarlo (D13), en orden. null = no se cambian (clientes anteriores); lista vacía = se quitan todas")
            @Valid List<MedidaItem> medidas
    ) {
        /** Sin medidas (clientes anteriores a V59): las medidas no se tocan. */
        public Item(Long elementoId, String nombre, Boolean pideDetalle, List<RepuestoItem> repuestos,
                Integer vidaUtilMeses, Integer vidaUtilHoras) {
            this(elementoId, nombre, pideDetalle, repuestos, vidaUtilMeses, vidaUtilHoras, null);
        }

        /** Sin repuestos (clientes anteriores a la hoja de vida): los repuestos no se tocan. */
        public Item(Long elementoId, String nombre, Boolean pideDetalle) {
            this(elementoId, nombre, pideDetalle, null);
        }

        /** Sin vida útil del elemento (clientes anteriores a V58): queda sin fecha. */
        public Item(Long elementoId, String nombre, Boolean pideDetalle, List<RepuestoItem> repuestos) {
            this(elementoId, nombre, pideDetalle, repuestos, null, null, null);
        }
    }

    /** Una medida existente (id) o una nueva por nombre (se reutiliza si ya existe escrita igual en ese elemento). */
    public record MedidaItem(
            @Schema(description = "ID de una medida existente; null para crear o reutilizar por nombre", example = "41") Long id,
            @Schema(example = "Desalineación horizontal inicial") @Size(max = 120) String nombre,
            @Schema(description = "NUMERO, SI_NO u OPCION", example = "NUMERO") String tipo,
            @Schema(description = "Solo NUMERO", example = "mm") @Size(max = 30) String unidad,
            @Schema(description = "Solo NUMERO; null = sin tope", example = "-10") java.math.BigDecimal minimo,
            @Schema(description = "Solo NUMERO; null = sin tope", example = "10") java.math.BigDecimal maximo,
            @Schema(description = "Solo NUMERO: sin decimales") Boolean entero,
            @Schema(description = "Solo OPCION: las opciones en su orden (al menos dos)") List<String> opciones
    ) {
    }

    /** Un repuesto existente (id) o uno nuevo por nombre (se reutiliza si ya existe escrito igual en ese elemento). */
    public record RepuestoItem(
            @Schema(description = "ID de un repuesto existente; null para crear o reutilizar por nombre", example = "12") Long id,
            @Schema(example = "Terminal de ojo 4/0") @Size(max = 200) String nombre,
            @Schema(description = "Unidad; null = «unidad»", example = "unidad") @Size(max = 30) String unidad,
            @Schema(description = "Cada cuántos meses se cambia; null si no aplica", example = "6") Integer vidaUtilMeses,
            @Schema(description = "Cada cuántas horas se cambia; null si no aplica") Integer vidaUtilHoras
    ) {
    }
}
