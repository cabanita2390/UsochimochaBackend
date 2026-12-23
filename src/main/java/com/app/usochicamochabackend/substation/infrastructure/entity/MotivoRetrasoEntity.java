package com.app.usochicamochabackend.substation.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Un motivo de la lista «¿Por qué no se hizo a tiempo?» (V60). El móvil la ofrece cuando la visita queda
 * enlazada a una cita vencida; «Otro motivo» no está aquí: es el texto libre de la visita.
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_motivo_retraso")
public class MotivoRetrasoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Builder.Default
    @Column(nullable = false)
    private Integer orden = 0;

    /** false = quitado de la lista (nunca se borra: las visitas que lo usaron lo siguen nombrando). */
    @Builder.Default
    @Column(nullable = false)
    private Boolean status = true;

    @Builder.Default
    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn = LocalDateTime.now();
}
