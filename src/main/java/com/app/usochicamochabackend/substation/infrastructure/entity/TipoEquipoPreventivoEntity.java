package com.app.usochicamochabackend.substation.infrastructure.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * Una fila de «Mantenimiento preventivo necesario» del F18 para un tipo de equipo. Con repuesto, la periodicidad
 * sale de su vida útil («Cada 300 horas»): la ficha y el próximo cambio nunca se contradicen.
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_tipo_equipo_preventivo")
public class TipoEquipoPreventivoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "tipo_equipo_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private TipoEquipoEntity tipoEquipo;

    @Column(nullable = false, length = 300)
    private String actividad;

    /** Texto libre («Cada 6 meses»); null si se toma del repuesto. */
    @Column(length = 80)
    private String periodicidad;

    @Column(length = 300)
    private String materiales;

    /** El repuesto cuya vida útil da la periodicidad; null = la escrita. */
    @ManyToOne
    @JoinColumn(name = "repuesto_id")
    private RepuestoEntity repuesto;

    @Builder.Default
    @Column(nullable = false)
    private Integer orden = 0;

    @Builder.Default
    @Column(nullable = false)
    private Boolean status = true;
}
