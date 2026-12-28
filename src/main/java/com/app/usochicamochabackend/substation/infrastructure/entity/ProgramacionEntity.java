package com.app.usochicamochabackend.substation.infrastructure.entity;

import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_programacion")
public class ProgramacionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Integer anio;

    /** 1..12; null = cita sin mes (V62): se hace cuando se pueda dentro del año, con plazo hasta el 31/12. */
    private Integer mes;

    @ManyToOne
    @JoinColumn(name = "estacion_id", nullable = false)
    private EstacionEntity estacion;

    @ManyToOne
    @JoinColumn(name = "actividad_id", nullable = false)
    private ActividadEntity actividad;

    @Builder.Default
    private Boolean status = true;

    /** BORRADOR / PUBLICADA / RETIRADA (CHECK en BD). Solo las PUBLICADA llegan al móvil. */
    @Column(nullable = false, length = 12)
    @Builder.Default
    private String estado = PUBLICADA;

    /** Sobre una PUBLICADA: "se quitará al publicar". El móvil la sigue viendo hasta publicar. */
    @Column(name = "pendiente_retiro", nullable = false)
    @Builder.Default
    private Boolean pendienteRetiro = false;

    @ManyToOne
    @JoinColumn(name = "publicada_en_id")
    private PublicacionEntity publicadaEn;

    @ManyToOne
    @JoinColumn(name = "retirada_en_id")
    private PublicacionEntity retiradaEn;

    @ManyToOne
    @JoinColumn(name = "creada_por")
    private UserEntity creadaPor;

    /** Semana del mes en que se hace, 1..4 (V76); null = sin semana. Solo organiza: el plazo y el avance son del mes. */
    private Integer semana;

    /** Sobre una PUBLICADA con {@link #cambioSemana}: la semana que tendrá al publicar (null = quedará sin semana). */
    @Column(name = "semana_nueva")
    private Integer semanaNueva;

    /** Hay un cambio de semana sin publicar; el móvil sigue viendo {@link #semana}. */
    @Column(name = "cambio_semana", nullable = false)
    @Builder.Default
    private Boolean cambioSemana = false;

    /** Deja la semana como está publicada. */
    public void olvidarCambioDeSemana() {
        semanaNueva = null;
        cambioSemana = false;
    }

    public static final String BORRADOR = "BORRADOR";
    public static final String PUBLICADA = "PUBLICADA";
    public static final String RETIRADA = "RETIRADA";
}
