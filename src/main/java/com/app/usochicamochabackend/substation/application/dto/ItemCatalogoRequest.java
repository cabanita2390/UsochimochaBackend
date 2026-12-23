package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Set;

/** Alta o edición de un conjunto o de un elemento (Configuración). */
public record ItemCatalogoRequest(
        @Schema(description = "Nombre (único por disciplina)", example = "Variador de velocidad")
        @NotBlank @Size(max = 200) String nombre,

        @Schema(description = "Código de disciplina existente en mant_disciplina", example = "ELECTRICO")
        @NotBlank String disciplina,

        @Schema(description = "Solo conjuntos: código del ícono del móvil (uno de ICONOS); null = genérico. Los elementos lo ignoran.",
                example = "GABINETE")
        String icono,

        @Schema(description = "Solo conjuntos: varios equipos por instalación (Motores, Gabinete de potencia). null = no se cambia")
        Boolean variosEquipos,

        @Schema(description = "Solo conjuntos: sus equipos registran horas de funcionamiento. null = no se cambia")
        Boolean llevaHoras,

        @Schema(description = "Solo al editar un conjunto: la versión que se vio al abrirlo. Si otra persona guardó después, "
                + "responde 409 en vez de borrar lo suyo. null = no se revisa (clientes anteriores)", example = "3")
        Integer version,

        @Schema(description = "Solo conjuntos: por par motor-bomba (V61): se marca la línea y cada elemento va al motor, a la "
                + "bomba o a los dos. Implica varios equipos por instalación. null = no se cambia")
        Boolean esPar,
        @Schema(description = "Solo conjuntos (V74): tipo de equipo de los equipos que nacen con la primera visita; sus "
                + "componentes se ven en el conjunto. En un conjunto por par es el del motor (rol MOTOR). "
                + "null = no se cambia; 0 = ninguno", example = "2")
        Long tipoEquipoId,
        @Schema(description = "Solo conjuntos por par (V74): tipo de la bomba que nace con la primera visita (rol BOMBA). "
                + "null = no se cambia; 0 = ninguno", example = "3")
        Long tipoEquipoBombaId
) {
    /** Sin tipo por defecto de la bomba: no se cambia. */
    public ItemCatalogoRequest(String nombre, String disciplina, String icono, Boolean variosEquipos, Boolean llevaHoras,
            Integer version, Boolean esPar, Long tipoEquipoId) {
        this(nombre, disciplina, icono, variosEquipos, llevaHoras, version, esPar, tipoEquipoId, null);
    }
    /** Sin tipo por defecto (clientes anteriores a V74): no se cambia. */
    public ItemCatalogoRequest(String nombre, String disciplina, String icono, Boolean variosEquipos, Boolean llevaHoras,
            Integer version, Boolean esPar) {
        this(nombre, disciplina, icono, variosEquipos, llevaHoras, version, esPar, null, null);
    }
    /** Sin par motor-bomba (clientes anteriores a V61): no se cambia. */
    public ItemCatalogoRequest(String nombre, String disciplina, String icono, Boolean variosEquipos, Boolean llevaHoras,
            Integer version) {
        this(nombre, disciplina, icono, variosEquipos, llevaHoras, version, null, null, null);
    }

    /** Sin versión (clientes anteriores a la página por conjunto): no se revisa. */
    public ItemCatalogoRequest(String nombre, String disciplina, String icono, Boolean variosEquipos, Boolean llevaHoras) {
        this(nombre, disciplina, icono, variosEquipos, llevaHoras, null, null, null, null);
    }

    /** Sin datos de equipos (clientes anteriores a la hoja de vida): no los cambia. */
    public ItemCatalogoRequest(String nombre, String disciplina, String icono) {
        this(nombre, disciplina, icono, null, null, null, null, null, null);
    }

    /**
     * Íconos que conocen la web y el móvil. Agregar uno exige dibujarlo en los dos. BOMBA y VALVULA son de
     * Electromecánico: un móvil anterior que no los conoce dibuja el ícono por el nombre del conjunto.
     */
    public static final Set<String> ICONOS = Set.of(
            "SUBESTACION", "GABINETE", "RED_MT", "GENERADOR", "ILUMINACION", "MOTOR",
            "TRANSFORMADOR", "POSTE", "SENSOR", "CONTROL", "ENERGIA", "BOMBA", "VALVULA");

    /** Sin ícono (crear y editar elementos, clientes anteriores). */
    public ItemCatalogoRequest(String nombre, String disciplina) {
        this(nombre, disciplina, null, null, null, null, null);
    }
}
