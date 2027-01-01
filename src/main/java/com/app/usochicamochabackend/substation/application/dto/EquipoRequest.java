package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Crear o editar un equipo (Configuración › Equipos). La ficha técnica es opcional. */
public record EquipoRequest(
        @Schema(example = "8") @NotNull Long estacionId,
        @Schema(example = "7") @NotNull Long conjuntoId,
        @Schema(example = "Motor eléctrico 3") @NotBlank @Size(max = 200) String nombre,
        @Schema(description = "Disciplinas que lo ven (la del conjunto siempre va); un motor: ELECTRICO y ELECTROMECANICO")
        List<String> disciplinas,
        @Size(max = 60) String codigo,
        @Size(max = 120) String marca,
        @Size(max = 120) String modelo,
        @Size(max = 120) String potencia,
        @Size(max = 120) String serie,
        Integer anioAdquisicion,
        @Schema(description = "null = no se sabe") Boolean tieneManual,
        @Size(max = 120) String cargoResponsable,
        @Size(max = 500) String observaciones,
        Integer orden,
        @Schema(description = "Otros conjuntos donde aparece (D10), además del de origen: el Motor 1 de «Motores» "
                + "también en «Motor» de Electromecánico. Su disciplina se agrega sola. null = no se cambian (clientes anteriores); "
                + "lista vacía = solo el de origen")
        List<Long> otrosConjuntoIds,
        @Schema(description = "Subsistema (línea de bombeo) de la estación, D12; null = ninguno", example = "3")
        Long subsistemaId,
        @Schema(description = "Papel en el par motor-bomba de su línea (V61): MOTOR o BOMBA; vacío = ninguno; "
                + "null = no se cambia (clientes anteriores). Necesita subsistema; uno de cada papel por línea", example = "MOTOR")
        String rolPar,
        @Schema(description = "Clase de máquina (V61): sus componentes y su preventivo salen en la ficha F18. "
                + "null = no se cambia; 0 = sin tipo", example = "2")
        Long tipoEquipoId,
        @Schema(description = "Dónde está el manual (F18, V61). null = no se cambia; vacío = se borra",
                example = "Copia magnética (Mantenimiento)") @Size(max = 200) String ubicacionManual,
        @Schema(description = "V74: componentes de su tipo que este equipo no tiene (ids de componente). null = no se "
                + "cambian; vacía = tiene todo lo de su tipo") List<Long> componentesQuitados
) {
    /** Sin excepciones de la plantilla (clientes anteriores a V74): no se cambian. */
    public EquipoRequest(Long estacionId, Long conjuntoId, String nombre, List<String> disciplinas, String codigo,
            String marca, String modelo, String potencia, String serie, Integer anioAdquisicion, Boolean tieneManual,
            String cargoResponsable, String observaciones, Integer orden, List<Long> otrosConjuntoIds, Long subsistemaId,
            String rolPar, Long tipoEquipoId, String ubicacionManual) {
        this(estacionId, conjuntoId, nombre, disciplinas, codigo, marca, modelo, potencia, serie, anioAdquisicion,
                tieneManual, cargoResponsable, observaciones, orden, otrosConjuntoIds, subsistemaId, rolPar, tipoEquipoId,
                ubicacionManual, null);
    }
    /** Sin tipo de equipo ni ubicación del manual (clientes anteriores a V61): no se cambian. */
    public EquipoRequest(Long estacionId, Long conjuntoId, String nombre, List<String> disciplinas, String codigo,
            String marca, String modelo, String potencia, String serie, Integer anioAdquisicion, Boolean tieneManual,
            String cargoResponsable, String observaciones, Integer orden, List<Long> otrosConjuntoIds, Long subsistemaId,
            String rolPar) {
        this(estacionId, conjuntoId, nombre, disciplinas, codigo, marca, modelo, potencia, serie, anioAdquisicion,
                tieneManual, cargoResponsable, observaciones, orden, otrosConjuntoIds, subsistemaId, rolPar, null, null, null);
    }

    /** Sin papel en el par (clientes anteriores a V61): no se cambia. */
    public EquipoRequest(Long estacionId, Long conjuntoId, String nombre, List<String> disciplinas, String codigo,
            String marca, String modelo, String potencia, String serie, Integer anioAdquisicion, Boolean tieneManual,
            String cargoResponsable, String observaciones, Integer orden, List<Long> otrosConjuntoIds, Long subsistemaId) {
        this(estacionId, conjuntoId, nombre, disciplinas, codigo, marca, modelo, potencia, serie, anioAdquisicion,
                tieneManual, cargoResponsable, observaciones, orden, otrosConjuntoIds, subsistemaId, null, null, null, null);
    }

    /** Sin conjuntos compartidos ni subsistema (clientes anteriores a V59): esos datos no se tocan. */
    public EquipoRequest(Long estacionId, Long conjuntoId, String nombre, List<String> disciplinas, String codigo,
            String marca, String modelo, String potencia, String serie, Integer anioAdquisicion, Boolean tieneManual,
            String cargoResponsable, String observaciones, Integer orden) {
        this(estacionId, conjuntoId, nombre, disciplinas, codigo, marca, modelo, potencia, serie, anioAdquisicion,
                tieneManual, cargoResponsable, observaciones, orden, null, null, null, null, null, null);
    }
}
