package com.app.usochicamochabackend.substation.application.port;

import com.app.usochicamochabackend.substation.application.dto.CriticidadResponse;
import com.app.usochicamochabackend.substation.application.dto.CumplimientoResponse;
import com.app.usochicamochabackend.substation.application.dto.ElementoIntervenidoResponse;
import com.app.usochicamochabackend.substation.application.dto.IndicadorEstacionResponse;
import com.app.usochicamochabackend.substation.application.dto.ResumenActividadResponse;

import java.util.List;

public interface SubstationIndicadoresUseCase {

    /** Cumplimiento de todas las estaciones para un mes+año+disciplina (una fila por cita del cronograma). */
    /** Las citas del mes; con {@code mes} null y {@code incluirSinMes}, las citas sin mes (V62). */
    List<CumplimientoResponse> cumplimientoPorMes(Integer anio, Integer mes, String disciplina, boolean incluirSinMes);

    default List<CumplimientoResponse> cumplimientoPorMes(Integer anio, Integer mes, String disciplina) {
        return cumplimientoPorMes(anio, mes, disciplina, false);
    }

    /** Cumplimiento de una estación a lo largo del año, mes a mes. */
    /** Las citas de la estación en el año; las sin mes (V62) solo con {@code incluirSinMes}. */
    List<CumplimientoResponse> cumplimientoPorEstacion(Long estacionId, Integer anio, String disciplina, boolean incluirSinMes);

    default List<CumplimientoResponse> cumplimientoPorEstacion(Long estacionId, Integer anio, String disciplina) {
        return cumplimientoPorEstacion(estacionId, anio, disciplina, false);
    }

    /** Dashboard: una fila por estación activa, con lo publicado y lo ejecutado del año y la disciplina. */
    List<IndicadorEstacionResponse> indicadoresPorEstacion(Integer anio, String disciplina);

    /** Resumen por actividad del año (actividades activas de la disciplina), todas las estaciones. */
    List<ResumenActividadResponse> resumenPorActividad(String disciplina, Integer anio);

    /** Actividades más intervenidas en una estación (histórico), de más a menos. */
    List<CriticidadResponse> criticidadPorEstacion(Long estacionId, String disciplina);

    /** Elementos más intervenidos del año (todas las estaciones o una), de más a menos. */
    List<ElementoIntervenidoResponse> elementosIntervenidos(Integer anio, String disciplina, Long estacionId);
}
