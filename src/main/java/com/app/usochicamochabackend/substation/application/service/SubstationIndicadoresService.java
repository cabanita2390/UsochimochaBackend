package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.substation.application.dto.CriticidadResponse;
import com.app.usochicamochabackend.substation.application.dto.CumplimientoResponse;
import com.app.usochicamochabackend.substation.application.dto.ElementoIntervenidoResponse;
import com.app.usochicamochabackend.substation.application.dto.IndicadorEstacionResponse;
import com.app.usochicamochabackend.substation.application.dto.ResumenActividadResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationIndicadoresUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.ActividadEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.CumplimientoView;
import com.app.usochicamochabackend.substation.infrastructure.repository.ActividadRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.CumplimientoViewRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.HallazgoSeguimientoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Indicadores de cumplimiento de las estaciones (Dashboard, avance por estación y por actividad, criticidad y
 * elementos intervenidos). Lee las vistas de cumplimiento y los conteos de visitas; no escribe nada.
 */
@Service
@RequiredArgsConstructor
public class SubstationIndicadoresService implements SubstationIndicadoresUseCase {

    private final EstacionRepository estacionRepository;
    private final ActividadRepository actividadRepository;
    private final EjecucionRepository ejecucionRepository;
    private final CumplimientoViewRepository cumplimientoViewRepository;
    private final HallazgoSeguimientoRepository hallazgoSeguimientoRepository;
    private final CalendarioMantenimiento calendario;

    @Override
    public List<CumplimientoResponse> cumplimientoPorMes(Integer anio, Integer mes, String disciplina, boolean incluirSinMes) {
        if (mes == null && !incluirSinMes) {
            return List.of(); // sin mes = las citas sin mes (V62), solo si se piden
        }
        var citas = disciplina == null
                ? cumplimientoViewRepository.findByAnioAndMesOrderByEstacionNombreAsc(anio, mes)
                : cumplimientoViewRepository.findByAnioAndMesAndDisciplinaOrderByEstacionNombreAsc(anio, mes, disciplina);
        return citas.stream()
                .map(CumplimientoResponse::fromEntity)
                .toList();
    }

