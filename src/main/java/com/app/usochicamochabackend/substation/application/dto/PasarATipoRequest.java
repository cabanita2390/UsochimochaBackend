package com.app.usochicamochabackend.substation.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Asistente «Pasar a tipo» (V74, D4): crea un tipo de equipo con los elementos propios de uno o varios conjuntos (un
 * motor que está en Eléctrico «Motores» y en Electromecánico «Motor») y se lo pone a sus equipos. Los elementos se
 * quedan también en el conjunto mientras haya celulares con la app anterior (D5).
 */
public record PasarATipoRequest(
        @Schema(description = "Conjuntos de donde se toman los elementos (uno por disciplina, normalmente)", example = "[7, 21]")
        @NotEmpty List<Long> conjuntoIds,
        @Schema(example = "Motor WEG 150 HP") @NotBlank @Size(max = 120) String nombre,
        @Schema(description = "MOTOR o BOMBA en un conjunto por par: solo toma lo de ese destino y los equipos de ese papel; "
                + "VALVULA o vacío fuera del par", example = "MOTOR") String rol,
        @Schema(description = "Elementos que pasan (ids de elemento). null = todos menos los de paso propio y las piezas "
                + "únicas del par, que son de la línea y se quedan en el conjunto") List<Long> elementoIds,
        @Schema(description = "Equipos que toman el tipo. null = los activos de esos conjuntos que aún no tienen tipo "
                + "(en un par, los de ese papel)") List<Long> equipoIds,
        @Schema(description = "Además, que los equipos que nazcan en la primera visita de esos conjuntos sean de este tipo "
                + "(no aplica en conjuntos por par)") Boolean porDefecto,
        @Schema(description = "true = solo muestra lo que haría, sin guardar nada") Boolean simular
) {
}
