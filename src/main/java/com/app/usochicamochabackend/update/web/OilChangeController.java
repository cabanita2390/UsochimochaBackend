package com.app.usochicamochabackend.update.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.app.usochicamochabackend.update.application.dto.*;
import com.app.usochicamochabackend.update.application.port.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.app.usochicamochabackend.update.application.service.ReintentoMovil;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

@RestController
@RequestMapping({"/api/oil-changes", "/api/v1/oil-changes"})
@RequiredArgsConstructor
@Tag(name = "Oil Changes", description = "Operations related to motor and hydraulic oil changes")
public class OilChangeController {

    private final GetConsolidateHydraulicAndMotorOilAllMachinesUseCase getConsolidateHydraulicAndMotorOilAllMachines;
    private final PerformMotorOilChangeUseCase performMotorOilChange;
    private final PerformHydraulicChangeUseCase performHydraulicChange;
    private final ManageMachineOilChangeHistoryUseCase manageMachineOilChangeHistoryUseCase;

    @GetMapping("/consolidated")
    @Operation(summary = "Get consolidated motor and hydraulic oil for all machines")
    public List<ConsolidateHydraulicAndMotorOilDTO> getAllConsolidated() {
        return getConsolidateHydraulicAndMotorOilAllMachines.getConsolidateHydraulicAndMotorOilAllMachines();
    }

    @PostMapping("/motor")
    @Operation(summary = "Register a motor oil change")
    public PerformChangeMotorOilResponse performMotorOilChange(@RequestBody PerformChangeMotorOilRequest request) {
        try {
            return performMotorOilChange.performMotorOilChange(request);
        } catch (DataIntegrityViolationException e) {
            // Dos envíos simultáneos del mismo cambio (reintento del móvil): el segundo choca con el
            // índice único de uuid_cliente. Se responde con el que quedó registrado.
            return performMotorOilChange.motorYaRegistrado(ReintentoMovil.uuidCliente(request.uuidCliente()))
                    .orElseThrow(() -> e);
        }
    }

    @PostMapping("/hydraulic")
    @Operation(summary = "Register a hydraulic oil change")
    public PerformChangeHydraulicOilResponse performHydraulicOilChange(@RequestBody PerformChangeHydraulicOilRequest request) {
        try {
            return performHydraulicChange.performChangeHydraulicOil(request);
        } catch (DataIntegrityViolationException e) {
            return performHydraulicChange.hidraulicoYaRegistrado(ReintentoMovil.uuidCliente(request.uuidCliente()))
                    .orElseThrow(() -> e);
        }
    }

    @GetMapping("/machine/{machineId}/history")
    @Operation(
            summary = "Historial de cambios de aceite de una máquina",
            description = "tipo debe ser MOTOR o HYDRAULIC. Devuelve todos los registros activos ordenados por fecha DESC.")
    public ResponseEntity<List<MachineOilChangeHistoryDTO>> getHistory(
            @PathVariable Long machineId, @RequestParam String tipo) {
        return ResponseEntity.ok(manageMachineOilChangeHistoryUseCase.obtenerHistorial(machineId, tipo));
    }

    @PutMapping("/{id}")
    @Operation(
            summary = "Corregir un cambio de aceite de maquinaria ya registrado",
            description = "Actualiza cualquier registro del historial (no solo el más reciente), en caso de error de captura. El tipo (motor/hidráulico) del registro no cambia.")
    public ResponseEntity<Void> actualizar(@PathVariable Long id, @RequestBody PerformChangeMotorOilRequest request) {
        manageMachineOilChangeHistoryUseCase.actualizarCambioAceite(id, request);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Eliminar un cambio de aceite de maquinaria (soft-delete)")
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        manageMachineOilChangeHistoryUseCase.eliminarCambioAceite(id);
        return ResponseEntity.noContent().build();
    }
}