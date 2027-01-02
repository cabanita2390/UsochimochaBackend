package com.app.usochicamochabackend.substation.application.port;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.EjecucionEditRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionResponse;
import com.app.usochicamochabackend.substation.application.dto.EvidenciaResponse;
import com.app.usochicamochabackend.substation.application.dto.ObservacionesFrecuentesResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

public interface SubstationEjecucionUseCase {

    /** Idempotente por uuidCliente: si ya existe, retorna la ejecución existente sin duplicar. */
    EjecucionResponse registrarEjecucion(EjecucionRequest request, UserPrincipal usuario);

    /** La ejecución registrada con ese uuidCliente, si existe. */
    java.util.Optional<EjecucionResponse> buscarPorUuidCliente(java.util.UUID uuidCliente);

    /** Corrige una ejecución ya registrada; exige motivo y deja rastro en el historial. */
    EjecucionResponse editarEjecucion(Long id, EjecucionEditRequest request, UserPrincipal usuario);

    /**
     * Un operario solo corrige o completa (fotos) sus propias visitas (revisión 2026-12-22): 403 si la visita es de
     * otro. 404 si no existe. El supervisor y el administrador no pasan por aquí.
     */
    void exigirQueSeaSuya(Long ejecucionId, UserPrincipal usuario);

    EvidenciaResponse agregarEvidencia(Long ejecucionId, MultipartFile file) throws IOException;

    /** La evidencia ya guardada con este mismo archivo (mismo hash) para la ejecución, si existe. */
    java.util.Optional<EvidenciaResponse> buscarEvidencia(Long ejecucionId, MultipartFile file) throws IOException;

    EjecucionResponse obtenerEjecucion(Long id);

    /** Para "ver detalle" desde una cita del cronograma ya cumplida. */
    EjecucionResponse obtenerEjecucionPorProgramacion(Long programacionId);

    /**
     * Listado de ejecuciones. {@code estacionId} es opcional: si es null, trae de todas las
     * estaciones para el rango de fechas dado (mismo patrón que
     * {@link SubstationIndicadoresUseCase#cumplimientoPorMes}). {@code esProgramada},
     * {@code resultado}, {@code actividadId}, {@code tipoMantenimiento} y
     * {@code tipoActividad} son opcionales: si son null (o vacío para {@code resultado}), no
     * filtran por ese campo. {@code resultado} admite varios valores (coincide si el registro
     * tiene cualquiera de ellos) — así el preset "solo hallazgos" pide CON_HALLAZGOS y
     * REQUIERE_INTERVENCION en una sola llamada. {@code seguimiento} (SUB-03) filtra por estado
     * del hallazgo (ABIERTO, EN_PROCESO, RESUELTO); las ejecuciones CONFORME nunca coinciden.
     * {@code disciplina} (código, p. ej. CIVIL) es opcional: sin ella, todas las disciplinas,
     * igual que el Dashboard y el Resumen.
     */
    /**
     * Las {@code limite} observaciones más usadas por tipo de actividad (1–10; por defecto 5), para
     * las sugerencias del formulario del móvil. {@code disciplina} opcional (sin ella, todas).
     */
    List<ObservacionesFrecuentesResponse> observacionesFrecuentes(String disciplina, Integer limite);

    /** «¿Otro componente crítico?» más escritos en la disciplina, de más a menos frecuente (V61). */
    List<String> criticosFrecuentes(String disciplina, Integer limite);

    default Page<EjecucionResponse> listarEjecuciones(
            Long estacionId, LocalDate fechaInicio, LocalDate fechaFin, Boolean esProgramada,
            List<String> resultado, Long actividadId, String tipoMantenimiento, String tipoActividad,
            List<String> seguimiento, String disciplina, Pageable pageable) {
        return listarEjecuciones(estacionId, fechaInicio, fechaFin, esProgramada, resultado, actividadId,
                tipoMantenimiento, tipoActividad, seguimiento, disciplina, null, pageable);
    }

    /** conOrden: true = solo visitas de órdenes de trabajo, false = sin ellas, null = todas. */
    default Page<EjecucionResponse> listarEjecuciones(
            Long estacionId, LocalDate fechaInicio, LocalDate fechaFin, Boolean esProgramada,
            List<String> resultado, Long actividadId, String tipoMantenimiento, String tipoActividad,
            List<String> seguimiento, String disciplina, Boolean conOrden, Pageable pageable) {
        return listarEjecuciones(estacionId, fechaInicio, fechaFin, esProgramada, resultado, actividadId,
                tipoMantenimiento, tipoActividad, seguimiento, disciplina, conOrden, null, pageable);
    }

    /** elementoId: solo las visitas que marcaron ese elemento (Eléctrico); null = todas. */
    default Page<EjecucionResponse> listarEjecuciones(
            Long estacionId, LocalDate fechaInicio, LocalDate fechaFin, Boolean esProgramada,
            List<String> resultado, Long actividadId, String tipoMantenimiento, String tipoActividad,
            List<String> seguimiento, String disciplina, Boolean conOrden, Long elementoId, Pageable pageable) {
        return listarEjecuciones(estacionId, fechaInicio, fechaFin, esProgramada, resultado, actividadId,
                tipoMantenimiento, tipoActividad, seguimiento, disciplina, conOrden, elementoId, null, pageable);
    }

    /** buscar: palabras que deben aparecer en las columnas de la lista; null = todas. */
    Page<EjecucionResponse> listarEjecuciones(
            Long estacionId, LocalDate fechaInicio, LocalDate fechaFin, Boolean esProgramada,
            List<String> resultado, Long actividadId, String tipoMantenimiento, String tipoActividad,
            List<String> seguimiento, String disciplina, Boolean conOrden, Long elementoId, String buscar,
            Pageable pageable);
}
