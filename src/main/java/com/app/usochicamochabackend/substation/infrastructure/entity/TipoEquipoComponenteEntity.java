package com.app.usochicamochabackend.substation.infrastructure.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

/** Un componente de un tipo de equipo: una fila de «Componentes» del F18 (código, descripción, cantidad). */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_tipo_equipo_componente")
public class TipoEquipoComponenteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "tipo_equipo_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private TipoEquipoEntity tipoEquipo;

    @Column(length = 40)
    private String codigo;

    @Column(nullable = false, length = 300)
    private String descripcion;

    /** Texto, como en el papel («1», «2 juegos»). */
    @Column(length = 40)
    private String cantidad;

    @Builder.Default
    @Column(nullable = false)
    private Integer orden = 0;

    @Builder.Default
    @Column(nullable = false)
    private Boolean status = true;
}
