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

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Un repuesto cambiado en una visita (V55). El nombre y el próximo cambio se guardan como quedaron:
 * si después se renombra el repuesto o cambia su vida útil, el historial no se reescribe.
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_ejecucion_repuesto")
public class EjecucionRepuestoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "ejecucion_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private EjecucionEntity ejecucion;

    /** null si el conjunto no tiene equipos cargados en esa instalación. */
    @ManyToOne
    @JoinColumn(name = "equipo_id")
    private EquipoEntity equipo;

    @ManyToOne
    @JoinColumn(name = "conjunto_id")
    private ConjuntoEntity conjunto;

    @ManyToOne
    @JoinColumn(name = "elemento_id", nullable = false)
    private ElementoEntity elemento;

    /** «Se cambió completo»: el repuesto es el elemento mismo. */
    @Builder.Default
    @Column(name = "elemento_completo", nullable = false)
    private Boolean elementoCompleto = false;

    @ManyToOne
    @JoinColumn(name = "repuesto_id")
    private RepuestoEntity repuesto;

    @Column(name = "repuesto_nombre", nullable = false, length = 200)
    private String repuestoNombre;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal cantidad;

    @Builder.Default
    @Column(nullable = false, length = 30)
    private String unidad = RepuestoEntity.UNIDAD_POR_DEFECTO;

    @Column(name = "proximo_cambio_fecha")
    private LocalDate proximoCambioFecha;

    @Column(name = "proximo_cambio_horas")
    private Integer proximoCambioHoras;
}
