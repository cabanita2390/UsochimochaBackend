package com.app.usochicamochabackend.substation.web;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.ConfirmarRepuestoRequest;
import com.app.usochicamochabackend.substation.application.dto.PorRevisarResponse;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationPorRevisarUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/substation")
@RequiredArgsConstructor
@Tag(name = "Subestaciones - Por revisar", description = "Lo que los operarios escribieron a mano en el celular (V61).")
public class SubstationPorRevisarController {

    private final SubstationPorRevisarUseCase porRevisarUseCase;

    @GetMapping("/por-revisar")
    @Operation(summary = "Lo que falta revisar",
            description = "Elementos y repuestos agregados con «Otro» y críticos escritos sin ver. Sin disciplina, todas.")
    public ResponseEntity<PorRevisarResponse> listar(@RequestParam(required = false) String disciplina) {
        return ResponseEntity.ok(porRevisarUseCase.listar(disciplina));
    }

    @PatchMapping("/ejecuciones/{id}/critico-otro/visto")
    @Operation(summary = "Marcar visto el crítico escrito de una visita",
            description = "Sale de «Por revisar». 400 si la visita no tiene crítico escrito.")
    public ResponseEntity<Void> marcarCriticoVisto(@PathVariable Long id, Authentication authentication) {
        porRevisarUseCase.marcarCriticoVisto(id, (UserPrincipal) authentication.getPrincipal());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/repuestos/{id}/confirmar")
    @Operation(summary = "Confirmar un repuesto escrito con «Otro»",
            description = "Sale de «Por revisar», con el nombre corregido si viene y, con cambiarVidaUtil, su vida útil (recalcula el próximo cambio de las visitas que lo usaron). 409 si ya hay uno con ese nombre.")
    public ResponseEntity<RepuestoResponse> confirmarRepuesto(@PathVariable Long id,
            @RequestBody(required = false) @Valid ConfirmarRepuestoRequest request, Authentication authentication) {
        return ResponseEntity.ok(porRevisarUseCase.confirmarRepuesto(id,
                request == null ? new ConfirmarRepuestoRequest(null) : request, (UserPrincipal) authentication.getPrincipal()));
    }

    @PatchMapping("/conjunto-elementos/{id}/confirmar")
    @Operation(summary = "Confirmar un elemento escrito con «Otro»", description = "Queda en su conjunto y sale de «Por revisar».")
    public ResponseEntity<Void> confirmarElemento(@PathVariable Long id, Authentication authentication) {
        porRevisarUseCase.confirmarElemento(id, (UserPrincipal) authentication.getPrincipal());
        return ResponseEntity.noContent().build();
    }
}
