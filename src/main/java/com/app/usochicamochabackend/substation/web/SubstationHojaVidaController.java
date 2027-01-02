package com.app.usochicamochabackend.substation.web;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.CambioEstadoRequest;
import com.app.usochicamochabackend.substation.application.dto.EquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.EquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaEquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaEstacionResponse;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaResumenEstacion;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaVisitaResponse;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
import com.app.usochicamochabackend.substation.application.dto.SubsistemaRequest;
import com.app.usochicamochabackend.substation.application.dto.SubsistemaResponse;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.UnirRepuestoRequest;
import com.app.usochicamochabackend.substation.application.port.SubstationEquiposUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationHojaVidaUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationPiezasEquipoUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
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

/**
 * Hoja de vida por estación (V55): equipos de cada instalación, repuestos «Por revisar» y la hoja de vida
 * que se arma con las visitas. Permisos en SecurityConfig: GET /equipos también el OPERARIO (caché del
 * móvil); GET /hoja-vida solo ADMIN y SUPERVISOR_OPERATIVO; escrituras solo ADMIN.
 */
@RestController
@RequestMapping("/api/v1/substation")
@RequiredArgsConstructor
@Tag(name = "Subestaciones - Hoja de vida", description = "Equipos por instalación, repuestos y hoja de vida de cada equipo.")
public class SubstationHojaVidaController {

    /** Lo que pide el móvil al cargar listas largas; más que esto se recorta. */
    private static final int TAMANO_MAXIMO = 500;

    private final SubstationEquiposUseCase equiposUseCase;
    private final SubstationHojaVidaUseCase hojaVidaUseCase;
    private final SubstationPiezasEquipoUseCase piezasUseCase;

    @GetMapping("/equipos")
    @Operation(summary = "Equipos activos de una disciplina",
            description = "Lo que guarda el móvil para preguntar «¿Cuál motor?» sin señal, con la última lectura de horas.")
    public ResponseEntity<List<EquipoResponse>> equiposDeDisciplina(@RequestParam String disciplina) {
        return ResponseEntity.ok(equiposUseCase.equiposDeDisciplina(disciplina));
    }

    @GetMapping("/equipos/configuracion")
    @Operation(summary = "Equipos para Configuración", description = "Todos, también los dados de baja; opcionalmente de una estación.")
    public ResponseEntity<List<EquipoResponse>> equiposParaConfiguracion(@RequestParam(required = false) Long estacionId) {
        return ResponseEntity.ok(equiposUseCase.equiposParaConfiguracion(estacionId));
    }

    @PostMapping("/equipos")
    @Operation(summary = "Crear equipo", description = "409 si ya hay un equipo activo con ese nombre en la estación.")
    public ResponseEntity<EquipoResponse> crearEquipo(@RequestBody @Valid EquipoRequest request, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(equiposUseCase.crearEquipo(request, usuario(authentication)));
    }

    @PutMapping("/equipos/{id}")
    @Operation(summary = "Editar equipo", description = "Estación, conjunto, nombre, disciplinas y ficha técnica.")
    public ResponseEntity<EquipoResponse> actualizarEquipo(@PathVariable Long id, @RequestBody @Valid EquipoRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(equiposUseCase.actualizarEquipo(id, request, usuario(authentication)));
    }

    @PatchMapping("/equipos/{id}/estado")
    @Operation(summary = "Dar de baja o reactivar equipo", description = "Nunca se borra: las visitas lo siguen mostrando.")
    public ResponseEntity<EquipoResponse> cambiarEstadoEquipo(@PathVariable Long id, @RequestBody @Valid CambioEstadoRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(equiposUseCase.cambiarEstadoEquipo(id, request.activa(), usuario(authentication)));
    }

    @GetMapping("/equipos/{id}/piezas")
    @Operation(summary = "Piezas solo de este equipo", description = "Las que tiene además de las de su tipo (V78).")
    public ResponseEntity<List<TipoEquipoResponse.Componente>> piezasDeEquipo(@PathVariable Long id) {
        return ResponseEntity.ok(piezasUseCase.deEquipo(id));
    }

    @PostMapping("/equipos/{id}/piezas")
    @Operation(summary = "Agregar una pieza solo a este equipo",
            description = "Sale en su visita, su hoja de vida y su F18; ningún otro equipo la ve y sigue recibiendo los cambios de "
                    + "su tipo. 409 si el equipo ya tiene una pieza con ese nombre.")
    public ResponseEntity<TipoEquipoResponse.Componente> crearPieza(@PathVariable Long id,
            @RequestBody @Valid TipoEquipoRequest.Componente request, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(piezasUseCase.crear(id, request, usuario(authentication)));
    }

    @PutMapping("/equipos/{id}/piezas/{piezaId}")
    @Operation(summary = "Editar una pieza solo de este equipo", description = "Los datos en null se dejan como estaban.")
    public ResponseEntity<TipoEquipoResponse.Componente> actualizarPieza(@PathVariable Long id, @PathVariable Long piezaId,
            @RequestBody @Valid TipoEquipoRequest.Componente request, Authentication authentication) {
        return ResponseEntity.ok(piezasUseCase.actualizar(id, piezaId, request, usuario(authentication)));
    }

