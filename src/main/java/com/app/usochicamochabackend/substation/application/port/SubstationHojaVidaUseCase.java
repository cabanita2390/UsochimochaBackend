package com.app.usochicamochabackend.substation.application.port;

import com.app.usochicamochabackend.substation.application.dto.HojaVidaEquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaEstacionResponse;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaResumenEstacion;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaVisitaResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

/**
 * Hoja de vida por estación y disciplina (V55). Solo web: ADMIN y SUPERVISOR_OPERATIVO (ver SecurityConfig).
 * Todo sale de las visitas del móvil: no hay nada que llenar a mano aparte de la ficha técnica.
 */
public interface SubstationHojaVidaUseCase {

    /** Cifras y tabla de equipos de la estación en la disciplina, con lo que necesita atención primero. */
    HojaVidaEstacionResponse hojaVidaEstacion(Long estacionId, String disciplina, Integer anio);

    /** Las mismas cifras de cada estación con equipos de la disciplina, para el resumen del Dashboard. */
    List<HojaVidaResumenEstacion> resumenEstaciones(String disciplina, Integer anio);

    /** Cabecera, «Necesita atención», elementos con su historia y repuestos de un equipo. */
    HojaVidaEquipoResponse hojaVidaEquipo(Long equipoId, String disciplina, Integer anio);

    /**
     * Visitas que tocaron el equipo, de la más reciente a la más vieja. {@code anio} null = todas;
     * {@code incluirOtras} = también las de otras disciplinas (equipo compartido).
     */
    Page<HojaVidaVisitaResponse> visitasDeEquipo(Long equipoId, String disciplina, Integer anio, boolean soloHallazgo,
            boolean incluirOtras, Pageable pageable);
}
