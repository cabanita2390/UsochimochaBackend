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
            @Schema(description = "«Cambio total»: cada cuántos meses se cambia el elemento entero; null si no aplica. "
                    + "Solo se toma cuando vienen los repuestos", example = "24") Integer vidaUtilMeses,
            @Schema(description = "«Cambio total»: cada cuántas horas; null si no aplica. Solo se toma cuando vienen los repuestos")
            Integer vidaUtilHoras,
            @Schema(description = "Lo que se mide al marcarlo (D13), en orden. null = no se cambian (clientes anteriores); lista vacía = se quitan todas")
            @Valid List<MedidaItem> medidas,
            @Schema(description = "Conjunto por par (V61): MOTOR, BOMBA o AMBOS. null = no se cambia (clientes anteriores)",
                    example = "BOMBA") String destino,
            @Schema(description = "El móvil lo pregunta en su propio paso (V61, P1). null = no se cambia")
            Boolean pasoPropio,
            @Schema(description = "Lista de repuestos compartida que usa (V61): el paso «Repuestos» ofrece los de la lista en "
                    + "vez de los suyos. null = no se cambia; 0 = deja de usar lista", example = "4")
            Long listaRepuestosId,
            @Schema(description = "Conjunto por par, destino AMBOS (V73): una sola pieza para el motor y la bomba. "
                    + "null = no se cambia") Boolean piezaUnica
    ) {
        /** Sin pieza única (clientes anteriores a V73): no se cambia. */
        public Item(Long elementoId, String nombre, Boolean pideDetalle, List<RepuestoItem> repuestos,
                Integer vidaUtilMeses, Integer vidaUtilHoras, List<MedidaItem> medidas, String destino, Boolean pasoPropio,
                Long listaRepuestosId) {
            this(elementoId, nombre, pideDetalle, repuestos, vidaUtilMeses, vidaUtilHoras, medidas, destino, pasoPropio,
                    listaRepuestosId, null);
        }
        /** Sin lista de repuestos (clientes anteriores a las listas): no se cambia. */
        public Item(Long elementoId, String nombre, Boolean pideDetalle, List<RepuestoItem> repuestos,
                Integer vidaUtilMeses, Integer vidaUtilHoras, List<MedidaItem> medidas, String destino, Boolean pasoPropio) {
            this(elementoId, nombre, pideDetalle, repuestos, vidaUtilMeses, vidaUtilHoras, medidas, destino, pasoPropio, null, null);
        }

        /** Sin destino ni paso propio (clientes anteriores a V61): no se cambian. */
        public Item(Long elementoId, String nombre, Boolean pideDetalle, List<RepuestoItem> repuestos,
                Integer vidaUtilMeses, Integer vidaUtilHoras, List<MedidaItem> medidas) {
            this(elementoId, nombre, pideDetalle, repuestos, vidaUtilMeses, vidaUtilHoras, medidas, null, null, null, null);
        }

        /** Sin medidas (clientes anteriores a V59): las medidas no se tocan. */
        public Item(Long elementoId, String nombre, Boolean pideDetalle, List<RepuestoItem> repuestos,
                Integer vidaUtilMeses, Integer vidaUtilHoras) {
            this(elementoId, nombre, pideDetalle, repuestos, vidaUtilMeses, vidaUtilHoras, null, null, null, null, null);
        }

        /** Sin repuestos (clientes anteriores a la hoja de vida): los repuestos no se tocan. */
        public Item(Long elementoId, String nombre, Boolean pideDetalle) {
            this(elementoId, nombre, pideDetalle, null);
        }

        /** Sin vida útil del elemento (clientes anteriores a V58): queda sin fecha. */
        public Item(Long elementoId, String nombre, Boolean pideDetalle, List<RepuestoItem> repuestos) {
            this(elementoId, nombre, pideDetalle, repuestos, null, null, null, null, null, null, null);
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
            @Schema(description = "Solo OPCION: las opciones en su orden (al menos dos)") List<String> opciones,
            @Schema(description = "Grupo con que se muestra (V61); null o vacío = sin grupo. El mismo nombre puede ir en "
                    + "grupos distintos", example = "Antes de alinear") @Size(max = 60) String grupo
    ) {
        /** Sin grupo (clientes anteriores a V61). */
        public MedidaItem(Long id, String nombre, String tipo, String unidad, java.math.BigDecimal minimo,
                java.math.BigDecimal maximo, Boolean entero, List<String> opciones) {
            this(id, nombre, tipo, unidad, minimo, maximo, entero, opciones, null);
        }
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
