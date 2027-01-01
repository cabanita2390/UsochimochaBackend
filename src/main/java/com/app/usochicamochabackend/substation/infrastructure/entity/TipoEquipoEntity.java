package com.app.usochicamochabackend.substation.infrastructure.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * La clase de máquina de la ficha F18 (Bomba estándar, Motor, Válvula de control…), V61. Sus componentes y su
 * mantenimiento preventivo salen igual en la ficha de cada equipo de ese tipo.
 */
@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_tipo_equipo")
public class TipoEquipoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Builder.Default
    @Column(nullable = false)
    private Boolean status = true;

    @Builder.Default
    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn = LocalDateTime.now();

    /** En un conjunto por par (V74): MOTOR o BOMBA dice a qué equipo de la línea van sus componentes. VALVULA o null fuera del par. */
    @Column(length = 10)
    private String rol;

    /** Sube cada vez que se guarda (V74): con una versión vieja se responde 409 en vez de pisar al otro administrador. */
    @Builder.Default
    @Column(nullable = false)
    private Integer version = 0;

    /** Todos, también los quitados (status = false): las fichas leen solo los vigentes. */
    @OneToMany(mappedBy = "tipoEquipo", cascade = CascadeType.ALL)
    @OrderBy("orden, id")
    @Builder.Default
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<TipoEquipoComponenteEntity> componentes = new ArrayList<>();

    @OneToMany(mappedBy = "tipoEquipo", cascade = CascadeType.ALL)
    @OrderBy("orden, id")
    @Builder.Default
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<TipoEquipoPreventivoEntity> preventivo = new ArrayList<>();
}
