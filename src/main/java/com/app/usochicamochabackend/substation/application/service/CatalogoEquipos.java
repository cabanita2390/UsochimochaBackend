package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.substation.application.dto.EquipoResponse;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.LecturaHorasEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.EquipoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.LecturaHorasRepository;
import com.app.usochicamochabackend.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Los equipos de cada instalación (V55) y a qué equipo va lo que marca una visita.
 * <ul>
 *   <li>Conjunto con {@code variosEquipos} (Motores, Gabinete de potencia): los equipos se cargan
 *   (script o Configuración) y el móvil manda cuál. Si la instalación tiene uno solo, se toma ese; si
 *   no tiene ninguno, la marca queda sin equipo (como antes de la hoja de vida).</li>
 *   <li>Conjunto de uno por instalación: el equipo se crea solo con la primera visita que lo marca, con
 *   el nombre del conjunto. Así existen solo los que de verdad hay.</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CatalogoEquipos {

    private final EquipoRepository equipoRepository;
    private final LecturaHorasRepository lecturaHorasRepository;

    /**
     * El equipo de una marca de la visita, o null si el conjunto no tiene equipos que asignar.
     * Desde el móvil ({@code estricto = false}) un equipo que no cuadra se ignora y se resuelve como si
     * no hubiera venido; al editar es un 400.
     */
    public EquipoEntity paraMarca(EstacionEntity estacion, ConjuntoEntity conjunto, Long equipoId,
            DisciplinaEntity disciplina, boolean estricto) {
        if (conjunto == null || !Boolean.TRUE.equals(disciplina.getUsaEquipos())) {
            return null;
        }
        if (equipoId != null) {
            EquipoEntity elegido = equipoRepository.findById(equipoId)
                    // Uno dado de baja después sí vale: era válido cuando se marcó (sin señal).
                    .filter(e -> e.getEstacion().getId().equals(estacion.getId()))
                    // El de origen o uno compartido con esta disciplina (D10).
                    .filter(e -> e.estaEn(conjunto.getId()))
                    .orElse(null);
            if (elegido != null) {
                return elegido;
            }
            if (estricto) {
                throw new BadRequestException("El equipo " + equipoId + " no es de «" + conjunto.getNombre()
                        + "» en " + estacion.getNombre());
            }
            log.warn("Equipo {} ignorado: no es de {} en {}", equipoId, conjunto.getNombre(), estacion.getNombre());
        }
        List<EquipoEntity> activos = equipoRepository.activosEnConjunto(estacion.getId(), conjunto.getId());
        if (Boolean.TRUE.equals(conjunto.getVariosEquipos())) {
            // Con varios hay que saber cuál: sin decirlo, la marca queda en el conjunto.
            return activos.size() == 1 ? activos.get(0) : null;
        }
        if (!activos.isEmpty()) {
            return activos.get(0);
        }
        return crearPorPrimeraVisita(estacion, conjunto);
    }

    private EquipoEntity crearPorPrimeraVisita(EstacionEntity estacion, ConjuntoEntity conjunto) {
        // Otro equipo activo con ese nombre (de otro conjunto) en la estación: se distingue.
        String nombre = conjunto.getNombre();
        if (equipoRepository.activoPorNombre(estacion.getId(), nombre).isPresent()) {
            nombre = conjunto.getNombre() + " (" + conjunto.getDisciplina().getNombre() + ")";
        }
        Set<DisciplinaEntity> disciplinas = new HashSet<>();
        disciplinas.add(conjunto.getDisciplina());
        EquipoEntity creado = equipoRepository.save(EquipoEntity.builder()
                .estacion(estacion)
                .conjunto(conjunto)
                .nombre(nombre)
                .origen(EquipoEntity.ORIGEN_PRIMERA_VISITA)
                .disciplinas(disciplinas)
                .build());
        log.info("Equipo «{}» creado en {} con la primera visita que marcó su conjunto", nombre, estacion.getNombre());
        return creado;
    }

    /** Equipos con su última lectura de horas. */
    public List<EquipoResponse> conUltimaLectura(List<EquipoEntity> equipos) {
        Map<Long, LecturaHorasEntity> ultimas = ultimasLecturas(equipos.stream().map(EquipoEntity::getId).toList());
        return equipos.stream().map(e -> {
            LecturaHorasEntity l = ultimas.get(e.getId());
            return EquipoResponse.fromEntity(e, l != null ? l.getHoras() : null, l != null ? l.getFecha() : null,
                    l != null && Boolean.TRUE.equals(l.getSospechosa()));
        }).toList();
    }

    /** La lectura más reciente de cada equipo. */
    public Map<Long, LecturaHorasEntity> ultimasLecturas(Collection<Long> equipoIds) {
        Map<Long, LecturaHorasEntity> ultimas = new HashMap<>();
        if (!equipoIds.isEmpty()) {
            lecturaHorasRepository.deEquipos(equipoIds).forEach(l -> ultimas.putIfAbsent(l.getEquipo().getId(), l));
        }
        return ultimas;
    }

    // ---------------------------------------------------------------------
    // Horas: el único lugar que dice qué horómetro cuenta y qué lectura vale
    // ---------------------------------------------------------------------

    /** El equipo cuyo horómetro cuenta para este. Hoy es el mismo equipo. */
    public EquipoEntity equipoDeHoras(EquipoEntity equipo) {
        return equipo;
    }

    /**
     * Horas de un equipo en una visita (base del próximo cambio por horas): la lectura de esa visita o, si no
     * tiene, la inmediatamente anterior a ella (de un día anterior o de una visita anterior del mismo día). Con la
     * visita sin guardar cuentan todas las lecturas hasta su día. null si el equipo nunca tuvo lectura.
     */
    public Integer horasEnLaVisita(EjecucionEntity visita, EquipoEntity equipo) {
        if (equipo == null) {
            return null;
        }
        EquipoEntity horometro = equipoDeHoras(equipo);
        return visita.getLecturasHoras().stream()
                .filter(l -> l.getEquipo().getId().equals(horometro.getId()))
                .map(LecturaHorasEntity::getHoras)
                .findFirst()
                .orElseGet(() -> lecturaHorasRepository.anteriorA(horometro.getId(), visita.getFecha(), visita.getId())
                        .map(LecturaHorasEntity::getHoras).orElse(null));
    }

    /** Horas actuales: la lectura más reciente de una lista ordenada de la más reciente a la más vieja. */
    public static Integer horasActuales(List<LecturaHorasEntity> masRecientePrimero) {
        return masRecientePrimero == null || masRecientePrimero.isEmpty() ? null : masRecientePrimero.get(0).getHoras();
    }
}
