package com.app.usochicamochabackend.substation.web;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.CambioEstadoRequest;
import com.app.usochicamochabackend.substation.application.dto.ListaRepuestosRequest;
import com.app.usochicamochabackend.substation.application.dto.ListaRepuestosResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationListasRepuestosUseCase;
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
@RequestMapping("/api/v1/substation/listas-repuestos")
@RequiredArgsConstructor
@Tag(name = "Subestaciones - Listas de repuestos", description = "Repuestos compartidos por varios elementos (V61).")
public class SubstationListasRepuestosController {

    private final SubstationListasRepuestosUseCase listasUseCase;

    @GetMapping
    @Operation(summary = "Listas de repuestos de una disciplina", description = "Con sus repuestos y los elementos que la usan.")
    public ResponseEntity<List<ListaRepuestosResponse>> listar(@RequestParam String disciplina,
            @RequestParam(defaultValue = "false") boolean incluirInactivas) {
        return ResponseEntity.ok(listasUseCase.listar(disciplina, incluirInactivas));
    }

    @PostMapping
    @Operation(summary = "Crear lista de repuestos", description = "409 si ya hay una activa con ese nombre en la disciplina.")
    public ResponseEntity<ListaRepuestosResponse> crear(@RequestBody @Valid ListaRepuestosRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(listasUseCase.crear(request, usuario(authentication)));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Editar lista de repuestos",
            description = "Nombre y repuestos (reemplaza la lista; lo que no venga se quita). Al cambiar la vida útil de un "
                    + "repuesto se recalcula el próximo cambio de las visitas que lo usaron.")
    public ResponseEntity<ListaRepuestosResponse> actualizar(@PathVariable Long id,
            @RequestBody @Valid ListaRepuestosRequest request, Authentication authentication) {
        return ResponseEntity.ok(listasUseCase.actualizar(id, request, usuario(authentication)));
    }

    @PatchMapping("/{id}/estado")
    @Operation(summary = "Quitar o reactivar lista de repuestos", description = "409 al quitar una que todavía usa algún elemento.")
    public ResponseEntity<ListaRepuestosResponse> cambiarEstado(@PathVariable Long id,
            @RequestBody @Valid CambioEstadoRequest request, Authentication authentication) {
        return ResponseEntity.ok(listasUseCase.cambiarEstado(id, request.activa(), usuario(authentication)));
    }

    private UserPrincipal usuario(Authentication authentication) {
        return (UserPrincipal) authentication.getPrincipal();
    }
}
