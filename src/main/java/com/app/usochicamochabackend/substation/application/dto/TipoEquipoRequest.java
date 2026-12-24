package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Una clase de máquina (V61): «Bomba de eje horizontal», «Motor WEG 150 HP». Desde V74 es la plantilla de sus equipos:
 * cada componente dice en qué disciplinas aparece, cada cuánto se cambia entero, sus repuestos y lo que se mide, y el
 * servidor lo pone en los conjuntos donde hay equipos de ese tipo. Las listas reemplazan las anteriores: lo que no
 * venga se quita (no se borra).
 */
public record TipoEquipoRequest(
        @Schema(example = "Bomba de eje horizontal") @NotBlank @Size(max = 120) String nombre,
        @Schema(description = "Componentes, en orden; null = no se cambian (solo al editar)") @Valid List<Componente> componentes,
        @Schema(description = "Mantenimiento preventivo necesario, en orden; null = no se cambia (solo al editar)")
        @Valid List<Preventivo> preventivo,
        @Schema(description = "V74: en un conjunto por par, MOTOR o BOMBA dice a qué equipo de la línea van sus "
                + "componentes; VALVULA o vacío fuera del par. null = no se cambia", example = "BOMBA") String rol,
        @Schema(description = "V74: la versión que se vio al abrir (al editar); si otra persona guardó después, 409. "
                + "null = no se revisa (clientes anteriores)", example = "3") Integer version
) {
    /** Sin rol ni versión (clientes anteriores a V74). */
    public TipoEquipoRequest(String nombre, List<Componente> componentes, List<Preventivo> preventivo) {
        this(nombre, componentes, preventivo, null, null);
    }

    public record Componente(
            @Schema(description = "Uno existente; null para uno nuevo", example = "3") Long id,
            @Schema(example = "B-01") @Size(max = 40) String codigo,
            @Schema(description = "Nombre del componente. Si aparece en alguna disciplina es el nombre del elemento en la "
                    + "visita (hasta 200 letras)", example = "Rodamientos") @NotBlank @Size(max = 300) String descripcion,
            @Schema(description = "Texto, como en el papel", example = "1") @Size(max = 40) String cantidad,
            @Schema(description = "V74: códigos de las disciplinas donde aparece (las casillas). Vacía = solo en el F18; "
                    + "null = no se cambian", example = "[\"ELECTRICO\", \"ELECTROMECANICO\"]") List<String> disciplinas,
            @Schema(description = "V74: al marcarlo se escribe cómo se encuentra. null = no se cambia") Boolean pideDetalle,
            @Schema(description = "V74: se pregunta en su propio paso (alineación láser). null = no se cambia") Boolean pasoPropio,
            @Schema(description = "V74: «Cambio total» cada cuántos meses. Solo se toma si viene repuestos") Integer vidaUtilMeses,
            @Schema(description = "V74: «Cambio total» cada cuántas horas. Solo se toma si viene repuestos") Integer vidaUtilHoras,
            @Schema(description = "V74: sus repuestos (referencias), en orden; sirven en todas sus disciplinas. null = no "
                    + "se cambian; vacía = se quitan") @Valid List<ConjuntoElementosRequest.RepuestoItem> repuestos,
            @Schema(description = "V74: lo que se mide, cada una con su disciplina. null = no se cambia; vacía = se quitan")
            @Valid List<Medida> medidas,
            @Schema(description = "V75: sale en «Componentes» del F18; false = solo se pregunta en la visita (necesita alguna "
                    + "disciplina). null = no se cambia") Boolean saleEnF18
    ) {
        /** Sin «Sale en el F18» (clientes anteriores a V75): no se cambia. */
        public Componente(Long id, String codigo, String descripcion, String cantidad, List<String> disciplinas,
                Boolean pideDetalle, Boolean pasoPropio, Integer vidaUtilMeses, Integer vidaUtilHoras,
                List<ConjuntoElementosRequest.RepuestoItem> repuestos, List<Medida> medidas) {
            this(id, codigo, descripcion, cantidad, disciplinas, pideDetalle, pasoPropio, vidaUtilMeses, vidaUtilHoras,
                    repuestos, medidas, null);
        }

        /** Solo la ficha del F18 (clientes anteriores a V74): lo demás no se cambia. */
        public Componente(Long id, String codigo, String descripcion, String cantidad) {
            this(id, codigo, descripcion, cantidad, null, null, null, null, null, null, null);
        }
    }

    /** Una medida de un componente en una disciplina (V74). */
    public record Medida(
            @Schema(example = "ELECTROMECANICO") @NotBlank String disciplina,
            @Schema(example = "Temperatura") @Size(max = 120) String nombre,
            @Schema(description = "NUMERO, SI_NO u OPCION", example = "NUMERO") String tipo,
            @Size(max = 30) String unidad,
            java.math.BigDecimal minimo,
            java.math.BigDecimal maximo,
            Boolean entero,
            List<String> opciones,
            @Size(max = 60) String grupo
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
