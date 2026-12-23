package com.app.usochicamochabackend.substation.web;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.CambioEstadoRequest;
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

    @PostMapping("/{id}/duplicar")
    @Operation(summary = "Duplicar tipo de equipo",
            description = "Crea «<nombre> (copia)» con los mismos componentes, repuestos confirmados, medidas, preventivo y "
                    + "rol; sin equipos.")
    public ResponseEntity<TipoEquipoResponse> duplicar(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tiposUseCase.duplicar(id, usuario(authentication)));
    }

    @PostMapping("/desde-conjunto")
    @Operation(summary = "Pasar a tipo (asistente)",
            description = "V74: crea un tipo de equipo con los elementos propios de esos conjuntos (con sus repuestos y "
                    + "medidas; un mismo nombre en dos disciplinas es un componente con las dos casillas) y se lo pone a "
                    + "sus equipos. Los elementos se quedan también en el conjunto para los celulares con la app anterior. "
                    + "Con simular=true solo responde lo que haría. 409 si ya hay un tipo con ese nombre.")
    public ResponseEntity<com.app.usochicamochabackend.substation.application.dto.PasarATipoResponse> pasarATipo(
            @RequestBody @Valid com.app.usochicamochabackend.substation.application.dto.PasarATipoRequest request,
            Authentication authentication) {
        var respuesta = tiposUseCase.pasarATipo(request, usuario(authentication));
        return Boolean.TRUE.equals(respuesta.simulado()) ? ResponseEntity.ok(respuesta)
                : ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    private UserPrincipal usuario(Authentication authentication) {
        return (UserPrincipal) authentication.getPrincipal();
    }
}
