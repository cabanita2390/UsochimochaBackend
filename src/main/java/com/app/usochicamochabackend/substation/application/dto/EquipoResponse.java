package com.app.usochicamochabackend.substation.application.dto;

import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

/** Un equipo de una instalación, con su ficha técnica y su última lectura de horas. */
public record EquipoResponse(
        @Schema(example = "31") Long id,
        Long estacionId,
        @Schema(example = "Ayalas") String estacionNombre,
        Long conjuntoId,
        @Schema(example = "Motores") String conjuntoNombre,
        @Schema(example = "Motor eléctrico 3") String nombre,
        @Schema(description = "SCRIPT, ADMIN o PRIMERA_VISITA") String origen,
        @Schema(description = "Disciplinas que lo ven; más de una = equipo compartido") List<String> disciplinas,
        @Schema(description = "Sus visitas registran horas (lo pide alguno de sus conjuntos)") Boolean llevaHoras,
        String codigo,
        String marca,
        String modelo,
        String potencia,
        String serie,
        Integer anioAdquisicion,
        Boolean tieneManual,
        String cargoResponsable,
        String observaciones,
        Integer orden,
        Boolean activo,
        @Schema(description = "Última lectura de horas; null si nunca se ha leído") Integer ultimaLecturaHoras,
        LocalDate ultimaLecturaFecha,
        @Schema(description = "La última lectura no cuadra con la anterior (menor, o más horas de las que caben): revisar")
        Boolean ultimaLecturaSospechosa,
        @Schema(description = "Todos los conjuntos donde aparece (D10), el de origen incluido. El móvil busca aquí, no en conjuntoId")
        List<Long> conjuntoIds,
        @Schema(description = "Subsistema (línea de bombeo), D12; null si no es de una línea") Long subsistemaId,
        @Schema(example = "Subsistema 1") String subsistemaNombre,
        @Schema(description = "MOTOR o BOMBA en el par de su línea (V61); null si no es de un par. La bomba lleva las "
                + "horas de su motor") String rolPar,
        @Schema(description = "Clase de máquina (V61); null = sin tipo (componentes y preventivo vacíos en el F18)")
        Long tipoEquipoId,
        @Schema(example = "Bomba de eje horizontal") String tipoEquipoNombre,
        @Schema(description = "Dónde está el manual (F18)") String ubicacionManual,
        @Schema(description = "V74: componentes de su tipo que este equipo no tiene (ids de componente). El celular no "
                + "le pregunta los elementos que vienen de ellos") List<Long> componentesQuitados
) {
    public static EquipoResponse fromEntity(EquipoEntity e, Integer ultimaLecturaHoras, LocalDate ultimaLecturaFecha) {
        return fromEntity(e, ultimaLecturaHoras, ultimaLecturaFecha, false);
    }

    public static EquipoResponse fromEntity(EquipoEntity e, Integer ultimaLecturaHoras, LocalDate ultimaLecturaFecha,
            boolean ultimaLecturaSospechosa) {
        return new EquipoResponse(e.getId(), e.getEstacion().getId(), e.getEstacion().getNombre(),
                e.getConjunto().getId(), e.getConjunto().getNombre(), e.getNombre(), e.getOrigen(),
                e.getDisciplinas().stream().map(DisciplinaEntity::getCodigo).sorted().toList(),
                e.llevaHoras(),
                e.getCodigo(), e.getMarca(), e.getModelo(), e.getPotencia(), e.getSerie(), e.getAnioAdquisicion(),
                e.getTieneManual(), e.getCargoResponsable(), e.getObservaciones(), e.getOrden(), e.getStatus(),
                ultimaLecturaHoras, ultimaLecturaFecha, ultimaLecturaSospechosa,
                e.conjuntosVigentes().stream().map(ConjuntoEntity::getId).sorted().toList(),
                e.getSubsistema() != null ? e.getSubsistema().getId() : null,
                e.getSubsistema() != null ? e.getSubsistema().getNombre() : null,
                e.getRolPar(),
                e.getTipoEquipo() != null ? e.getTipoEquipo().getId() : null,
                e.getTipoEquipo() != null ? e.getTipoEquipo().getNombre() : null,
                e.getUbicacionManual(),
                e.getComponentesQuitados().stream().sorted().toList());
    }

    /**
     * La misma ficha vista desde otro conjunto (D10): el Motor 1 de Eléctrico «Motores» sale en Electromecánico con
     * su «Grupo motor-bomba». Sin conjunto, queda igual.
     */
    public EquipoResponse enConjunto(ConjuntoEntity c) {
        if (c == null || c.getId().equals(conjuntoId)) {
            return this;
        }
        return new EquipoResponse(id, estacionId, estacionNombre, c.getId(), c.getNombre(), nombre, origen, disciplinas,
                llevaHoras, codigo, marca, modelo, potencia, serie, anioAdquisicion, tieneManual, cargoResponsable,
                observaciones, orden, activo, ultimaLecturaHoras, ultimaLecturaFecha, ultimaLecturaSospechosa, conjuntoIds,
                subsistemaId, subsistemaNombre, rolPar, tipoEquipoId, tipoEquipoNombre, ubicacionManual, componentesQuitados);
    }

    /** ¿Lo ven varias disciplinas? (un motor en Eléctrico y Electromecánico). */
    public boolean compartido() {
        return disciplinas != null && disciplinas.size() > 1;
    }
}
