package com.app.usochicamochabackend.catalog.infrastructure.entity;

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
@Table(name = "cat_areas")
public class AreaEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_area")
    private Integer id;

    @Column(name = "nombre_area", unique = true)
    private String nombre;

    private Boolean activo;

    /** Borrado lógico (V65): false = eliminado, no se lista. Distinto de activo. */
    @Builder.Default
    @org.hibernate.annotations.ColumnDefault("true")
    @Column(nullable = false)
    private Boolean status = true;
}
