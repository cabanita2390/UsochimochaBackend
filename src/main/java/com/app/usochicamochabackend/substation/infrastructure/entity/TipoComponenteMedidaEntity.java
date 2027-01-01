package com.app.usochicamochabackend.substation.infrastructure.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;

/**
 * Lo que se mide en un componente de tipo de equipo, en una disciplina (V74). Es el original: se copia como
 * {@link MedidaEntity} a cada elemento proyectado en los conjuntos de esa disciplina (por grupo y nombre), y la visita
 * guarda el valor contra esa copia como siempre.
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_tipo_componente_medida")
public class TipoComponenteMedidaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "componente_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private TipoEquipoComponenteEntity componente;

    @ManyToOne
    @JoinColumn(name = "disciplina_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private DisciplinaEntity disciplina;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(length = 60)
    private String grupo;

    /** NUMERO, SI_NO u OPCION. */
    @Column(nullable = false, length = 10)
    private String tipo;

    @Column(length = 30)
    private String unidad;

    @Column(precision = 12, scale = 3)
    private BigDecimal minimo;

    @Column(precision = 12, scale = 3)
    private BigDecimal maximo;

    @Builder.Default
    @Column(nullable = false)
    private Boolean entero = false;

    /** Solo OPCION: las opciones en su orden, separadas por «|» (como {@link MedidaEntity}). */
    @Column(length = 500)
    private String opciones;

    @Builder.Default
    @Column(nullable = false)
    private Integer orden = 0;

    @Builder.Default
    @Column(nullable = false)
    private Boolean status = true;
}
