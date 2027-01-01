package com.app.usochicamochabackend.substation.web;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.CambioEstadoRequest;
import com.app.usochicamochabackend.substation.application.dto.MotivoRetrasoRequest;
import com.app.usochicamochabackend.substation.application.dto.MotivoRetrasoResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationMotivoRetrasoUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/substation/motivos-retraso")
@RequiredArgsConstructor
@Tag(name = "Subestaciones - Motivos de retraso", description = "Lista de «¿Por qué no se hizo a tiempo?» para las citas vencidas.")
public class SubstationMotivoRetrasoController {

    private final SubstationMotivoRetrasoUseCase motivoRetrasoUseCase;

    @GetMapping
    @Operation(summary = "Listar motivos de retraso",
            description = "Por defecto solo los activos, en su orden (lo que usa el móvil). incluirInactivos=true para Configuración.")
    public ResponseEntity<List<MotivoRetrasoResponse>> listar(@RequestParam(defaultValue = "false") boolean incluirInactivos) {
        return ResponseEntity.ok(motivoRetrasoUseCase.listar(incluirInactivos));
    }

    @PostMapping
    @Operation(summary = "Crear motivo de retraso", description = "409 si ya hay uno activo con ese nombre.")
    public ResponseEntity<MotivoRetrasoResponse> crear(@RequestBody @Valid MotivoRetrasoRequest request, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(motivoRetrasoUseCase.crear(request, usuario(authentication)));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Editar motivo de retraso", description = "Nombre y orden. 409 si el nombre lo usa otro activo.")
    public ResponseEntity<MotivoRetrasoResponse> actualizar(
            @PathVariable Long id, @RequestBody @Valid MotivoRetrasoRequest request, Authentication authentication) {
        return ResponseEntity.ok(motivoRetrasoUseCase.actualizar(id, request, usuario(authentication)));
    }

    @PatchMapping("/{id}/estado")
    @Operation(summary = "Quitar o reactivar motivo de retraso", description = "Soft-delete: las visitas que lo usaron lo conservan.")
    public ResponseEntity<MotivoRetrasoResponse> cambiarEstado(
            @PathVariable Long id, @RequestBody @Valid CambioEstadoRequest request, Authentication authentication) {
        return ResponseEntity.ok(motivoRetrasoUseCase.cambiarEstado(id, request.activa(), usuario(authentication)));
    }

    private UserPrincipal usuario(Authentication authentication) {
        return (UserPrincipal) authentication.getPrincipal();
    }
}
