package com.app.usochicamochabackend.substation.infrastructure.entity;

import jakarta.persistence.*;
import lombok.*;

/** Un cambio del cronograma, copiado de una publicación o de una solicitud (V79). Solo se escribe: es historial. */
@Getter
@Setter
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_cronograma_cambio")
public class CronogramaCambioEntity {

    public static final String ALTA = "ALTA";
    public static final String BAJA = "BAJA";
    public static final String SEMANA = "SEMANA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** De una de las dos: publicación o solicitud. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "publicacion_id")
    private PublicacionEntity publicacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "solicitud_id")
    private SolicitudPublicacionEntity solicitud;

    @Column(nullable = false, length = 10)
    private String tipo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "estacion_id", nullable = false)
    private EstacionEntity estacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actividad_id", nullable = false)
    private ActividadEntity actividad;

    /** null = cita sin mes. */
    private Integer mes;

    @Column(name = "semana_antes")
    private Integer semanaAntes;

    private Integer semana;

    /** El cambio que la cita tiene en el borrador, antes de aplicarlo. */
    public static CronogramaCambioEntity de(ProgramacionEntity c, String tipo) {
        return builder().tipo(tipo).estacion(c.getEstacion()).actividad(c.getActividad()).mes(c.getMes())
                .semanaAntes(ALTA.equals(tipo) ? null : c.getSemana())
                .semana(ALTA.equals(tipo) ? c.getSemana() : SEMANA.equals(tipo) ? c.getSemanaNueva() : null)
                .build();
    }
}
