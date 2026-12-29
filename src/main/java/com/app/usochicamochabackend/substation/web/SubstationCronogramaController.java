package com.app.usochicamochabackend.substation.web;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.AniosCronogramaResponse;
import com.app.usochicamochabackend.substation.application.dto.AsignacionResultado;
import com.app.usochicamochabackend.substation.application.dto.AsignarCitasRequest;
import com.app.usochicamochabackend.substation.application.dto.CambiarSemanaRequest;
import com.app.usochicamochabackend.substation.application.dto.ComentarioRequest;
import com.app.usochicamochabackend.substation.application.dto.CopiarAnioRequest;
import com.app.usochicamochabackend.substation.application.dto.CronogramaCambioResponse;
import com.app.usochicamochabackend.substation.application.dto.CronogramaResponse;
import com.app.usochicamochabackend.substation.application.dto.DescarteResultado;
import com.app.usochicamochabackend.substation.application.dto.PublicacionResponse;
import com.app.usochicamochabackend.substation.application.dto.PublicacionResultado;
import com.app.usochicamochabackend.substation.application.dto.ResumenBorradorResponse;
import com.app.usochicamochabackend.substation.application.dto.SolicitudPublicacionRequest;
import com.app.usochicamochabackend.substation.application.dto.SolicitudPublicacionResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationCronogramaUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/substation/cronograma")
@RequiredArgsConstructor
@Tag(name = "Subestaciones - Cronograma", description = "Cronograma anual editable: borrador → publicación al móvil.")
public class SubstationCronogramaController {

    private final SubstationCronogramaUseCase cronogramaUseCase;

    @GetMapping
    @Operation(summary = "Cronograma anual (grilla estación × mes)",
            description = "Citas BORRADOR y PUBLICADA del año (nunca RETIRADA ni de estaciones inactivas), con su "
                    + "primera ejecución; estado de publicación (última publicación, borrador, puedeDeshacer) y "
                    + "anioActual/mesActual del servidor para saber qué meses están cerrados. disciplina es "
                    + "opcional y solo filtra las citas; el borrador se cuenta completo.")
    public ResponseEntity<CronogramaResponse> obtenerCronograma(
            @RequestParam Integer anio,
            @RequestParam(required = false) String disciplina, Authentication authentication) {
        return ResponseEntity.ok(cronogramaUseCase.obtenerCronograma(anio, disciplina, usuario(authentication)));
    }

    @PostMapping("/citas")
    @Operation(summary = "Asignar citas (panel de celda o asignación masiva)",
            description = "ADMIN y SUPERVISOR_OPERATIVO. Crea las citas estación × mes en BORRADOR (el móvil no las ve hasta publicar). "
                    + "Omite sin fallar los duplicados, los meses cerrados y las estaciones inactivas, y los cuenta en "
                    + "la respuesta. 400 si la actividad no existe o está inactiva, si alguna estación no existe o si "
                    + "un mes está fuera de 1..12, o si el año no es el actual o el siguiente; 409 si otro usuario asigna "
                    + "lo mismo al mismo tiempo.")
    public ResponseEntity<AsignacionResultado> asignar(
            @RequestBody @Valid AsignarCitasRequest request, Authentication authentication) {
        return ResponseEntity.ok(cronogramaUseCase.asignar(request, usuario(authentication)));
    }

