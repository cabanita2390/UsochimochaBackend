package com.app.usochicamochabackend.substation.infrastructure.entity;

import com.app.usochicamochabackend.common.text.ClaveNombre;
import jakarta.persistence.Column;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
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

import java.time.LocalDateTime;

/**
 * Un repuesto de un elemento dentro de su conjunto (V55): los botones que el operario ve en el paso
 * «Repuestos» al tocar esa parte. La vida útil (meses u horas) calcula el próximo cambio.
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_repuesto")
public class RepuestoEntity {

    public static final String UNIDAD_POR_DEFECTO = "unidad";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** De un elemento en un conjunto; null si es de una lista (V61). */
    @ManyToOne
    @JoinColumn(name = "conjunto_elemento_id")
    private ConjuntoElementoEntity conjuntoElemento;

    /** De una lista compartida por varios elementos (V61, D19); null si es de un elemento. */
    @ManyToOne
    @JoinColumn(name = "lista_id")
    private ListaRepuestosEntity lista;

    @Column(nullable = false, length = 200)
    private String nombre;

    /** Con qué se reconoce (V61, D26): «6311-ZZ» y «6311 zz» son el mismo. Ver ClaveNombre.sinSeparadores. */
    @Column(nullable = false, length = 200)
    private String clave;

    @Builder.Default
    @Column(nullable = false, length = 30)
    private String unidad = UNIDAD_POR_DEFECTO;

    @Column(name = "vida_util_meses")
    private Integer vidaUtilMeses;

    @Column(name = "vida_util_horas")
    private Integer vidaUtilHoras;

    /** Lo escribió un operario con «Otro»: falta que el administrador lo revise. */
    @Builder.Default
    @Column(nullable = false)
    private Boolean provisional = false;

    @Builder.Default
    @Column(nullable = false)
    private Integer orden = 0;

    @Builder.Default
    @Column(nullable = false)
    private Boolean status = true;

    @Builder.Default
    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn = LocalDateTime.now();

    /** La clave sigue siempre al nombre: nadie la escribe a mano. */
    @PrePersist
    @PreUpdate
    void calcularClave() {
        clave = ClaveNombre.sinSeparadores(nombre);
    }
}
