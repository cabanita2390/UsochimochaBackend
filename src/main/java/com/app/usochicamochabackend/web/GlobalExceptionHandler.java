package com.app.usochicamochabackend.web;

import com.app.usochicamochabackend.update.application.exception.BrandNotFoundException;
import com.app.usochicamochabackend.update.application.exception.InvalidOilChangeDataException;
import com.app.usochicamochabackend.update.application.exception.OilChangeException;
import com.app.usochicamochabackend.update.application.exception.VehicleNotFoundException;
import com.app.usochicamochabackend.exception.BadRequestException;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import com.app.usochicamochabackend.exception.UserSoftDeletedConflictException;
import com.app.usochicamochabackend.exception.VehicleSoftDeletedConflictException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.mapping.PropertyReferenceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

import java.util.Locale;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
@lombok.extern.slf4j.Slf4j
public class GlobalExceptionHandler {

    /**
     * Maneja IllegalArgumentException: validaciones fallidas
     * Devuelve 400 BAD_REQUEST con el mensaje de error específico
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException ex) {
        Map<String, Object> response = new HashMap<>();
        response.put("error", ex.getMessage() != null ? ex.getMessage() : "Argumento inválido");
        response.put("status", HttpStatus.BAD_REQUEST.value());
        return ResponseEntity.badRequest().body(response);
    }

    /**
     * Validaciones de negocio (tipo de mantenimiento, resultado, observaciones…). Sin esto caían
     * en {@link #handleGeneralException} y respondían 500 "Unexpected error: …".
     */
    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<String> handleBadRequest(BadRequestException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ex.getMessage());
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<String> handleResourceNotFound(ResourceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }

    /**
     * Un archivo estático (documento, imagen, etc.) que no existe en disco cae aquí en vez
     * de en {@link #handleGeneralException}: sin esto, salía como 500 "Unexpected error: No
     * static resource ...", cuando en realidad es un 404 normal (archivo no cargado/eliminado).
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNoResourceFound(NoResourceFoundException ex) {
        Map<String, Object> response = new HashMap<>();
        response.put("error", "El recurso solicitado no está disponible.");
        response.put("status", HttpStatus.NOT_FOUND.value());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @ExceptionHandler(UserSoftDeletedConflictException.class)
    public ResponseEntity<Map<String, Object>> handleUserSoftDeletedConflict(UserSoftDeletedConflictException ex) {
        Map<String, Object> response = new HashMap<>();
        response.put("error", ex.getMessage());
        response.put("softDeletedUser", ex.getSoftDeletedUser());
        response.put("suggestedAction", ex.getSuggestedAction());
        response.put("options", new String[]{
            "Restaurar: POST /api/v1/user/{id}/restore",
            "Restaurar con cambio de contraseña: POST /api/v1/user/{id}/restore-with-password",
            "Crear con otro nombre de usuario: POST /api/v1/user"
        });
        response.put("statusCode", HttpStatus.CONFLICT.value());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
    }

    @ExceptionHandler(VehicleSoftDeletedConflictException.class)
    public ResponseEntity<Map<String, Object>> handleVehicleSoftDeletedConflict(VehicleSoftDeletedConflictException ex) {
        Map<String, Object> response = new HashMap<>();
        response.put("error", ex.getMessage());
        response.put("softDeletedVehicle", ex.getSoftDeletedVehicle());
        response.put("suggestedAction", ex.getSuggestedAction());
        response.put("options", new String[]{
            "Restaurar: POST /api/v1/vehicle/" + ex.getSoftDeletedVehicle().id() + "/restore",
            "Crear con otra placa: POST /api/v1/vehicle"
        });
        response.put("statusCode", HttpStatus.CONFLICT.value());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
    }

    @ExceptionHandler(org.springframework.security.core.AuthenticationException.class)
    public ResponseEntity<String> handleAuthenticationException(
            org.springframework.security.core.AuthenticationException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ex.getMessage());
    }

    /**
     * Debe ir antes que {@link #handleGeneralException}: sin esto, un 400/409 por nombre duplicado
     * acababa como 500 "Unexpected error: 400 BAD_REQUEST \"...\"".
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<String> handleResponseStatus(ResponseStatusException ex) {
        HttpStatusCode code = ex.getStatusCode();
        HttpStatus status = HttpStatus.resolve(code.value());
        HttpStatus resolved = status != null ? status : HttpStatus.INTERNAL_SERVER_ERROR;
        String reason = ex.getReason();
        String body = (reason != null && !reason.isBlank()) ? reason : resolved.getReasonPhrase();
        return ResponseEntity.status(resolved).body(body);
    }

    /** Respaldo si la restricción UNIQUE salta en BD sin comprobación previa en servicio. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<String> handleDataIntegrity(DataIntegrityViolationException ex) {
        Throwable cause = ex.getMostSpecificCause();
        String raw = cause != null && cause.getMessage() != null ? cause.getMessage() : ex.getMessage();
        String lower = raw != null ? raw.toLowerCase(Locale.ROOT) : "";
        // Dos personas creando a la vez la orden del mismo hallazgo: no es un nombre repetido.
        if (lower.contains("ux_mant_orden_vigente_por_hallazgo")) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body("Ese hallazgo ya tiene una orden de trabajo vigente. Actualice la página.");
        }
        if (lower.contains("unique")
                || lower.contains("duplicate")
                || lower.contains("violates unique constraint")
                || lower.contains("uk_")) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body("Ya existe un registro con ese nombre.");
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body("No se pudo guardar el registro por restricciones de datos.");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<String> handleValidation(MethodArgumentNotValidException ex) {
        String errors = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errors);
    }

    /** Parámetro obligatorio ausente (ej. ?anio=): antes caía en el 500 genérico. */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<String> handleMissingParameter(MissingServletRequestParameterException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body("Falta el parámetro obligatorio '" + ex.getParameterName() + "'.");
    }