    @Override
    public List<CumplimientoResponse> cumplimientoPorEstacion(Long estacionId, Integer anio, String disciplina,
            boolean incluirSinMes) {
        var citas = disciplina == null
                ? cumplimientoViewRepository.findByEstacionIdAndAnioOrderByMesAsc(estacionId, anio)
                : cumplimientoViewRepository.findByEstacionIdAndAnioAndDisciplinaOrderByMesAsc(estacionId, anio, disciplina);
        return citas.stream()
                .filter(v -> incluirSinMes || v.getMes() != null)
                .map(CumplimientoResponse::fromEntity)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<IndicadorEstacionResponse> indicadoresPorEstacion(Integer anio, String disciplina) {
        Map<Long, Citas> citas = contarCitas(anio, disciplina, CumplimientoView::getEstacionId);
        Map<Long, Object[]> ejecuciones = porId(ejecucionRepository.contarPorEstacion(
                disciplina, LocalDate.of(anio, 1, 1), LocalDate.of(anio, 12, 31)));
        Map<Long, Object[]> abiertos = porId(hallazgoSeguimientoRepository.abiertosPorEstacion(disciplina));
        // Mes en curso: solo cuando se consulta el año actual (en otro año no hay "mes en curso").
        LocalDate hoy = calendario.hoy();
        boolean anioActual = anio == hoy.getYear();
        Map<Long, Object[]> ejecucionesMes = anioActual
                ? porId(ejecucionRepository.contarPorEstacion(disciplina, hoy.withDayOfMonth(1), hoy.withDayOfMonth(hoy.lengthOfMonth())))
                : Map.of();
        BigDecimal mesTranscurrido = anioActual ? mesTranscurrido(hoy) : null;
        // Una estación desactivada sigue saliendo en los años en que tuvo citas o registros:
        // si no, al desactivarla su histórico desaparecía del Dashboard.
        return estacionRepository.findAllByOrderByNombreAsc().stream()
                .filter(e -> e.getStatus() || citas.containsKey(e.getId()) || ejecuciones.containsKey(e.getId()))
                .map(e -> {
                    Citas c = citas.getOrDefault(e.getId(), new Citas());
                    Object[] ej = ejecuciones.get(e.getId());
                    Object[] ejMes = ejecucionesMes.get(e.getId());
                    return new IndicadorEstacionResponse(
                            e.getId(), e.getNombre(), e.getTipo(),
                            c.programado, c.cumple, c.programado - c.cumple, c.porcentaje(),
                            entero(ej, 2), entero(ej, 3), entero(ej, 4), entero(ej, 5), entero(ej, 1),
                            anio, c.vencidas, c.ejecutadasVencidas,
                            entero(ej, 6), entero(abiertos.get(e.getId()), 1), e.getStatus(),
                            anioActual ? hoy.getMonthValue() : null,
                            anioActual ? c.programadoMes : null,
                            anioActual ? c.cumpleMes : null,
                            anioActual ? entero(ejMes, 1) : null,
                            anioActual ? entero(ejMes, 3) : null,
                            mesTranscurrido);
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ResumenActividadResponse> resumenPorActividad(String disciplina, Integer anio) {
        Map<Long, Citas> citas = contarCitas(anio, disciplina, CumplimientoView::getActividadId);
        Map<Long, Object[]> ejecuciones = porId(ejecucionRepository.contarPorActividad(
                disciplina, LocalDate.of(anio, 1, 1), LocalDate.of(anio, 12, 31)));
        // Mes en curso: mismo corte que el Dashboard, por actividad.
        LocalDate hoy = calendario.hoy();
        boolean anioActual = anio == hoy.getYear();
        Map<Long, Object[]> ejecucionesMes = anioActual
                ? porId(ejecucionRepository.contarPorActividad(disciplina, hoy.withDayOfMonth(1), hoy.withDayOfMonth(hoy.lengthOfMonth())))
                : Map.of();
        BigDecimal mesTranscurrido = anioActual ? mesTranscurrido(hoy) : null;
        List<ActividadEntity> actividades = disciplina == null
                ? actividadRepository.findAllByOrderByNombreAsc()
                : actividadRepository.findByDisciplina_CodigoOrderByNombreAsc(disciplina);
        return actividades.stream()
                .filter(ActividadEntity::getStatus)
                .map(a -> {
                    Citas c = citas.getOrDefault(a.getId(), new Citas());
                    Object[] ej = ejecuciones.get(a.getId());
                    Object[] ejMes = ejecucionesMes.get(a.getId());
                    return new ResumenActividadResponse(
                            a.getId(), a.getNombre(), a.getDisciplina().getCodigo(),
                            c.programado, entero(ej, 1), entero(ej, 3), entero(ej, 4), entero(ej, 5), entero(ej, 1),
                            anio, c.vencidas, c.ejecutadasVencidas, c.porcentaje(),
                            c.cumple, c.estaciones.size(),
                            anioActual ? hoy.getMonthValue() : null,
                            anioActual ? c.programadoMes : null,
                            anioActual ? c.cumpleMes : null,
                            anioActual ? entero(ejMes, 1) : null,
                            anioActual ? entero(ejMes, 3) : null,
                            mesTranscurrido);
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CriticidadResponse> criticidadPorEstacion(Long estacionId, String disciplina) {
        return ejecucionRepository.criticidadPorEstacion(estacionId, disciplina).stream()
                .map(f -> new CriticidadResponse((Long) f[0], (String) f[1], (String) f[2], entero(f, 3)))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ElementoIntervenidoResponse> elementosIntervenidos(Integer anio, String disciplina, Long estacionId) {
        return ejecucionRepository.elementosIntervenidos(disciplina, estacionId,
                        LocalDate.of(anio, 1, 1), LocalDate.of(anio, 12, 31)).stream()
                .map(f -> new ElementoIntervenidoResponse((Long) f[0], (String) f[1], entero(f, 2), entero(f, 3), (String) f[4]))
                .toList();
    }

    /** Citas publicadas del año agrupadas por la clave dada (estación o actividad). */
    private Map<Long, Citas> contarCitas(Integer anio, String disciplina, Function<CumplimientoView, Long> clave) {
        Map<Long, Citas> porClave = new HashMap<>();
        List<CumplimientoView> filas = disciplina == null
                ? cumplimientoViewRepository.findByAnio(anio)
                : cumplimientoViewRepository.findByAnioAndDisciplina(anio, disciplina);
        for (CumplimientoView v : filas) {
            if (v.getMes() == null) {
                continue; // la cita sin mes no cuenta en el avance ni en el cumplimiento (V62, D21)
            }
            Citas c = porClave.computeIfAbsent(clave.apply(v), k -> new Citas());
            c.programado++;
            c.estaciones.add(v.getEstacionId());
            if (Boolean.TRUE.equals(v.getCumple())) {
                c.cumple++;
            }
            if (v.getAnio() == calendario.anioActual() && v.getMes() == calendario.mesActual()) {
                c.programadoMes++;
                if (Boolean.TRUE.equals(v.getCumple())) {
                    c.cumpleMes++;
                }
            }
            // Entra al %: la cita de un mes ya cerrado (se cumplió o no) y la que ya se ejecutó
            // aunque su mes siga abierto. La pendiente del mes en curso o futuro todavía no
            // cuenta: no se puede dar por incumplida, pero lo ya hecho no debe quedar en "0 de 0".
            boolean ejecutada = Boolean.TRUE.equals(v.getCumple());
            if (ejecutada || calendario.mesCerrado(v.getAnio(), v.getMes())) {
                c.vencidas++;
                if (ejecutada) {
                    c.ejecutadasVencidas++;
                }
            }
        }
        return porClave;
    }

    /** Porción del mes ya transcurrida, 0-100 con un decimal (para el semáforo del mes). */
    private static BigDecimal mesTranscurrido(LocalDate hoy) {
        return BigDecimal.valueOf(100.0 * hoy.getDayOfMonth() / hoy.lengthOfMonth()).setScale(1, RoundingMode.HALF_UP);
    }

    private static Map<Long, Object[]> porId(List<Object[]> filas) {
        return filas.stream().collect(Collectors.toMap(f -> (Long) f[0], Function.identity()));
    }

    private static int entero(Object[] fila, int columna) {
        return fila == null || fila[columna] == null ? 0 : ((Number) fila[columna]).intValue();
    }

    private static final class Citas {
        int programado, cumple, vencidas, ejecutadasVencidas, programadoMes, cumpleMes;
        final Set<Long> estaciones = new HashSet<>();

        /** ejecutadas / evaluables × 100 con un decimal; null si todavía no hay citas evaluables. */
        BigDecimal porcentaje() {
            return vencidas == 0 ? null
                    : BigDecimal.valueOf(100.0 * ejecutadasVencidas / vencidas).setScale(1, RoundingMode.HALF_UP);
        }
    }
}
