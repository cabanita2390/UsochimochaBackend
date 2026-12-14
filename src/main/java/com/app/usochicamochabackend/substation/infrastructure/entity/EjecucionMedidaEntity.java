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
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * Un valor medido en una visita (V59, D13), colgado del elemento marcado: así queda por visita × equipo ×
 * elemento. Guarda el nombre y la unidad como estaban, para que el historial se lea igual si se renombran.
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_ejecucion_medida")
public class EjecucionMedidaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "ejecucion_elemento_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private EjecucionElementoEntity ejecucionElemento;

    @ManyToOne
    @JoinColumn(name = "medida_id", nullable = false)
    private MedidaEntity medida;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(length = 30)
    private String unidad;

    /** El grupo de la medida tal como estaba (V61, D27); null = sin grupo. */
    @Column(length = 60)
    private String grupo;

    /** Normalizado: número con punto («12.5»), SI / NO, o el texto exacto de la opción. */
    @Column(nullable = false, length = 120)
    private String valor;
}
