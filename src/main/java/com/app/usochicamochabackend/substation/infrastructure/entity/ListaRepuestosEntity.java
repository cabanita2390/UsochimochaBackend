package com.app.usochicamochabackend.substation.infrastructure.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDateTime;

/**
 * Una lista de repuestos con nombre («Rodamientos»), compartida por varios elementos (V61, D19): «Rodamientos del
 * motor» y «Rodamientos de la bomba» usan la misma, y una referencia escrita en uno sirve para todos.
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_lista_repuestos")
public class ListaRepuestosEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "disciplina_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private DisciplinaEntity disciplina;

    /**
     * La lista de un componente de tipo de equipo (V74): sirve en todas sus disciplinas, así que no tiene disciplina
     * y no sale en la pestaña Repuestos (se edita en el tipo). null = lista de una disciplina.
     */
    @OneToOne
    @JoinColumn(name = "tipo_componente_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private TipoEquipoComponenteEntity tipoComponente;

    /** ¿Es la lista de un componente de tipo (V74) y no de una disciplina? */
    public boolean esDeComponente() {
        return tipoComponente != null;
    }

    @Column(nullable = false, length = 120)
    private String nombre;

    /** false = quitada (nunca se borra: los repuestos de las visitas la siguen nombrando). */
    @Builder.Default
    @Column(nullable = false)
    private Boolean status = true;

    @Builder.Default
    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn = LocalDateTime.now();
}
