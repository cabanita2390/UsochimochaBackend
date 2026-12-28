package com.app.usochicamochabackend.fuel.application.service;

import com.app.usochicamochabackend.fuel.infrastructure.entity.FuelTypesEntity;
import com.app.usochicamochabackend.fuel.infrastructure.repository.FuelTypesRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

/** El gas se mide en m³ y lo demás en galones: aquí se decide qué cantidades se pueden sumar o comparar. */
@Component
@RequiredArgsConstructor
public class FuelUnidades {

    private static final String M3 = "M3";

    private final FuelTypesRepository fuelTypesRepository;

    public Set<Long> tiposEnM3() {
        return fuelTypesRepository.findAll().stream()
                .filter(t -> M3.equals(t.getUnidadMedida()))
                .map(FuelTypesEntity::getId)
                .collect(Collectors.toSet());
    }

    /** Un activo configurado en km/gal no se puede juzgar con un tanqueo en m³, ni al revés. */
    static boolean comparable(Long fuelTypeId, String unidadConsumo, Set<Long> tiposEnM3) {
        if (fuelTypeId == null || unidadConsumo == null) {
            return true;
        }
        return tiposEnM3.contains(fuelTypeId) == unidadConsumo.endsWith("_" + M3);
    }
}