    @DeleteMapping("/equipos/{id}/piezas/{piezaId}")
    @Operation(summary = "Quitar una pieza solo de este equipo",
            description = "Deja de preguntarse. Nunca se borra: las visitas que la registraron la siguen mostrando.")
    public ResponseEntity<Void> quitarPieza(@PathVariable Long id, @PathVariable Long piezaId, Authentication authentication) {
        piezasUseCase.quitar(id, piezaId, usuario(authentication));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/subsistemas")
    @Operation(summary = "Subsistemas de una estación", description = "Líneas de bombeo (D12), también las quitadas, con cuántos equipos tiene cada una.")
    public ResponseEntity<List<SubsistemaResponse>> subsistemas(@RequestParam Long estacionId) {
        return ResponseEntity.ok(equiposUseCase.subsistemas(estacionId));
    }

    @PostMapping("/subsistemas")
    @Operation(summary = "Crear subsistema", description = "409 si ya hay uno activo con ese nombre en la estación.")
    public ResponseEntity<SubsistemaResponse> crearSubsistema(@RequestBody @Valid SubsistemaRequest request, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(equiposUseCase.crearSubsistema(request, usuario(authentication)));
    }

    @PutMapping("/subsistemas/{id}")
    @Operation(summary = "Editar subsistema", description = "Nombre y orden; no se cambia de estación.")
    public ResponseEntity<SubsistemaResponse> actualizarSubsistema(@PathVariable Long id, @RequestBody @Valid SubsistemaRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(equiposUseCase.actualizarSubsistema(id, request, usuario(authentication)));
    }

    @PatchMapping("/subsistemas/{id}/estado")
    @Operation(summary = "Quitar o reactivar subsistema", description = "409 si tiene equipos activos. Nunca se borra.")
    public ResponseEntity<SubsistemaResponse> cambiarEstadoSubsistema(@PathVariable Long id, @RequestBody @Valid CambioEstadoRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(equiposUseCase.cambiarEstadoSubsistema(id, request.activa(), usuario(authentication)));
    }

    @PutMapping("/repuestos/{id}/unir")
    @Operation(summary = "Unir un repuesto con otro",
            description = "«Es "+ "\"Terminal de ojo 4/0\"" + "»: las visitas pasan al repuesto que queda y el unido se quita.")
    public ResponseEntity<RepuestoResponse> unirRepuesto(@PathVariable Long id, @RequestBody @Valid UnirRepuestoRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(equiposUseCase.unirRepuesto(id, request.destinoId(), usuario(authentication)));
    }

    @GetMapping("/hoja-vida")
    @Operation(summary = "Hoja de vida de una estación",
            description = "Cifras y tabla de equipos de la disciplina, con lo que necesita atención primero. Sin año: el actual.")
    public ResponseEntity<HojaVidaEstacionResponse> hojaVidaEstacion(@RequestParam Long estacionId,
            @RequestParam String disciplina, @RequestParam(required = false) Integer anio) {
        return ResponseEntity.ok(hojaVidaUseCase.hojaVidaEstacion(estacionId, disciplina, anio));
    }

    @GetMapping("/hoja-vida/estaciones")
    @Operation(summary = "Resumen de la hoja de vida de todas las estaciones",
            description = "Por cada estación con equipos de la disciplina: sus cifras, cuántos equipos necesitan atención y cuántos no tienen visitas en el año. Sin año: el actual.")
    public ResponseEntity<List<HojaVidaResumenEstacion>> resumenEstaciones(@RequestParam String disciplina,
            @RequestParam(required = false) Integer anio) {
        return ResponseEntity.ok(hojaVidaUseCase.resumenEstaciones(disciplina, anio));
    }

    @GetMapping("/hoja-vida/equipos/{id}")
    @Operation(summary = "Hoja de vida de un equipo", description = "«Necesita atención», cifras, elementos con su historia y repuestos.")
    public ResponseEntity<HojaVidaEquipoResponse> hojaVidaEquipo(@PathVariable Long id, @RequestParam String disciplina,
            @RequestParam(required = false) Integer anio) {
        return ResponseEntity.ok(hojaVidaUseCase.hojaVidaEquipo(id, disciplina, anio));
    }

    @GetMapping("/hoja-vida/equipos/{id}/visitas")
    @Operation(summary = "Visitas que tocaron un equipo",
            description = "De la más reciente a la más vieja. incluirOtras = también las de otras disciplinas (equipo compartido).")
    public ResponseEntity<Page<HojaVidaVisitaResponse>> visitasDeEquipo(@PathVariable Long id, @RequestParam String disciplina,
            @RequestParam(required = false) Integer anio,
            @RequestParam(defaultValue = "false") boolean soloHallazgo,
            @RequestParam(defaultValue = "false") boolean incluirOtras,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageRequest pagina = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(TAMANO_MAXIMO, size)));
        return ResponseEntity.ok(hojaVidaUseCase.visitasDeEquipo(id, disciplina, anio, soloHallazgo, incluirOtras, pagina));
    }

    private UserPrincipal usuario(Authentication authentication) {
        return (UserPrincipal) authentication.getPrincipal();
    }
}
