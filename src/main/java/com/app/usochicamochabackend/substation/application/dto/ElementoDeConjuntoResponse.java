package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Un elemento dentro de un conjunto, en el orden en que se muestra. */
public record ElementoDeConjuntoResponse(
        @Schema(description = "ID del elemento (el nombre que se reutiliza entre conjuntos)", example = "4") Long id,
        @Schema(example = "Estado físico") String nombre,
        @Schema(description = "Al marcarlo se escribe cómo se encuentra") Boolean pideDetalle,
        @Schema(description = "Lo agregó un operario con \"Otro\": falta revisarlo") Boolean provisional,
        @Schema(description = "Repuestos de este elemento en este conjunto, en orden (V55)") List<RepuestoResponse> repuestos,
        @Schema(description = "«Cambio total»: cada cuántos meses se cambia el elemento entero; null si no aplica (V58)", example = "24")
        Integer vidaUtilMeses,
        @Schema(description = "«Cambio total»: cada cuántas horas; null si no aplica (V58)") Integer vidaUtilHoras,
        @Schema(description = "Lo que se mide al marcarlo (D13), en orden; vacío si nada") List<MedidaResponse> medidas,
        @Schema(description = "Conjunto por par (V61): MOTOR, BOMBA o AMBOS; null = los dos", example = "BOMBA") String destino,
        @Schema(description = "El móvil lo pregunta en su propio paso (V61)") Boolean pasoPropio,
        @Schema(description = "Lista de repuestos compartida que usa (V61); null = los suyos. repuestos ya trae los de la lista",
                example = "4") Long listaRepuestosId,
        @Schema(example = "Rodamientos de bombas") String listaRepuestosNombre,
        @Schema(description = "Conjunto por par, destino AMBOS (V73): una sola pieza para el motor y la bomba (el "
                + "acoplamiento); el móvil no pregunta en cuál va el repuesto") Boolean piezaUnica,
        @Schema(description = "V74: viene del componente de este tipo de equipo y solo lo ven los equipos de ese tipo; "
                + "null = elemento propio del conjunto (lo ven todos)", example = "3") Long tipoEquipoId,
        @Schema(description = "V74: el componente del tipo (para las excepciones del equipo, componentesQuitados)")
        Long tipoComponenteId,
        @Schema(description = "V78: pieza solo de este equipo; ningún otro la ve. null = del conjunto o de un tipo",
                example = "31") Long equipoId
) {
    /** ¿Es propio del conjunto: ni de un tipo (V74) ni de un solo equipo (V78)? */
    public boolean delConjunto() {
        return tipoEquipoId == null && equipoId == null;
    }

    /** Sin equipo dueño (anterior a V78). */
    public ElementoDeConjuntoResponse(Long id, String nombre, Boolean pideDetalle, Boolean provisional,
            List<RepuestoResponse> repuestos, Integer vidaUtilMeses, Integer vidaUtilHoras, List<MedidaResponse> medidas,
            String destino, Boolean pasoPropio, Long listaRepuestosId, String listaRepuestosNombre, Boolean piezaUnica,
            Long tipoEquipoId, Long tipoComponenteId) {
        this(id, nombre, pideDetalle, provisional, repuestos, vidaUtilMeses, vidaUtilHoras, medidas, destino, pasoPropio,
                listaRepuestosId, listaRepuestosNombre, piezaUnica, tipoEquipoId, tipoComponenteId, null);
    }

    /** Sin tipo de equipo (anterior a V74): un elemento propio del conjunto. */
    public ElementoDeConjuntoResponse(Long id, String nombre, Boolean pideDetalle, Boolean provisional,
            List<RepuestoResponse> repuestos, Integer vidaUtilMeses, Integer vidaUtilHoras, List<MedidaResponse> medidas,
            String destino, Boolean pasoPropio, Long listaRepuestosId, String listaRepuestosNombre, Boolean piezaUnica) {
        this(id, nombre, pideDetalle, provisional, repuestos, vidaUtilMeses, vidaUtilHoras, medidas, destino, pasoPropio,
                listaRepuestosId, listaRepuestosNombre, piezaUnica, null, null);
    }
    /** Sin pieza única (anterior a V73). */
    public ElementoDeConjuntoResponse(Long id, String nombre, Boolean pideDetalle, Boolean provisional,
            List<RepuestoResponse> repuestos, Integer vidaUtilMeses, Integer vidaUtilHoras, List<MedidaResponse> medidas,
            String destino, Boolean pasoPropio, Long listaRepuestosId, String listaRepuestosNombre) {
        this(id, nombre, pideDetalle, provisional, repuestos, vidaUtilMeses, vidaUtilHoras, medidas, destino, pasoPropio,
                listaRepuestosId, listaRepuestosNombre, false);
    }

    /** Sin destino ni paso propio (anterior a V61). */
    public ElementoDeConjuntoResponse(Long id, String nombre, Boolean pideDetalle, Boolean provisional,
            List<RepuestoResponse> repuestos, Integer vidaUtilMeses, Integer vidaUtilHoras, List<MedidaResponse> medidas) {
        this(id, nombre, pideDetalle, provisional, repuestos, vidaUtilMeses, vidaUtilHoras, medidas, null, false, null, null);
    }

    /** Sin repuestos (clientes anteriores a la hoja de vida). */
    public ElementoDeConjuntoResponse(Long id, String nombre, Boolean pideDetalle, Boolean provisional) {
        this(id, nombre, pideDetalle, provisional, List.of());
    }

    /** Sin vida útil del elemento (anterior a V58). */
    public ElementoDeConjuntoResponse(Long id, String nombre, Boolean pideDetalle, Boolean provisional,
            List<RepuestoResponse> repuestos) {
        this(id, nombre, pideDetalle, provisional, repuestos, null, null, List.of());
    }
    /** Sin medidas (anterior a V59). */
    public ElementoDeConjuntoResponse(Long id, String nombre, Boolean pideDetalle, Boolean provisional,
            List<RepuestoResponse> repuestos, Integer vidaUtilMeses, Integer vidaUtilHoras) {
        this(id, nombre, pideDetalle, provisional, repuestos, vidaUtilMeses, vidaUtilHoras, List.of());
    }

    public static ElementoDeConjuntoResponse fromEntity(ConjuntoElementoEntity ce) {
        return fromEntity(ce, List.of());
    }

    public static ElementoDeConjuntoResponse fromEntity(ConjuntoElementoEntity ce, List<RepuestoResponse> repuestos) {
        return fromEntity(ce, repuestos, List.of());
    }
    public static ElementoDeConjuntoResponse fromEntity(ConjuntoElementoEntity ce, List<RepuestoResponse> repuestos,
            List<MedidaResponse> medidas) {
        return new ElementoDeConjuntoResponse(ce.getElemento().getId(), ce.getElemento().getNombre(),
                ce.getPideDetalle(), ce.getProvisional(), repuestos, ce.getVidaUtilMeses(), ce.getVidaUtilHoras(), medidas,
                ce.getDestino(), Boolean.TRUE.equals(ce.getPasoPropio()),
                ce.getListaRepuestos() != null ? ce.getListaRepuestos().getId() : null,
                ce.getListaRepuestos() != null ? ce.getListaRepuestos().getNombre() : null,
                Boolean.TRUE.equals(ce.getPiezaUnica()),
                ce.getTipoEquipo() != null ? ce.getTipoEquipo().getId() : null,
                ce.getTipoComponente() != null ? ce.getTipoComponente().getId() : null,
                ce.getEquipo() != null ? ce.getEquipo().getId() : null);
    }
}