    @DeleteMapping("/citas/{id}")
    @Operation(summary = "Quitar una cita",
            description = "ADMIN y SUPERVISOR_OPERATIVO. BORRADOR: se descarta. PUBLICADA: queda \"se quitará al publicar\" y el móvil "
                    + "la sigue viendo hasta publicar. 404 si la cita no está en el cronograma; 409 si ya tiene "
                    + "ejecución o su mes está cerrado.")
    public ResponseEntity<Void> quitar(@PathVariable Long id, Authentication authentication) {
        cronogramaUseCase.quitar(id, usuario(authentication));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/citas/{id}/restaurar")
    @Operation(summary = "Restaurar una cita marcada para quitar",
            description = "ADMIN y SUPERVISOR_OPERATIVO. 404 si la cita no está en el cronograma; 409 si no estaba marcada para quitar.")
    public ResponseEntity<Void> restaurar(@PathVariable Long id, Authentication authentication) {
        cronogramaUseCase.restaurar(id, usuario(authentication));
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/citas/semana")
    @Operation(summary = "Acomodar citas en una semana de su mes",
            description = "ADMIN y SUPERVISOR_OPERATIVO. semana 1-4 o null (sin semana). En una cita publicada el cambio "
                    + "queda en el borrador hasta publicar. Todas o ninguna: 409 si alguna ya se ejecutó, se va a quitar "
                    + "o es de un mes cerrado; 400 si no tiene mes.")
    public ResponseEntity<Void> cambiarSemana(
            @RequestBody @Valid CambiarSemanaRequest request, Authentication authentication) {
        cronogramaUseCase.cambiarSemana(request, usuario(authentication));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/copiar")
    @Operation(summary = "Copiar un año como borrador",
            description = "ADMIN y SUPERVISOR_OPERATIVO. Copia las citas PUBLICADA del origen (solo estaciones y actividades activas) al "
                    + "destino, en BORRADOR. 400 si origen = destino; 409 si el destino ya tiene citas publicadas.")
    public ResponseEntity<AsignacionResultado> copiarAnio(
            @RequestBody @Valid CopiarAnioRequest request, Authentication authentication) {
        return ResponseEntity.ok(cronogramaUseCase.copiarAnio(request, usuario(authentication)));
    }

    @DeleteMapping("/borrador")
    @Operation(summary = "Descartar el borrador del año",
            description = "ADMIN y SUPERVISOR_OPERATIVO. Las altas en BORRADOR se dan de baja y las citas marcadas para quitar vuelven "
                    + "a la normalidad. Nunca toca citas con ejecución (se cuentan en conservadasConEjecucion).")
    public ResponseEntity<DescarteResultado> descartarBorrador(@RequestParam Integer anio, Authentication authentication) {
        return ResponseEntity.ok(cronogramaUseCase.descartarBorrador(anio, usuario(authentication)));
    }

    @GetMapping("/anios")
    @Operation(summary = "Años del cronograma",
            description = "Año actual del servidor, los programables (actual y siguiente: en 2027 → 2027 y 2028) y los "
                    + "años con citas o registros, para que la web ofrezca consultar años anteriores.")
    public ResponseEntity<AniosCronogramaResponse> anios() {
        return ResponseEntity.ok(cronogramaUseCase.anios());
    }

    @GetMapping("/borrador/resumen")
    @Operation(summary = "Resumen del borrador (modal de publicar)",
            description = "Altas (+) y bajas (−) pendientes del año, agrupadas por estación y en orden de mes. "
                    + "Solo estaciones activas, igual que la grilla.")
    public ResponseEntity<ResumenBorradorResponse> resumenBorrador(@RequestParam Integer anio) {
        return ResponseEntity.ok(cronogramaUseCase.resumenBorrador(anio));
    }

    @PostMapping("/publicar")
    @Operation(summary = "Publicar el borrador a móvil",
            description = "ADMIN siempre; SUPERVISOR_OPERATIVO solo la primera publicación del año (después, con /solicitudes). BORRADOR → PUBLICADA; las marcadas para quitar → RETIRADA, salvo las que "
                    + "recibieron una ejecución mientras tanto (siguen publicadas y vienen en noAplicadas). El móvil "
                    + "ve los cambios en su siguiente sincronización. 409 si no hay cambios.")
    public ResponseEntity<PublicacionResultado> publicar(@RequestParam Integer anio,
            @RequestBody(required = false) @Valid ComentarioRequest request, Authentication authentication) {
        return ResponseEntity.ok(cronogramaUseCase.publicar(anio, comentario(request), usuario(authentication)));
    }

    @PostMapping("/solicitudes")
    @Operation(summary = "Pedir la aprobación de los cambios",
            description = "Para quien no es administrador cuando el año ya está publicado. Lleva el porqué (obligatorio). "
                    + "Mientras espera respuesta el supervisor no puede editar el borrador. 409 si no hay cambios, si ya "
                    + "hay una pendiente o si el año no se ha publicado (ahí se publica directo).")
    public ResponseEntity<SolicitudPublicacionResponse> solicitar(
            @RequestBody @Valid SolicitudPublicacionRequest request, Authentication authentication) {
        return ResponseEntity.ok(cronogramaUseCase.solicitar(request, usuario(authentication)));
    }

    @PostMapping("/solicitudes/{id}/aprobar")
    @Operation(summary = "Aprobar una solicitud", description = "Solo ADMIN. Publica el borrador del año. 409 si ya se respondió.")
    public ResponseEntity<PublicacionResultado> aprobar(@PathVariable Long id,
            @RequestBody(required = false) @Valid ComentarioRequest request, Authentication authentication) {
        return ResponseEntity.ok(cronogramaUseCase.aprobarSolicitud(id, comentario(request), usuario(authentication)));
    }

    @PostMapping("/solicitudes/{id}/rechazar")
    @Operation(summary = "Rechazar una solicitud",
            description = "Solo ADMIN, con el motivo (obligatorio). El borrador queda para que el supervisor lo corrija.")
    public ResponseEntity<SolicitudPublicacionResponse> rechazar(@PathVariable Long id,
            @RequestBody(required = false) @Valid ComentarioRequest request, Authentication authentication) {
        return ResponseEntity.ok(cronogramaUseCase.rechazarSolicitud(id, comentario(request), usuario(authentication)));
    }

    @PostMapping("/solicitudes/{id}/retirar")
    @Operation(summary = "Retirar una solicitud", description = "Quien la pidió o un ADMIN; el borrador se puede volver a editar.")
    public ResponseEntity<SolicitudPublicacionResponse> retirar(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(cronogramaUseCase.retirarSolicitud(id, usuario(authentication)));
    }

    @GetMapping("/solicitudes/pendientes")
    @Operation(summary = "Solicitudes que esperan respuesta", description = "De todos los años.")
    public ResponseEntity<List<SolicitudPublicacionResponse>> solicitudesPendientes() {
        return ResponseEntity.ok(cronogramaUseCase.solicitudesPendientes());
    }

    @GetMapping("/solicitudes")
    @Operation(summary = "Solicitudes del año", description = "La más reciente primero, con el porqué y la respuesta.")
    public ResponseEntity<List<SolicitudPublicacionResponse>> solicitudes(@RequestParam Integer anio) {
        return ResponseEntity.ok(cronogramaUseCase.historialSolicitudes(anio));
    }

    @PostMapping("/publicaciones/deshacer")
    @Operation(summary = "Deshacer la última publicación",
            description = "Solo ADMIN. Sus altas sin ejecución vuelven a BORRADOR (el móvil deja de verlas) y sus "
                    + "bajas vuelven a PUBLICADA marcadas para quitar (el móvil las vuelve a ver). Se puede repetir, "
                    + "una publicación por vez; la carga inicial nunca se deshace. 409 si no hay qué deshacer o si "
                    + "hay borrador pendiente.")
    public ResponseEntity<PublicacionResultado> deshacer(@RequestParam Integer anio, Authentication authentication) {
        return ResponseEntity.ok(cronogramaUseCase.deshacerUltimaPublicacion(anio, usuario(authentication)));
    }

    @GetMapping("/publicaciones")
    @Operation(summary = "Historial de publicaciones del año", description = "La más reciente primero.")
    public ResponseEntity<List<PublicacionResponse>> historial(@RequestParam Integer anio) {
        return ResponseEntity.ok(cronogramaUseCase.historialPublicaciones(anio));
    }

    @GetMapping("/historial/cambios")
    @Operation(summary = "Detalle del historial del año", description = "Cada cambio de cada publicación o solicitud: qué cita, en qué mes y de qué semana a cuál.")
    public ResponseEntity<List<CronogramaCambioResponse>> cambios(@RequestParam Integer anio) {
        return ResponseEntity.ok(cronogramaUseCase.historialCambios(anio));
    }

    private static String comentario(ComentarioRequest request) {
        return request == null ? null : request.comentario();
    }

    private UserPrincipal usuario(Authentication authentication) {
        return (UserPrincipal) authentication.getPrincipal();
    }
}
