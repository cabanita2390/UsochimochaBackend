package com.app.usochicamochabackend.substation.infrastructure.entity;

import jakarta.persistence.*;
import lombok.*;

/** Una cita que cambió de semana en una publicación (V76): con esto se puede deshacer. */
@Getter
@Setter
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_publicacion_semana")
public class PublicacionSemanaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "publicacion_id", nullable = false)
    private PublicacionEntity publicacion;

    @ManyToOne
    @JoinColumn(name = "programacion_id", nullable = false)
    private ProgramacionEntity programacion;

    @Column(name = "semana_antes")
    private Integer semanaAntes;

    @Column(name = "semana_despues")
    private Integer semanaDespues;
}
