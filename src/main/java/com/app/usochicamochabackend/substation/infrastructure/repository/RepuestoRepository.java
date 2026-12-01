package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.RepuestoEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface RepuestoRepository extends JpaRepository<RepuestoEntity, Long> {

    /** Todos los repuestos de esos elementos-en-conjunto (también los quitados), en su orden. */
    List<RepuestoEntity> findByConjuntoElemento_IdInOrderByOrdenAscIdAsc(Collection<Long> conjuntoElementoIds);

    List<RepuestoEntity> findByConjuntoElemento_IdOrderByOrdenAscIdAsc(Long conjuntoElementoId);
}