    /** Parámetro o variable de ruta con un tipo inválido (ej. ?anio=abc, /citas/abc). */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<String> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body("Valor inválido para '" + ex.getName() + "': " + ex.getValue());
    }

    /** Cuerpo JSON ilegible o con tipos incorrectos: no se expone el detalle del parser. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<String> handleNotReadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body("El cuerpo de la petición no es un JSON válido o tiene datos del tipo incorrecto.");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleHttpMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex) {
        Map<String, Object> response = new HashMap<>();
        response.put("error", "Tipo de contenido no soportado. Use application/json");
        response.put("contentType", ex.getContentType());
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).body(response);
    }

    /** Archivo por encima del límite de subida (15 MB por archivo, 20 MB por petición). */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<String> handleMaxUploadSize(MaxUploadSizeExceededException ex) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body("El archivo supera el tamaño máximo permitido (15 MB).");
    }

    /** Subida sin la parte del archivo (ej. evidencia sin "file"): antes caía en el 500 genérico. */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<String> handleMissingPart(MissingServletRequestPartException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body("Falta el archivo '" + ex.getRequestPartName() + "' en la petición.");
    }

    /** Petición multipart ilegible (cuerpo cortado o mal armado). El exceso de tamaño tiene su propio 413. */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<String> handleMultipart(MultipartException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body("El archivo no llegó completo o la petición está mal armada. Vuelva a intentar la subida.");
    }

    /** ?sort= con un campo que no existe en la entidad (ej. ?sort=noexiste). */
    @ExceptionHandler(PropertyReferenceException.class)
    public ResponseEntity<String> handlePropertyReference(PropertyReferenceException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body("Campo de ordenamiento inválido: " + ex.getPropertyName());
    }

    /** Datos de cambio de aceite inválidos (fecha futura, km/intervalo fuera de rango...): antes caían en el 500 genérico. */
    @ExceptionHandler(InvalidOilChangeDataException.class)
    public ResponseEntity<String> handleInvalidOilChangeData(InvalidOilChangeDataException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ex.getMessage());
    }

    /** Placa o marca de aceite inexistente al registrar un cambio de aceite. */
    @ExceptionHandler({VehicleNotFoundException.class, BrandNotFoundException.class})
    public ResponseEntity<String> handleOilChangeNotFound(OilChangeException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }

    /**
     * Error no previsto: el detalle queda solo en el log, con un código para encontrarlo; al
     * cliente nunca le llegan mensajes internos (antes "Unexpected error: " + ex.getMessage(), H-16).
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<String> handleGeneralException(Exception ex) {
        String codigo = java.util.UUID.randomUUID().toString().substring(0, 8);
        log.error("Error inesperado [{}]", codigo, ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(MENSAJE_ERROR_INESPERADO + " (código " + codigo + ")");
    }

    static final String MENSAJE_ERROR_INESPERADO = "Ocurrió un error inesperado. Si se repite, avise a soporte";
}
