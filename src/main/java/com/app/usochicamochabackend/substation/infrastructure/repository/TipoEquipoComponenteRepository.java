package com.app.usochicamochabackend.substation.infrastructure.repository;

import com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoComponenteEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

/** Las piezas de un solo equipo (V78). Los componentes de un tipo se leen y se guardan con su tipo. */
public interface TipoEquipoComponenteRepository extends JpaRepository<TipoEquipoComponenteEntity, Long> {

    /** Las de ese equipo, también las quitadas. */
    List<TipoEquipoComponenteEntity> findByEquipo_IdOrderByOrdenAscIdAsc(Long equipoId);

    /** Las vigentes de esos equipos. */
    List<TipoEquipoComponenteEntity> findByEquipo_IdInAndStatusTrueOrderByOrdenAscIdAsc(Collection<Long> equipoIds);
}
