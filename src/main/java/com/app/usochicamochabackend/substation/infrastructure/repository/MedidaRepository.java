package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.MedidaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface MedidaRepository extends JpaRepository<MedidaEntity, Long> {

    List<MedidaEntity> findByConjuntoElemento_IdOrderByOrdenAscIdAsc(Long conjuntoElementoId);

    List<MedidaEntity> findByConjuntoElemento_IdInOrderByOrdenAscIdAsc(Collection<Long> conjuntoElementoIds);
}
