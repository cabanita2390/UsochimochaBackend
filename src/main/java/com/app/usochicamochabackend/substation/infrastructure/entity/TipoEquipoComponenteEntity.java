package com.app.usochicamochabackend.substation.infrastructure.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * Un componente de un tipo de equipo: una fila de «Componentes» del F18 (código, descripción, cantidad). Desde V78 puede
 * ser de un solo equipo («+ Pieza solo de este equipo») en vez de un tipo: exactamente uno de los dos.
 */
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
    @JoinColumn(name = "tipo_equipo_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private TipoEquipoEntity tipoEquipo;

    /** El único equipo que la tiene (V78); null = es de un tipo. */
    @ManyToOne
    @JoinColumn(name = "equipo_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private EquipoEntity equipo;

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

    // ---- Plantilla (V74) ----------------------------------------------------------------------------------

    /**
     * Disciplinas donde aparece (las casillas): al visitar un equipo de este tipo en una de ellas, el componente es un
     * elemento más de su conjunto. Vacío = solo sale en el F18.
     */
    @ManyToMany
    @JoinTable(name = "mant_tipo_componente_disciplina",
            joinColumns = @JoinColumn(name = "componente_id"),
            inverseJoinColumns = @JoinColumn(name = "disciplina_id"))
    @Builder.Default
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private java.util.Set<DisciplinaEntity> disciplinas = new java.util.HashSet<>();

    /** Al marcarlo el operario escribe cómo se encuentra. */
    @Builder.Default
    @Column(name = "pide_detalle", nullable = false)
    private Boolean pideDetalle = false;

    /** Se pregunta en su propio paso (alineación láser). */
    @Builder.Default
    @Column(name = "paso_propio", nullable = false)
    private Boolean pasoPropio = false;

    /**
     * V75: sale en «Componentes» del F18. false = solo se pregunta en la visita: «Válvulas mariposa» es la válvula entera
     * (D14) y no una pieza suya, así que el papel no la trae.
     */
    @Builder.Default
    @Column(name = "sale_en_f18", nullable = false)
    private Boolean saleEnF18 = true;

    /** «Cambio total»: cada cuántos meses se cambia el componente entero; null si no aplica. */
    @Column(name = "vida_util_meses")
    private Integer vidaUtilMeses;

    /** «Cambio total»: cada cuántas horas; null si no aplica. */
    @Column(name = "vida_util_horas")
    private Integer vidaUtilHoras;

    /** Sus repuestos (referencias): una lista propia que sirve en todas sus disciplinas; null = aún sin repuestos. */
    @ManyToOne
    @JoinColumn(name = "lista_repuestos_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private ListaRepuestosEntity listaRepuestos;

    /** Lo que se mide, por disciplina (también lo quitado). */
    @OneToMany(mappedBy = "componente", cascade = CascadeType.ALL)
    @OrderBy("orden, id")
    @Builder.Default
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private java.util.List<TipoComponenteMedidaEntity> medidas = new java.util.ArrayList<>();

    /** ¿Aparece en esa disciplina? */
    public boolean apareceEn(Long disciplinaId) {
        return disciplinas.stream().anyMatch(d -> d.getId().equals(disciplinaId));
    }
}
