package com.app.usochicamochabackend.substation.web;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.CambioEstadoRequest;
import com.app.usochicamochabackend.substation.application.dto.RepuestoDesdeTipoRequest;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationTiposEquipoUseCase;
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
@RequestMapping("/api/v1/substation/tipos-equipo")
@RequiredArgsConstructor
@Tag(name = "Subestaciones - Tipos de equipo", description = "Clases de máquina: componentes y preventivo de la ficha F18 (V61).")
public class SubstationTiposEquipoController {

    private final SubstationTiposEquipoUseCase tiposUseCase;

    @GetMapping
    @Operation(summary = "Tipos de equipo", description = "Con componentes y preventivo vigentes. Por defecto solo los activos.")
    public ResponseEntity<List<TipoEquipoResponse>> listar(@RequestParam(defaultValue = "false") boolean incluirInactivos) {
        return ResponseEntity.ok(tiposUseCase.listar(incluirInactivos));
    }

    @PostMapping
    @Operation(summary = "Crear tipo de equipo", description = "409 si ya hay uno activo con ese nombre.")
    public ResponseEntity<TipoEquipoResponse> crear(@RequestBody @Valid TipoEquipoRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tiposUseCase.crear(request, usuario(authentication)));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Editar tipo de equipo",
            description = "Nombre, componentes y preventivo (cada lista reemplaza la anterior; null = no se cambia).")
    public ResponseEntity<TipoEquipoResponse> actualizar(@PathVariable Long id,
            @RequestBody @Valid TipoEquipoRequest request, Authentication authentication) {
        return ResponseEntity.ok(tiposUseCase.actualizar(id, request, usuario(authentication)));
    }

    @PatchMapping("/{id}/estado")
    @Operation(summary = "Quitar o reactivar tipo de equipo", description = "409 al quitar uno que tiene algún equipo activo.")
    public ResponseEntity<TipoEquipoResponse> cambiarEstado(@PathVariable Long id,
            @RequestBody @Valid CambioEstadoRequest request, Authentication authentication) {
        return ResponseEntity.ok(tiposUseCase.cambiarEstado(id, request.activa(), usuario(authentication)));
    }

    @PostMapping("/{id}/repuestos")
    @Operation(summary = "Crear un repuesto desde un componente del tipo",
            description = "Lo agrega al elemento del conjunto (o a su lista compartida) sin tocar los demás, y sale en el "
                    + "paso «Repuestos» del móvil cuando baje el catálogo. Uno quitado o «Por revisar» con la misma "
                    + "referencia se reutiliza. 409 si ya es repuesto de ese elemento; 400 si la disciplina no usa repuestos.")
    public ResponseEntity<RepuestoResponse> crearRepuesto(@PathVariable Long id,
            @RequestBody @Valid RepuestoDesdeTipoRequest request, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tiposUseCase.crearRepuesto(id, request, usuario(authentication)));
    }

    private UserPrincipal usuario(Authentication authentication) {
        return (UserPrincipal) authentication.getPrincipal();
    }
}
