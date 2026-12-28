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
import lombok.ToString;
import lombok.NoArgsConstructor;

/**
 * Un elemento dentro de un conjunto (V54): el conjunto es la caja y estos son su contenido. El
 * nombre del elemento ({@link ElementoEntity}) se reutiliza entre conjuntos.
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_conjunto_elemento")
public class ConjuntoElementoEntity {

    /** A qué equipo del par va el elemento (V61, D24). */
    public static final String DESTINO_MOTOR = "MOTOR";
    public static final String DESTINO_BOMBA = "BOMBA";
    public static final String DESTINO_AMBOS = "AMBOS";
    public static final java.util.List<String> DESTINOS = java.util.List.of(DESTINO_MOTOR, DESTINO_BOMBA, DESTINO_AMBOS);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "conjunto_id", nullable = false)
    private ConjuntoEntity conjunto;

    @ManyToOne
    @JoinColumn(name = "elemento_id", nullable = false)
    private ElementoEntity elemento;

    /** Al marcarlo el operario escribe algo (ej. "Estado físico": cómo se encuentra). */
    @Builder.Default
    @Column(name = "pide_detalle", nullable = false)
    private Boolean pideDetalle = false;

    @Builder.Default
    @Column(nullable = false)
    private Integer orden = 0;

    /** «Cambio total» se vuelve a cambiar cada tantos meses (V58); null si no aplica. */
    @Column(name = "vida_util_meses")
    private Integer vidaUtilMeses;

    /** «Cambio total» se vuelve a cambiar cada tantas horas (V58); null si no aplica. */
    @Column(name = "vida_util_horas")
    private Integer vidaUtilHoras;

    /** Solo en un conjunto de par (V61, D24): MOTOR, BOMBA o AMBOS; null = a los dos. */
    @Column(length = 10)
    private String destino;

    /** El móvil lo pregunta en un paso propio («¿Se hizo alineación láser?») y no en «¿Qué se intervino?» (V61, P1). */
    @Builder.Default
    @Column(name = "paso_propio", nullable = false)
    private Boolean pasoPropio = false;

    /**
     * Solo en un conjunto de par con destino AMBOS (V73): es una sola pieza del par (el acoplamiento), así que el
     * celular no pregunta «¿En cuál?» para sus repuestos.
     */
    @Builder.Default
    @Column(name = "pieza_unica", nullable = false)
    private Boolean piezaUnica = false;

    /** Sus repuestos salen de esta lista compartida (V61, D19); null = los suyos propios. */
    @ManyToOne
    @JoinColumn(name = "lista_repuestos_id")
    private ListaRepuestosEntity listaRepuestos;

    /**
     * Fila proyectada de un componente del tipo de equipo (V74): la ven solo los equipos de ese tipo y se edita en el
     * tipo, nunca en el conjunto. null = elemento propio del conjunto (lo de siempre).
     */
    @ManyToOne
    @JoinColumn(name = "tipo_equipo_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private TipoEquipoEntity tipoEquipo;

    /** Pieza solo de este equipo (V78): la ve únicamente él y se edita en su página. null = del conjunto o de un tipo. */
    @ManyToOne
    @JoinColumn(name = "equipo_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private EquipoEntity equipo;

    /** El componente que proyecta esta fila (V74); null en los elementos propios. */
    @ManyToOne
    @JoinColumn(name = "tipo_componente_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private TipoEquipoComponenteEntity tipoComponente;

    /** Lo agregó un operario con "Otro" desde el móvil; el administrador lo revisa. */
    @Builder.Default
    @Column(nullable = false)
    private Boolean provisional = false;

    /** false = se quitó del conjunto (nunca se borra: las visitas viejas lo siguen usando). */
    @Builder.Default
    @Column(nullable = false)
    private Boolean status = true;

    /** ¿Es un elemento propio del conjunto (no viene de un tipo de equipo ni es la pieza de un solo equipo)? */
    public boolean esPropio() {
        return tipoEquipo == null && equipo == null;
    }

    /** ¿Viene de ese tipo de equipo? */
    public boolean esDelTipo(Long tipoId) {
        return tipoId != null && tipoEquipo != null && tipoId.equals(tipoEquipo.getId());
    }

    /** ¿Es una pieza solo de ese equipo (V78)? */
    public boolean esSoloDe(Long equipoId) {
        return equipoId != null && equipo != null && equipoId.equals(equipo.getId());
    }
}
