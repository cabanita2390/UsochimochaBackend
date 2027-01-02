package com.app.usochicamochabackend.machine.application.dto;

import com.app.usochicamochabackend.common.text.InputTextNormalizer;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * El horómetro no se recibe aquí: lo fija la inspección diaria (o su corrección en
 * PATCH /inspection/machine/{id}/hour-meter). Los textos caben en VARCHAR(255) (V1).
 */
public record MachineRequest(
        @NotBlank(message = "El nombre de la máquina es obligatorio")
        @Size(max = 255, message = "El nombre admite máximo 255 caracteres") String name,
        @Size(max = 255, message = "«Pertenece a» admite máximo 255 caracteres") String belongsTo,
        @Size(max = 255, message = "El modelo admite máximo 255 caracteres") String model,
        LocalDate soat,
        @Size(max = 255, message = "La marca admite máximo 255 caracteres") String brand,
        LocalDate runt,
        @Size(max = 255, message = "El número de motor admite máximo 255 caracteres") String numEngine,
        @Size(max = 255, message = "El número interno admite máximo 255 caracteres") String numInterIdentification) {
    public MachineRequest normalized() {
        return new MachineRequest(
                InputTextNormalizer.normalizeTitleWords(name),
                InputTextNormalizer.normalizeTitleWords(belongsTo),
                InputTextNormalizer.normalizeTitleWords(model),
                soat,
                InputTextNormalizer.normalizeTitleWords(brand),
                runt,
                InputTextNormalizer.normalizeIdCode(numEngine),
                InputTextNormalizer.normalizeIdCode(numInterIdentification));
    }
}
