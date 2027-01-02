package com.app.usochicamochabackend.substation.infrastructure.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * Un equipo físico de una instalación (V55): «Motor eléctrico 3» de Ayalas. Es único en su estación
 * aunque otra estación tenga uno con el mismo nombre, y puede verse en varias disciplinas (un motor
 * es el mismo en Eléctrico y en Electromecánico).
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_equipo")
public class EquipoEntity {

    public static final String ORIGEN_SCRIPT = "SCRIPT";
    public static final String ORIGEN_ADMIN = "ADMIN";
    public static final String ORIGEN_PRIMERA_VISITA = "PRIMERA_VISITA";

    /** Papel en el par motor-bomba de su línea (V61). */
    public static final String ROL_MOTOR = "MOTOR";
    public static final String ROL_BOMBA = "BOMBA";
    public static final String ROL_VALVULA = "VALVULA";
    public static final java.util.List<String> ROLES_PAR = java.util.List.of(ROL_MOTOR, ROL_BOMBA, ROL_VALVULA);

    /** Motor o bomba: uno de cada uno por línea. Las válvulas de la línea no son del par (V68). */
    public boolean esDelPar() {
        return ROL_MOTOR.equals(rolPar) || ROL_BOMBA.equals(rolPar);
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "estacion_id", nullable = false)
    private EstacionEntity estacion;

    /** Conjunto de origen: donde se creó. Para saber dónde aparece, {@link #conjuntos}. */
    @ManyToOne
    @JoinColumn(name = "conjunto_id", nullable = false)
    private ConjuntoEntity conjunto;

    /**
     * Conjuntos donde aparece (V59, D10): el de origen y, si lo comparten, los de otras disciplinas. El Motor 1
     * está en «Motores» (Eléctrico) y en «Motor» (Electromecánico); cada conjunto trae sus propios elementos.
     */
    @ManyToMany
    @JoinTable(name = "mant_equipo_conjunto",
            joinColumns = @JoinColumn(name = "equipo_id"),
            inverseJoinColumns = @JoinColumn(name = "conjunto_id"))
    @Builder.Default
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<ConjuntoEntity> conjuntos = new HashSet<>();

    /**
     * Componentes de su tipo que este equipo no tiene (V74, excepciones): «este motor no tiene ventilador». Ids de
     * mant_tipo_equipo_componente; vacío = tiene todo lo de su tipo.
     */
    @ElementCollection
    @CollectionTable(name = "mant_equipo_componente_quitado", joinColumns = @JoinColumn(name = "equipo_id"))
    @Column(name = "componente_id")
    @Builder.Default
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<Long> componentesQuitados = new HashSet<>();

    /** Línea de bombeo a la que pertenece (V59, D12); null si no es de una línea (transformador, gabinete). */
    @ManyToOne
    @JoinColumn(name = "subsistema_id")
    private SubsistemaEntity subsistema;

    @Column(nullable = false, length = 200)
    private String nombre;

    /** MOTOR o BOMBA en el par motor-bomba de su línea (V61, D24); null = no es parte de un par. */
    @Column(name = "rol_par", length = 10)
    private String rolPar;

    /** Clase de máquina: sus componentes y su preventivo salen en la ficha F18 (V61); null = secciones vacías. */
    @ManyToOne
    @JoinColumn(name = "tipo_equipo_id")
    private TipoEquipoEntity tipoEquipo;

    @Builder.Default
    @Column(nullable = false, length = 20)
    private String origen = ORIGEN_ADMIN;

    @ManyToMany
    @JoinTable(name = "mant_equipo_disciplina",
            joinColumns = @JoinColumn(name = "equipo_id"),
            inverseJoinColumns = @JoinColumn(name = "disciplina_id"))
    @Builder.Default
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<DisciplinaEntity> disciplinas = new HashSet<>();

    // Ficha técnica (opcional, formato F18-P01-M).
    @Column(length = 60)
    private String codigo;
    @Column(length = 120)
    private String marca;
    @Column(length = 120)
    private String modelo;
    @Column(length = 120)
    private String potencia;
    @Column(length = 120)
    private String serie;
    @Column(name = "anio_adquisicion")
    private Integer anioAdquisicion;
    /** null = no se sabe. */
    @Column(name = "tiene_manual")
    private Boolean tieneManual;
    @Column(name = "cargo_responsable", length = 120)
    private String cargoResponsable;
    /** Dónde está el manual (F18, V61). */
    @Column(name = "ubicacion_manual", length = 200)
    private String ubicacionManual;
    @Column(length = 500)
    private String observaciones;

    @Builder.Default
    @Column(nullable = false)
    private Integer orden = 0;

    /** false = dado de baja (nunca se borra: las visitas lo siguen mostrando). */
    @Builder.Default
    @Column(nullable = false)
    private Boolean status = true;

    @Builder.Default
    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn = LocalDateTime.now();

    @Builder.Default
    @Column(name = "actualizado_en", nullable = false)
    private LocalDateTime actualizadoEn = LocalDateTime.now();

    /**
     * Siempre aparece en su conjunto de origen: sin esto, un equipo creado sin la lista (una visita, un script,
     * una prueba) no lo encontraría la búsqueda por conjunto y la siguiente visita crearía otro igual. Al editar lo
     * agrega {@code SubstationEquiposService}; aquí solo al crear (cambiar la lista en pleno flush es frágil).
     */
    @PrePersist
    void asegurarConjuntoDeOrigen() {
        if (conjunto != null) {
            if (conjuntos == null) {
                conjuntos = new HashSet<>();
            }
            conjuntos.add(conjunto);
        }
    }

    /** Conjuntos donde aparece; si la lista está vacía (equipo sin guardar todavía), el de origen. */
    public Set<ConjuntoEntity> conjuntosVigentes() {
        if (conjuntos == null || conjuntos.isEmpty()) {
            return conjunto == null ? Set.of() : Set.of(conjunto);
        }
        return conjuntos;
    }

    /** ¿Aparece en ese conjunto? */
    public boolean estaEn(Long conjuntoId) {
        return conjuntosVigentes().stream().anyMatch(c -> c.getId().equals(conjuntoId));
    }

    /**
     * El conjunto con el que lo ve una disciplina: de los suyos, el primero de esa disciplina (el de origen si
     * es de ella); null si la disciplina no tiene ninguno (lo ve por {@link #disciplinas} sin conjunto propio).
     */
    public ConjuntoEntity conjuntoDe(String disciplina) {
        if (disciplina == null || (conjunto != null && disciplina.equals(conjunto.getDisciplina().getCodigo()))) {
            return conjunto;
        }
        return conjuntosVigentes().stream()
                .filter(c -> disciplina.equals(c.getDisciplina().getCodigo()))
                .min(java.util.Comparator.comparing(ConjuntoEntity::getId))
                .orElse(null);
    }

    /** Lleva horómetro si alguno de sus conjuntos lo pide: el horómetro es del equipo, no de la disciplina. */
    public boolean llevaHoras() {
        return conjuntosVigentes().stream().anyMatch(c -> Boolean.TRUE.equals(c.getLlevaHoras()));
    }
}
