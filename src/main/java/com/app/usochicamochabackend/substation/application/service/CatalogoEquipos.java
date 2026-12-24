package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.substation.application.dto.EquipoResponse;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.LecturaHorasEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EquipoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.LecturaHorasRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.SubsistemaRepository;
import com.app.usochicamochabackend.substation.infrastructure.entity.SubsistemaEntity;
import com.app.usochicamochabackend.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
    private final SubsistemaRepository subsistemaRepository;
    private final ConjuntoElementoRepository conjuntoElementoRepository;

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
            EquipoEntity deOtraEspecialidad = vincularDeOtraEspecialidad(estacion, conjunto, equipoId);
            if (deOtraEspecialidad != null) {
                return deOtraEspecialidad;
            }
            if (estricto) {
                throw new BadRequestException("El equipo " + equipoId + " no es de «" + conjunto.getNombre()
                        + "» en " + estacion.getNombre());
            }
            log.warn("Equipo {} ignorado: no es de {} en {}", equipoId, conjunto.getNombre(), estacion.getNombre());
        }
        List<EquipoEntity> activos = equipoRepository.activosEnConjunto(estacion.getId(), conjunto.getId());
        if (Boolean.TRUE.equals(conjunto.getVariosEquipos())) {
            // Con varios hay que saber cuál: sin decirlo, la marca queda en el conjunto. Y si dijo uno que no es de aquí
            // (la Bomba 1 en «Motores»), tampoco se le pone al único que haya: no fue en ese.
            return equipoId == null && activos.size() == 1 ? activos.get(0) : null;
        }
        if (!activos.isEmpty()) {
            return activos.get(0);
        }
        return crearPorPrimeraVisita(estacion, conjunto);
    }

    // ---------------------------------------------------------------------
    // Par motor-bomba (V61, D24): el móvil marca la línea y el servidor reparte
    // ---------------------------------------------------------------------

    /**
     * A qué equipos va una marca en un conjunto por par: el motor, la bomba o los dos de la línea, según el
     * {@code destino} del elemento (null = los dos). La línea es {@code subsistemaId} o, sin él, la del equipo
     * elegido; sin ninguno de los dos, la única línea con par de la estación. Si a la línea le falta uno de los dos,
     * todo va al que haya, con aviso en el log (P4: no se obliga a tener el par completo). Sin línea que encontrar se
     * resuelve como una marca de un solo equipo ({@link #paraMarca}). Nunca devuelve una lista vacía: un null
     * dentro = la marca queda sin equipo.
     */
    public List<EquipoEntity> paraPar(EstacionEntity estacion, ConjuntoEntity conjunto, Long equipoId, Long subsistemaId,
            String destino, DisciplinaEntity disciplina, boolean estricto) {
        if (conjunto == null || !Boolean.TRUE.equals(disciplina.getUsaEquipos())) {
            return Collections.singletonList(null);
        }
        List<EquipoEntity> activos = equipoRepository.activosEnConjunto(estacion.getId(), conjunto.getId());
        Long linea = subsistemaId;
        EquipoEntity elegido = null;
        if (equipoId != null) {
            elegido = equipoRepository.findById(equipoId)
                    .filter(e -> e.getEstacion().getId().equals(estacion.getId()) && e.estaEn(conjunto.getId()))
                    .orElse(null);
            if (elegido == null && estricto) {
                throw new BadRequestException("El equipo " + equipoId + " no es de «" + conjunto.getNombre()
                        + "» en " + estacion.getNombre());
            }
            if (linea == null && elegido != null) {
                if (elegido.getSubsistema() == null) {
                    return List.of(elegido); // un equipo suelto en el conjunto del par: va a él
                }
                linea = elegido.getSubsistema().getId();
            }
        }
        if (linea == null) {
            List<Long> lineas = activos.stream().filter(e -> e.esDelPar() && e.getSubsistema() != null)
                    .map(e -> e.getSubsistema().getId()).distinct().toList();
            if (lineas.isEmpty() && activos.stream().noneMatch(EquipoEntity::esDelPar) && equipoId == null) {
                // Estación sin motor ni bomba en este par (QA 2026-12-21): la primera visita los crea, como un
                // conjunto de uno por estación, para que lo marcado entre en una hoja de vida.
                linea = crearParPorPrimeraVisita(estacion, conjunto).getId();
                activos = equipoRepository.activosEnConjunto(estacion.getId(), conjunto.getId());
            } else if (lineas.size() != 1) {
                return Collections.singletonList(paraMarca(estacion, conjunto, equipoId, disciplina, estricto));
            } else {
                linea = lineas.get(0);
            }
        }
        Long lineaId = linea;
        List<EquipoEntity> enLinea = activos.stream()
                .filter(e -> e.getSubsistema() != null && e.getSubsistema().getId().equals(lineaId))
                .toList();
        EquipoEntity motor = conRol(enLinea, elegido, EquipoEntity.ROL_MOTOR);
        EquipoEntity bomba = conRol(enLinea, elegido, EquipoEntity.ROL_BOMBA);
        if (motor == null && bomba == null) {
            if (estricto) {
                throw new BadRequestException("La línea " + lineaId + " no tiene motor ni bomba en «" + conjunto.getNombre()
                        + "» de " + estacion.getNombre());
            }
            log.warn("Línea {} sin motor ni bomba en {} de {}: la marca se resuelve sin par", lineaId,
                    conjunto.getNombre(), estacion.getNombre());
            return Collections.singletonList(paraMarca(estacion, conjunto, equipoId, disciplina, false));
        }
        String d = destino == null ? ConjuntoElementoEntity.DESTINO_AMBOS : destino;
        List<EquipoEntity> destinos = new ArrayList<>();
        if (!ConjuntoElementoEntity.DESTINO_BOMBA.equals(d) && motor != null) {
            destinos.add(motor);
        }
        if (!ConjuntoElementoEntity.DESTINO_MOTOR.equals(d) && bomba != null) {
            destinos.add(bomba);
        }
        if (destinos.isEmpty()) {
            EquipoEntity elQueHay = Objects.requireNonNullElse(motor, bomba);
            log.warn("La línea {} de {} no tiene {}: va a «{}»", lineaId, estacion.getNombre(),
                    ConjuntoElementoEntity.DESTINO_MOTOR.equals(d) ? "motor" : "bomba", elQueHay.getNombre());
            destinos.add(elQueHay);
        } else if (ConjuntoElementoEntity.DESTINO_AMBOS.equals(d) && destinos.size() == 1) {
            log.warn("La línea {} de {} tiene solo «{}»: la marca va a ese", lineaId, estacion.getNombre(),
                    destinos.get(0).getNombre());
        }
        return destinos;
    }

    /** El de ese papel en la línea; el elegido si lo tiene (aunque esté dado de baja: se marcó cuando valía). */
    private static EquipoEntity conRol(List<EquipoEntity> enLinea, EquipoEntity elegido, String rol) {
        if (elegido != null && rol.equals(elegido.getRolPar())) {
            return elegido;
        }
        return enLinea.stream().filter(e -> rol.equals(e.getRolPar())).findFirst().orElse(null);
    }

    /**
     * El equipo de un repuesto en un conjunto por par: un repuesto se cambia una vez, así que con «Los dos» va al
     * equipo elegido si es de la línea, o al motor.
     */
    public EquipoEntity paraRepuestoEnPar(EstacionEntity estacion, ConjuntoEntity conjunto, Long equipoId,
            Long subsistemaId, String destino, DisciplinaEntity disciplina, boolean estricto) {
        List<EquipoEntity> destinos = paraPar(estacion, conjunto, equipoId, subsistemaId, destino, disciplina, estricto);
        if (destinos.size() > 1 && equipoId != null) {
            return destinos.stream().filter(e -> e.getId().equals(equipoId)).findFirst().orElse(destinos.get(0));
        }
        return destinos.get(0);
    }

    /**
     * El celular ofrece, en un conjunto que todavía no tiene ese equipo, los equipos de la estación que son de otra
     * especialidad (el Motor A1 de Electromecánico al marcar «Motores» de Eléctrico, D10): así no se crea un segundo
     * equipo para la misma máquina. Vale si el equipo es de la estación, está activo y no aparece en ningún conjunto
     * de esta disciplina (una especialidad lo ve por un solo conjunto); en un conjunto de uno por estación, solo si
     * este todavía no tiene el suyo. Queda vinculado al conjunto, como si el administrador lo hubiera compartido.
     * Null si no cuadra (y se resuelve como si no hubiera venido). Los conjuntos por par no entran: sus equipos van
     * por línea y papel. Tampoco una bomba o una válvula de línea, ni un equipo que no es de lo que lleva el conjunto (suTipoAplica):
     * el celular no los ofrece, y uno que los mandara dejaba la Bomba 1 dentro de «Motores» de Eléctrico para siempre.
     */
    private EquipoEntity vincularDeOtraEspecialidad(EstacionEntity estacion, ConjuntoEntity conjunto, Long equipoId) {
        if (Boolean.TRUE.equals(conjunto.getEsPar())) {
            return null;
        }
        Long disciplinaId = conjunto.getDisciplina().getId();
        EquipoEntity equipo = equipoRepository.findById(equipoId)
                .filter(e -> Boolean.TRUE.equals(e.getStatus()))
                .filter(e -> e.getEstacion().getId().equals(estacion.getId()))
                .filter(e -> e.conjuntosVigentes().stream().noneMatch(c -> c.getDisciplina().getId().equals(disciplinaId)))
                .filter(e -> e.getRolPar() == null || EquipoEntity.ROL_MOTOR.equals(e.getRolPar()))
                .filter(e -> suTipoAplica(e, conjunto))
                .orElse(null);
        if (equipo == null) {
            return null;
        }
        if (!Boolean.TRUE.equals(conjunto.getVariosEquipos())
                && !equipoRepository.activosEnConjunto(estacion.getId(), conjunto.getId()).isEmpty()) {
            return null;
        }
        if (equipo.getConjuntos() == null) {
            equipo.setConjuntos(new HashSet<>());
        }
        equipo.getConjuntos().addAll(equipo.conjuntosVigentes());
        equipo.getConjuntos().add(conjunto);
        if (equipo.getDisciplinas() == null) {
            equipo.setDisciplinas(new HashSet<>());
        }
        equipo.getDisciplinas().add(conjunto.getDisciplina());
        equipo.setActualizadoEn(java.time.LocalDateTime.now());
        log.info("Equipo «{}» de {} vinculado a «{}» por una visita", equipo.getNombre(), estacion.getNombre(),
                conjunto.getNombre());
        return equipoRepository.save(equipo);
    }

    /**
     * Con tipo, si es el del conjunto o ya tiene componentes en él; sin tipo, si es de la misma clase de máquina
     * ({@link #esDeLaMismaClase}). La misma regla que el celular (EquiposCandidatos.kt).
     */
    private boolean suTipoAplica(EquipoEntity equipo, ConjuntoEntity conjunto) {
        if (equipo.getTipoEquipo() == null) {
            return esDeLaMismaClase(equipo, conjunto);
        }
        Long tipoId = equipo.getTipoEquipo().getId();
        return (conjunto.getTipoEquipo() != null && conjunto.getTipoEquipo().getId().equals(tipoId))
                || conjuntoElementoRepository.findByTipoEquipo_Id(tipoId).stream().anyMatch(ce ->
                        Boolean.TRUE.equals(ce.getStatus()) && ce.getConjunto().getId().equals(conjunto.getId()));
    }

    /**
     * Un equipo sin tipo cabe en el conjunto si es un motor y el conjunto es de motores, o si alguno de sus conjuntos
     * tiene el mismo ícono. Antes valía cualquiera (2026-12-24): el Transformador de Eléctrico quedaba en «Válvulas».
     */
    private static boolean esDeLaMismaClase(EquipoEntity equipo, ConjuntoEntity conjunto) {
        boolean esMotor = EquipoEntity.ROL_MOTOR.equals(equipo.getRolPar()) || nombraMotor(equipo.getNombre());
        if (esMotor && ("MOTOR".equals(conjunto.getIcono()) || nombraMotor(conjunto.getNombre()))) {
            return true;
        }
        return conjunto.getIcono() != null && equipo.conjuntosVigentes().stream()
                .anyMatch(c -> conjunto.getIcono().equals(c.getIcono()));
    }

    /** «Motor», «Motores», «Motor eléctrico 1»: la primera palabra. */
    private static boolean nombraMotor(String nombre) {
        return nombre != null && nombre.strip().toLowerCase().matches("motor(es)?(\\W.*)?");
    }

    /**
     * La línea con su motor y su bomba, creados por la primera visita que marca un conjunto por par en una estación que
     * no los tiene. La línea es la primera de la estación que todavía no tiene par; si no hay, una nueva «Línea N».
     * Los nombres («Motor · Línea 1») el administrador los cambia en Configuración.
     */
    private SubsistemaEntity crearParPorPrimeraVisita(EstacionEntity estacion, ConjuntoEntity conjunto) {
        List<SubsistemaEntity> lineas = subsistemaRepository.findByEstacion_IdOrderByOrdenAscNombreAsc(estacion.getId())
                .stream().filter(l -> Boolean.TRUE.equals(l.getStatus())).toList();
        Set<Long> conPar = new HashSet<>();
        equipoRepository.paraConfiguracion(estacion.getId()).stream()
                .filter(e -> Boolean.TRUE.equals(e.getStatus()) && e.esDelPar() && e.getSubsistema() != null)
                .forEach(e -> conPar.add(e.getSubsistema().getId()));
        SubsistemaEntity linea = lineas.stream().filter(l -> !conPar.contains(l.getId())).findFirst().orElse(null);
        if (linea == null) {
            int n = lineas.size() + 1;
            Set<String> usados = new HashSet<>();
            lineas.forEach(l -> usados.add(l.getNombre().toLowerCase()));
            while (usados.contains(("Línea " + n).toLowerCase())) {
                n++;
            }
            linea = subsistemaRepository.save(SubsistemaEntity.builder().estacion(estacion).nombre("Línea " + n)
                    .orden(n).build());
        }
        for (String rol : List.of(EquipoEntity.ROL_MOTOR, EquipoEntity.ROL_BOMBA)) {
            String base = (EquipoEntity.ROL_MOTOR.equals(rol) ? "Motor" : "Bomba") + " · " + linea.getNombre();
            String nombre = base;
            for (int i = 2; equipoRepository.activoPorNombre(estacion.getId(), nombre).isPresent(); i++) {
                nombre = base + " (" + i + ")";
            }
            Set<DisciplinaEntity> disciplinas = new HashSet<>();
            disciplinas.add(conjunto.getDisciplina());
            equipoRepository.save(EquipoEntity.builder()
                    .estacion(estacion)
                    .conjunto(conjunto)
                    .nombre(nombre)
                    .subsistema(linea)
                    .rolPar(rol)
                    // V74: el motor y la bomba nacen con el tipo por defecto de su papel en el conjunto.
                    .tipoEquipo(conjunto.tipoPorDefecto(rol))
                    .origen(EquipoEntity.ORIGEN_PRIMERA_VISITA)
                    .disciplinas(disciplinas)
                    .build());
        }
        log.info("Motor y bomba de «{}» creados en {} ({}) con la primera visita", conjunto.getNombre(),
                estacion.getNombre(), linea.getNombre());
        return linea;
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
                // V74: nace del tipo por defecto del conjunto, cuyos componentes ya se ven ahí.
                .tipoEquipo(conjunto.tipoPorDefecto(null))
                .build());
        log.info("Equipo «{}» creado en {} con la primera visita que marcó su conjunto", nombre, estacion.getNombre());
        return creado;
    }

    /** Equipos con su última lectura de horas. */
    public List<EquipoResponse> conUltimaLectura(List<EquipoEntity> equipos) {
        Map<Long, EquipoEntity> horometros = new HashMap<>();
        equipos.forEach(e -> horometros.put(e.getId(), equipoDeHoras(e)));
        Map<Long, LecturaHorasEntity> ultimas = ultimasLecturas(
                horometros.values().stream().map(EquipoEntity::getId).distinct().toList());
        return equipos.stream().map(e -> {
            LecturaHorasEntity l = ultimas.get(horometros.get(e.getId()).getId());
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

    /**
     * El equipo cuyo horómetro cuenta para este: la bomba de un par usa las horas de su motor (D25); los demás, las
     * suyas. Una bomba sin motor en su línea, las suyas.
     */
    public EquipoEntity equipoDeHoras(EquipoEntity equipo) {
        if (equipo == null || !EquipoEntity.ROL_BOMBA.equals(equipo.getRolPar()) || equipo.getSubsistema() == null) {
            return equipo;
        }
        return equipoRepository.conRolEnLinea(equipo.getEstacion().getId(), equipo.getSubsistema().getId(),
                EquipoEntity.ROL_MOTOR).stream().findFirst().orElse(equipo);
    }

    /** El otro equipo del par en su línea: la bomba de un motor o el motor de una bomba. */
    public java.util.Optional<EquipoEntity> parejaDe(EquipoEntity equipo) {
        if (!equipo.esDelPar() || equipo.getSubsistema() == null) {
            return java.util.Optional.empty();
        }
        return equipoRepository.conRolEnLinea(equipo.getEstacion().getId(), equipo.getSubsistema().getId(),
                EquipoEntity.ROL_MOTOR.equals(equipo.getRolPar()) ? EquipoEntity.ROL_BOMBA : EquipoEntity.ROL_MOTOR)
                .stream().findFirst();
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
