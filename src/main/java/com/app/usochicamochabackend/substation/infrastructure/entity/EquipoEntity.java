package com.app.usochicamochabackend.substation.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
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

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "estacion_id", nullable = false)
    private EstacionEntity estacion;

    @ManyToOne
    @JoinColumn(name = "conjunto_id", nullable = false)
    private ConjuntoEntity conjunto;

    @Column(nullable = false, length = 200)
    private String nombre;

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
}
