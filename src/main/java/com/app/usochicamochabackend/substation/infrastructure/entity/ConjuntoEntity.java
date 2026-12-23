package com.app.usochicamochabackend.substation.infrastructure.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** "Tipo de conjunto intervenido" */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_conjunto")
public class ConjuntoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String nombre;

    @ManyToOne
    @JoinColumn(name = "disciplina_id", nullable = false)
    private DisciplinaEntity disciplina;

    /** Código del ícono que muestra el móvil (ver ItemCatalogoRequest.ICONOS); null = genérico. */
    @Column(length = 30)
    private String icono;

    /**
     * Varios equipos por instalación (Motores, Gabinete de potencia): se cargan y el móvil pregunta
     * «¿Cuál?». false = uno por instalación, que se crea solo con la primera visita (V55).
     */
    @Builder.Default
    @Column(name = "varios_equipos", nullable = false)
    private Boolean variosEquipos = false;

    /** Sus equipos registran horas de funcionamiento (motores). */
    @Builder.Default
    @Column(name = "lleva_horas", nullable = false)
    private Boolean llevaHoras = false;

    /**
     * Par motor-bomba (V61, D24): se marca por línea y cada elemento va al motor, a la bomba o a los dos de esa
     * línea según su destino ({@link ConjuntoElementoEntity#getDestino()}).
     */
    @Builder.Default
    @Column(name = "es_par", nullable = false)
    private Boolean esPar = false;

    @Builder.Default
    private Boolean status = true;

    /**
     * Sube cada vez que se guardan sus datos, sus elementos o su estado (V56). La web manda la que vio:
     * si otra persona guardó mientras tanto, se avisa en vez de borrar lo suyo.
     */
    @Builder.Default
    @Column(nullable = false)
    private Integer version = 0;

    /**
     * Tipo de los equipos que nacen con la primera visita (V74): así el equipo creado sin señal ya tiene sus piezas.
     * null = nacen sin tipo (solo los elementos propios del conjunto).
     */
    @ManyToOne
    @JoinColumn(name = "tipo_equipo_id")
    @lombok.ToString.Exclude
    @lombok.EqualsAndHashCode.Exclude
    private TipoEquipoEntity tipoEquipo;

    /**
     * Solo en un conjunto por par: el tipo de la bomba de la línea que nace con la primera visita ({@link #tipoEquipo}
     * es entonces el del motor). null = la bomba nace sin tipo.
     */
    @ManyToOne
    @JoinColumn(name = "tipo_equipo_bomba_id")
    @lombok.ToString.Exclude
    @lombok.EqualsAndHashCode.Exclude
    private TipoEquipoEntity tipoEquipoBomba;

    /** El tipo con el que nace un equipo de ese papel en la primera visita (rol null = fuera del par), solo si está activo. */
    public TipoEquipoEntity tipoPorDefecto(String rolPar) {
        TipoEquipoEntity t = EquipoEntity.ROL_BOMBA.equals(rolPar) ? tipoEquipoBomba : tipoEquipo;
        return t != null && Boolean.TRUE.equals(t.getStatus()) ? t : null;
    }
}
