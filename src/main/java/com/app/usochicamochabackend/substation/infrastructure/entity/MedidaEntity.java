package com.app.usochicamochabackend.substation.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

/**
 * Algo que se mide al marcar un elemento de un conjunto (V59, D13): «Desalineación horizontal inicial»
 * (mm, de −10 a 10) en «Alineación láser», «Pata coja» (Sí / No), «Resultado» (una de tres opciones).
 * Se define en Configuración; ningún control está escrito en el código.
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_medida")
public class MedidaEntity {

    public static final String NUMERO = "NUMERO";
    public static final String SI_NO = "SI_NO";
    public static final String OPCION = "OPCION";
    public static final List<String> TIPOS = List.of(NUMERO, SI_NO, OPCION);
    /** Separador de {@link #opciones} en la base. */
    public static final String SEPARADOR = "|";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "conjunto_elemento_id", nullable = false)
    private ConjuntoElementoEntity conjuntoElemento;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(nullable = false, length = 10)
    private String tipo;

    /** Grupo con que se muestra («Antes de alinear»); null = sin grupo (V61, D27). */
    @Column(length = 60)
    private String grupo;

    /** Solo NUMERO: «mm», «cm»; null = sin unidad (anillos). */
    @Column(length = 30)
    private String unidad;

    /** Solo NUMERO; null = sin tope. */
    @Column(precision = 12, scale = 3)
    private BigDecimal minimo;

    @Column(precision = 12, scale = 3)
    private BigDecimal maximo;

    /** Solo NUMERO: no admite decimales (anillos). */
    @Builder.Default
    @Column(nullable = false)
    private Boolean entero = false;

    /** Solo OPCION: las opciones en su orden, separadas por {@link #SEPARADOR}. */
    @Column(length = 500)
    private String opciones;

    @Builder.Default
    @Column(nullable = false)
    private Integer orden = 0;

    /** false = quitada (nunca se borra: las visitas la siguen mostrando). */
    @Builder.Default
    @Column(nullable = false)
    private Boolean status = true;

    /** Las opciones de una OPCION, en su orden; vacío en los demás tipos. */
    public List<String> listaOpciones() {
        return opciones == null || opciones.isBlank() ? List.of()
                : Arrays.stream(opciones.split("\\" + SEPARADOR)).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }
}
