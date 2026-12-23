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
}
