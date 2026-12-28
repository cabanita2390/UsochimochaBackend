package com.app.usochicamochabackend.substation.infrastructure.entity;

import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Lo que un supervisor pide publicar cuando el año ya está publicado (V76). Lleva el porqué del cambio; un
 * administrador la aprueba (publica el borrador) o la rechaza (el borrador queda para corregirlo).
 */
@Getter
@Setter
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_solicitud_publicacion")
public class SolicitudPublicacionEntity {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String APROBADA = "APROBADA";
    public static final String RECHAZADA = "RECHAZADA";
    public static final String RETIRADA = "RETIRADA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Integer anio;

    @ManyToOne
    @JoinColumn(name = "solicitada_por", nullable = false)
    private UserEntity solicitadaPor;

    @Column(name = "solicitada_en", nullable = false)
    private LocalDateTime solicitadaEn;

    @Column(nullable = false, length = 500)
    private String comentario;

    @Column(nullable = false)
    private Integer altas;

    @Column(nullable = false)
    private Integer bajas;

    @Column(nullable = false)
    private Integer semanas;

    @Column(nullable = false, length = 10)
    @Builder.Default
    private String estado = PENDIENTE;

    @Column(length = 500)
    private String respuesta;

    @ManyToOne
    @JoinColumn(name = "respondida_por")
    private UserEntity respondidaPor;

    @Column(name = "respondida_en")
    private LocalDateTime respondidaEn;

    @ManyToOne
    @JoinColumn(name = "publicacion_id")
    private PublicacionEntity publicacion;
}
