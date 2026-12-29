package com.app.usochicamochabackend.substation.application.port;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.AsignacionResultado;
import com.app.usochicamochabackend.substation.application.dto.AsignarCitasRequest;
import com.app.usochicamochabackend.substation.application.dto.CambiarSemanaRequest;
import com.app.usochicamochabackend.substation.application.dto.CopiarAnioRequest;
import com.app.usochicamochabackend.substation.application.dto.AniosCronogramaResponse;
import com.app.usochicamochabackend.substation.application.dto.CronogramaCambioResponse;
import com.app.usochicamochabackend.substation.application.dto.CronogramaResponse;
import com.app.usochicamochabackend.substation.application.dto.DescarteResultado;
import com.app.usochicamochabackend.substation.application.dto.PublicacionResponse;
import com.app.usochicamochabackend.substation.application.dto.PublicacionResultado;
import com.app.usochicamochabackend.substation.application.dto.ResumenBorradorResponse;
import com.app.usochicamochabackend.substation.application.dto.SolicitudPublicacionRequest;
import com.app.usochicamochabackend.substation.application.dto.SolicitudPublicacionResponse;

import java.util.List;

/** Cronograma anual editable (borrador → publicación al móvil). */
public interface SubstationCronogramaUseCase {

    /** Grilla del año: citas en BORRADOR y PUBLICADA, estado de publicación y mes actual. disciplina es opcional. */
    CronogramaResponse obtenerCronograma(Integer anio, String disciplina, UserPrincipal usuario);

    /** Año actual, años programables (actual y siguiente) y años con citas o registros. */
    AniosCronogramaResponse anios();

    /** Crea citas en BORRADOR. Omite (sin fallar) duplicados, meses cerrados y estaciones inactivas. */
    AsignacionResultado asignar(AsignarCitasRequest request, UserPrincipal usuario);

    /** BORRADOR → se da de baja; PUBLICADA → pendiente de retiro. 409 si tiene ejecución o el mes está cerrado. */
    void quitar(Long citaId, UserPrincipal usuario);

    /** Deshace "quitar" sobre una PUBLICADA pendiente de retiro. */
    void restaurar(Long citaId, UserPrincipal usuario);

    /** Acomoda citas en una semana de su mes (null = sin semana). En las publicadas queda en el borrador (V76). */
    void cambiarSemana(CambiarSemanaRequest request, UserPrincipal usuario);

    /** Copia las citas PUBLICADA del año origen al destino como BORRADOR. 409 si el destino ya tiene publicadas. */
    AsignacionResultado copiarAnio(CopiarAnioRequest request, UserPrincipal usuario);

    /** Descarta el borrador del año: altas dadas de baja y retiros pendientes anulados. No toca citas con ejecución. */
    DescarteResultado descartarBorrador(Integer anio, UserPrincipal usuario);

    /** Qué se va a publicar, por estación (modal "Publicar cronograma a móvil"). */
    ResumenBorradorResponse resumenBorrador(Integer anio);

    /**
     * Publica el borrador del año al móvil. 409 si no hay cambios, o si quien publica no es administrador y el año ya
     * está publicado: ahí va por {@link #solicitar}. Si había una solicitud pendiente, queda aprobada.
     */
    PublicacionResultado publicar(Integer anio, String comentario, UserPrincipal usuario);

    /** El supervisor pide publicar los cambios de un año ya publicado, con el porqué (V76). */
    SolicitudPublicacionResponse solicitar(SolicitudPublicacionRequest request, UserPrincipal usuario);

    /** El administrador aprueba la solicitud: publica el borrador. */
    PublicacionResultado aprobarSolicitud(Long id, String respuesta, UserPrincipal usuario);

    /** El administrador la rechaza con un motivo: el borrador sigue ahí para corregirlo. */
    SolicitudPublicacionResponse rechazarSolicitud(Long id, String motivo, UserPrincipal usuario);

    /** Quien la pidió (o un administrador) la retira para seguir editando. */
    SolicitudPublicacionResponse retirarSolicitud(Long id, UserPrincipal usuario);

    /** Las que esperan respuesta, de todos los años. */
    List<SolicitudPublicacionResponse> solicitudesPendientes();

    /** Todas las del año, la más reciente primero. */
    List<SolicitudPublicacionResponse> historialSolicitudes(Integer anio);

    /** Revierte la última publicación (no inicial) del año. 409 si no hay qué deshacer o hay borrador pendiente. */
    PublicacionResultado deshacerUltimaPublicacion(Integer anio, UserPrincipal usuario);

    /** Historial de publicaciones del año, la más reciente primero. */
    List<PublicacionResponse> historialPublicaciones(Integer anio);

    /** El detalle de lo que cambió cada publicación y lo que pidió cada solicitud del año (V79). */
    List<CronogramaCambioResponse> historialCambios(Integer anio);
}
