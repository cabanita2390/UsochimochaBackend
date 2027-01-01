package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.ListaRepuestosEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ListaRepuestosRepository extends JpaRepository<ListaRepuestosEntity, Long> {

    /** Las listas de la disciplina (activas e inactivas), por nombre. */
    List<ListaRepuestosEntity> findByDisciplina_CodigoOrderByNombreAsc(String disciplina);
}
