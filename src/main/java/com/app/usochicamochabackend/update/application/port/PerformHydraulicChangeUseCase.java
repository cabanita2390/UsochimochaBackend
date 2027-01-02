package com.app.usochicamochabackend.update.application.port;

import com.app.usochicamochabackend.update.application.dto.PerformChangeHydraulicOilRequest;
import com.app.usochicamochabackend.update.application.dto.PerformChangeHydraulicOilResponse;
import com.app.usochicamochabackend.update.application.dto.PerformChangeMotorOilRequest;
import com.app.usochicamochabackend.update.application.dto.PerformChangeMotorOilResponse;

public interface PerformHydraulicChangeUseCase {
    PerformChangeHydraulicOilResponse performChangeHydraulicOil(PerformChangeHydraulicOilRequest request);

    /** El cambio hidráulico que el móvil ya envió con este UUID, si existe. */
    java.util.Optional<PerformChangeHydraulicOilResponse> hidraulicoYaRegistrado(String uuidCliente);
}