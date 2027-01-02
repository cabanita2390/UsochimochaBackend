package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.exception.BadRequestException;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import com.app.usochicamochabackend.substation.application.dto.*;
import com.app.usochicamochabackend.substation.application.port.SubstationCatalogUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationEjecucionUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.ActividadEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionEdicionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.MotivoRetrasoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EvidenciaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.HallazgoSeguimientoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.OrdenEventoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.OrdenTrabajoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ProgramacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ActividadRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.DisciplinaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionEdicionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.MotivoRetrasoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionSpecifications;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EvidenciaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.HallazgoSeguimientoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.OrdenEventoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.OrdenTrabajoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ProgramacionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;


import com.app.usochicamochabackend.substation.application.port.SubstationEventosPort;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.ArrayList;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class SubstationService implements SubstationCatalogUseCase, SubstationEjecucionUseCase {

    /**
     * Días hacia el futuro que se aceptan en la fecha de una visita (S-01). 1 = holgura de zona
     * horaria. Solo el perfil de pruebas lo amplía: sus tests simulan años venideros.
     */
    @org.springframework.beans.factory.annotation.Value("${app.subestaciones.dias-futuros-visita:1}")
    private int diasFuturosVisita = 1;

    private final EstacionRepository estacionRepository;
    private final ActividadRepository actividadRepository;
    private final DisciplinaRepository disciplinaRepository;
    private final ProgramacionRepository programacionRepository;
    private final EjecucionRepository ejecucionRepository;
    private final EvidenciaRepository evidenciaRepository;
    private final UserRepositoryJpa userRepositoryJpa;
    private final EvidenciaStorageService evidenciaStorageService;
    private final SaveActionUseCase saveActionUseCase;
    private final CalendarioMantenimiento calendario;
    private final EjecucionEdicionRepository ejecucionEdicionRepository;
    private final HallazgoSeguimientoRepository hallazgoSeguimientoRepository;
    private final OrdenTrabajoRepository ordenTrabajoRepository;
    private final OrdenEventoRepository ordenEventoRepository;
    private final SubstationEventosPort eventos;
    private final MarcasDeVisita marcasDeVisita;
    private final HojaVidaVisita hojaVidaVisita;
    private final MotivoRetrasoRepository motivoRetrasoRepository;

    // NO_PROGRAMADO en tipoMantenimiento / tipoActividad es obsoleto: si un trabajo estaba en el
    // cronograma lo dice esProgramada (registro desde una cita), y la web y el móvil ya no lo
    // ofrecen. Se sigue aceptando para no rechazar registros viejos ni colas offline de versiones
    // anteriores del móvil (el backend nunca rechaza una ejecución sincronizada por esto).
    private static final Set<String> TIPO_MANTENIMIENTO_VALIDOS =
            Set.of("PREVENTIVO", "CORRECTIVO", "PREDICTIVO", "NO_PROGRAMADO");
    private static final Set<String> RESULTADO_VALIDOS =
            Set.of("CONFORME", "CON_HALLAZGOS", "REQUIERE_INTERVENCION");

    // Los formularios de todas las disciplinas piden lo mismo (Inspección / Mantenimiento / No
    // programado). OTRO (V34) ya no se acepta en ninguna: se quitó "Otros" (D9 de Electromecánico).
    // Lo que sí cambia por disciplina (conjuntos, elementos, equipos, controles) está en mant_disciplina.
    private static final Set<String> TIPO_ACTIVIDAD_VALIDOS = Set.of("INSPECCION", "MANTENIMIENTO", "NO_PROGRAMADO");
    private static final Set<String> MOTIVO_NO_CATALOGADO_VALIDOS = Set.of("NO_PROGRAMADO");

    /** Tope de los textos "Otros" (columna VARCHAR(200)). */
    static final int LARGO_MAXIMO_OTRO = 200;

    /** Tope del texto de «Otro motivo» de retraso (columna VARCHAR(300)). */
    static final int LARGO_MAXIMO_MOTIVO_RETRASO = 300;



    @Override
    public List<ProgramacionResponse> listarProgramacion(Long estacionId, Integer anio, Integer mes, String disciplina) {
        var citas = disciplina == null
                ? programacionRepository.findByEstacion_IdAndAnioAndMesAndStatusTrueAndEstado(
                        estacionId, anio, mes, ProgramacionEntity.PUBLICADA)
                : programacionRepository.findByEstacion_IdAndAnioAndMesAndActividad_Disciplina_CodigoAndStatusTrueAndEstado(
                        estacionId, anio, mes, disciplina, ProgramacionEntity.PUBLICADA);
        return citas.stream()
                .map(ProgramacionResponse::fromEntity)
                .toList();
    }

    @Override
    @Transactional
    public EjecucionResponse registrarEjecucion(EjecucionRequest request, UserPrincipal usuario) {
        var existente = ejecucionRepository.findByUuidCliente(request.uuidCliente());
        if (existente.isPresent()) {
            return toResponse(existente.get());
        }

        requerido(request.uuidCliente(), "uuidCliente");
        requerido(request.estacionId(), "estacionId");
        validarPeriodo(request.fecha(), request.mesEjecucion(), request.semanaEjecucion());
        validarCoherencia(request.disciplina(), request.tipoMantenimiento(), request.tipoActividad(),
                request.actividadId(), request.motivoNoCatalogado(), request.resultado(),
                request.observaciones(), request.descripcionLibre());

        var estacion = estacionRepository.findById(request.estacionId())
                .orElseThrow(() -> new ResourceNotFoundException("Estación no encontrada: id=" + request.estacionId()));

        DisciplinaEntity disciplina = disciplinaRepository.findByCodigo(request.disciplina())
                .orElseThrow(() -> new BadRequestException("Disciplina desconocida: " + request.disciplina()));

        // La corrección de un hallazgo (orden de trabajo) no es una cita: con orden no se toca el cronograma.
        OrdenTrabajoEntity orden = ordenDeLaVisita(request.ordenId(), estacion, disciplina);
        // S-02: lo que no se registra desde el celular tampoco se acepta por la API del operario.
        // Una orden de trabajo sí: la asignó un supervisor, aunque su actividad sea de un solo uso.
        if (orden == null && !Boolean.TRUE.equals(disciplina.getCapturaMovil())) {
            throw new BadRequestException("La disciplina " + disciplina.getNombre()
                    + " no se registra desde el celular.");
        }

        ActividadEntity actividad = null;
        ProgramacionEntity programacion = null;
        String motivoNoCatalogado = request.motivoNoCatalogado();
        String descripcionLibre = request.descripcionLibre();
        if (request.actividadId() != null) {
            actividad = actividadRepository.findById(request.actividadId())
                    .orElseThrow(() -> new ResourceNotFoundException("Actividad no encontrada: id=" + request.actividadId()));
            if (orden == null && !Boolean.TRUE.equals(actividad.getCapturaMovilHabilitada())) {
                throw new BadRequestException("La actividad «" + actividad.getNombre()
                        + "» no se registra desde el celular.");
            }
            // Una actividad de otra disciplina descuadra los indicadores por disciplina. Rechazarla
            // dejaría al móvil reintentando para siempre (catálogo viejo, sin señal): la visita se
            // guarda como un trabajo no programado, con el nombre de la actividad como descripción.
            if (!actividad.getDisciplina().getId().equals(disciplina.getId())) {
                log.warn("Visita {} de {} con la actividad {} ({}) de otra disciplina: se guarda como no programada",
                        request.uuidCliente(), disciplina.getCodigo(), actividad.getId(),
                        actividad.getDisciplina().getCodigo());
                motivoNoCatalogado = "NO_PROGRAMADO";
                descripcionLibre = actividad.getNombre();
                actividad = null;
            }
        }
        if (request.programacionId() != null && orden == null) {
            programacion = programacionRepository.findById(request.programacionId())
                    .orElseThrow(() -> new ResourceNotFoundException("Cita de programación no encontrada: id=" + request.programacionId()));
            // Una cita de otra estación o actividad no se da por cumplida con este trabajo: el
            // registro se guarda igual (nunca se rechaza), pero sin enlazarlo a esa cita.
            boolean coincide = programacion.getEstacion().getId().equals(estacion.getId())
                    && actividad != null && programacion.getActividad().getId().equals(actividad.getId());
            programacion = coincide ? citaVigenteParaEjecucion(programacion) : null;
            // Una cita = una ejecución. Si otro técnico (u otro teléfono, sin señal) ya la
            // registró, este trabajo se guarda igual pero como no programado: no se pierde y no
            // infla el conteo de la cita. Rechazarlo no sirve: el móvil lo reintentaría siempre.
            // citaVigenteParaEjecucion ya tomó el bloqueo de la cita: dos registros simultáneos
            // de la misma cita quedan en fila.
            if (programacion != null && ejecucionRepository.existsByProgramacion_Id(programacion.getId())) {
                programacion = null;
            }
        }

        UserEntity usuarioEntity = userRepositoryJpa.getUserEntityById(usuario.id());

        // Qué se intervino: conjuntos y, dentro de cada uno, sus elementos. Desde el móvil nunca se
        // rechaza (pudo registrarse sin señal con un catálogo viejo): lo que no cuadra se guarda igual.
        Set<ConjuntoEntity> conjuntos = marcasDeVisita.conjuntos(request.conjuntoIds(), disciplina, false);
        List<MarcasDeVisita.Marca> marcas = MarcasDeVisita.soloConHallazgo(marcasDeVisita.deLaVisita(request.elementosMarcados(), request.elementosOtros(),
                request.elementoIds(), conjuntos, disciplina, estacion, false, List.of()), request.resultado());
        if (conjuntoObligatorio(disciplina) && conjuntos.isEmpty() && textoOtro(request.conjuntoOtro()) == null) {
            log.warn("Visita {} de {} sin conjunto: se guarda igual", request.uuidCliente(), disciplina.getCodigo());
        }

        MotivoRetraso motivoRetraso = motivoRetrasoDelMovil(request.uuidCliente(), request.motivoRetrasoId(),
                request.motivoRetrasoDetalle());

        EjecucionEntity entity = EjecucionEntity.builder()
                .fecha(request.fecha())
                .mesEjecucion(request.mesEjecucion())
                .semanaEjecucion(request.semanaEjecucion())
                .usuario(usuarioEntity)
                .estacion(estacion)
                .disciplina(disciplina)
                .tipoMantenimiento(request.tipoMantenimiento())
                .tipoActividad(request.tipoActividad())
                .actividad(actividad)
                .programacion(programacion)
                .esProgramada(programacion != null)
                .motivoNoCatalogado(actividad == null ? motivoNoCatalogado : null)
                .resultado(request.resultado())
                .observaciones(Objects.requireNonNullElse(request.observaciones(), "").trim())
                .descripcionLibre(actividad == null ? descripcionLibre : null)
                .uuidCliente(request.uuidCliente())
                .orden(orden)
                .conjuntos(conjuntos)
                .conjuntoOtro(textoOtro(request.conjuntoOtro()))
                .elementoOtro(textoOtro(request.elementoOtro()))
                .motivoRetraso(motivoRetraso.motivo())
                .motivoRetrasoDetalle(motivoRetraso.detalle())
                .criticoOtro(criticoOtro(request.criticoOtro(), disciplina))
                .criticoOtroVisto(false)
                .build();
        MarcasDeVisita.aplicar(entity, marcas);
        // Hoja de vida: primero las horas (el próximo cambio por horas parte de ellas), luego los repuestos.
        if (Boolean.TRUE.equals(disciplina.getUsaRepuestos())) {
            hojaVidaVisita.aplicarLecturas(entity, request.lecturasHoras(), false);
            hojaVidaVisita.aplicarRepuestos(entity, request.repuestos(), false);
        } else if (request.repuestos() != null && !request.repuestos().isEmpty()) {
            log.warn("Visita {} de {} con repuestos: la disciplina no los usa, se ignoran",
                    request.uuidCliente(), disciplina.getCodigo());
        }

        EjecucionEntity guardada = ejecucionRepository.save(entity);
        if (orden != null) {
            marcarOrdenEjecutada(orden, guardada, usuarioEntity);
        }

        // todo hallazgo arranca con seguimiento ABIERTO, en la misma transacción.
        // Inserción trivial y sin validaciones a propósito: si este POST respondiera error, el
        // móvil marcaría la ejecución como fallida en su cola. Los reintentos con el mismo
        // uuidCliente no llegan aquí (salen por el return temprano de arriba).
        if (!"CONFORME".equals(guardada.getResultado())) {
            hallazgoSeguimientoRepository.save(HallazgoSeguimientoEntity.builder()
                    .ejecucion(guardada)
                    .actualizadoPor(usuarioEntity)
                    .build());
        }

        saveActionUseCase.save("El usuario " + usuarioEntity.getUsername()
                + " ha registrado una ejecución de mantenimiento en la estación " + estacion.getNombre());
        eventos.ejecucionCambio(estacion.getId(), guardada.getId(), "REGISTRADA");

        return toResponse(guardada);
    }

    /**
     * La orden que ejecuta esta visita, si existe y es de la misma estación y disciplina; si no, la visita se
     * guarda igual sin enlazar (como una cita que no coincide). Nunca lanza: el móvil marcaría el
     * registro como fallido.
     */
    private OrdenTrabajoEntity ordenDeLaVisita(Long ordenId, EstacionEntity estacion, DisciplinaEntity disciplina) {
        if (ordenId == null) {
            return null;
        }
        // Bloqueada: dos visitas de la misma orden al tiempo (dos teléfonos sin señal) se atienden en fila
        // y la segunda ve el estado que dejó la primera.
        return ordenTrabajoRepository.findByIdParaActualizar(ordenId)
                .filter(OrdenTrabajoEntity::getStatus)
                .filter(o -> o.getEstacion().getId().equals(estacion.getId()))
                // Una visita Eléctrica no corrige un hallazgo Civil: quedaría como el "después" de la orden.
                .filter(o -> o.getDisciplina().getId().equals(disciplina.getId()))
                .orElse(null);
    }

    /**
     * La orden ASIGNADA pasa a POR_VERIFICAR con esta visita. Si ya no estaba asignada (la anularon,
     * la cerraron o ya llegó otra visita, p. ej. sin señal), la visita queda enlazada igual y la línea
     * de tiempo lo registra para que el supervisor lo revise.
     */
    private void marcarOrdenEjecutada(OrdenTrabajoEntity orden, EjecucionEntity visita, UserEntity operario) {
        LocalDateTime ahora = calendario.ahora();
        String tipo;
        String comentario;
        if (OrdenTrabajoEntity.ASIGNADA.equals(orden.getEstado())) {
            // Una orden para cualquier operario queda a nombre de quien la hizo (si la devuelven, vuelve a él).
            String tomada = "";
            if (orden.getAsignadoA() == null) {
                orden.setAsignadoA(operario);
                tomada = "Tomada por " + nombreDe(operario) + ". ";
            } else if (!orden.getAsignadoA().getId().equals(operario.getId())) {
                // Sin señal pudo hacerla otro (p. ej. se reasignó mientras tanto): se acepta, pero queda dicho.
                tomada = "La hizo " + nombreDe(operario) + "; estaba asignada a " + nombreDe(orden.getAsignadoA()) + ". ";
            }
            orden.setEstado(OrdenTrabajoEntity.POR_VERIFICAR);
            orden.setEjecucionCierre(visita);
            orden.setActualizadoEn(ahora);
            ordenTrabajoRepository.save(orden);
            tipo = "EJECUTADA";
            comentario = tomada + "Registrada desde el móvil el " + visita.getFecha().format(DD_MM) + " · resultado "
                    + visita.getResultado().toLowerCase().replace('_', ' ');
        } else {
            tipo = "EJECUCION_FUERA_DE_ESTADO";
            comentario = "Llegó una visita del " + visita.getFecha().format(DD_MM) + " cuando la orden ya estaba "
                    + orden.getEstado().toLowerCase().replace('_', ' ') + ". Revísela.";
        }
        ordenEventoRepository.save(OrdenEventoEntity.builder()
                .orden(orden).tipo(tipo).comentario(comentario).ejecucion(visita).usuario(operario).creadoEn(ahora)
                .build());
        eventos.ordenCambio(orden.getEstacion().getId(), orden.getId(), tipo);
    }

    private static String nombreDe(UserEntity u) {
        return u.getFullName() != null && !u.getFullName().isBlank() ? u.getFullName() : u.getUsername();
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Optional<EjecucionResponse> buscarPorUuidCliente(java.util.UUID uuidCliente) {
        return uuidCliente == null ? java.util.Optional.empty()
                : ejecucionRepository.findByUuidCliente(uuidCliente).map(this::toResponse);
    }

    /**
     * La cita a la que queda enlazada una ejecución siempre queda publicada. El técnico pudo
     * hacer el trabajo sin señal mientras en la web la cita se quitaba y publicaba (RETIRADA),
     * se deshacía su publicación (BORRADOR) o se descartaba: sin esto la ejecución se guardaba
     * pero no aparecía en el móvil, ni en el Cronograma ni en el cumplimiento.
     * Si ya existe otra cita vigente igual (estación, actividad, mes), la ejecución se enlaza a
     * esa. Devuelve null (la visita se guarda sin enlazar) si habría que revivir una cita cuya
     * estación o actividad ya está desactivada. Nunca lanza: si este POST fallara, el móvil
     * marcaría el registro como fallido.
     */
    private ProgramacionEntity citaVigenteParaEjecucion(ProgramacionEntity cita) {
        boolean vigente = cita.getStatus() && !ProgramacionEntity.RETIRADA.equals(cita.getEstado());
        ProgramacionEntity candidata = vigente ? cita
                : programacionRepository.findFirstByAnioAndMesAndEstacion_IdAndActividad_IdAndStatusTrueAndEstadoNot(
                        cita.getAnio(), cita.getMes(), cita.getEstacion().getId(), cita.getActividad().getId(),
                        ProgramacionEntity.RETIRADA).orElse(cita);
        // Bloquear antes de mirar o cambiar la cita: serializa dos visitas simultáneas a la misma.
        ProgramacionEntity destino = programacionRepository.findByIdParaActualizar(candidata.getId()).orElse(candidata);
        if (destino.getStatus() && ProgramacionEntity.PUBLICADA.equals(destino.getEstado())) {
            // Ya se hizo: la semana a la que se iba a mover no queda como cambio por publicar (V76).
            if (Boolean.TRUE.equals(destino.getCambioSemana())) {
                destino.olvidarCambioDeSemana();
                programacionRepository.save(destino);
            }
            return destino;
        }
        // Revivir una cita retirada o en borrador solo tiene sentido si su estación y su actividad
        // siguen activas: si no, quedaría contada en el cumplimiento pero invisible en el Cronograma.
        // En ese caso la visita se guarda igual, como no programada.
        if (!destino.getEstacion().getStatus() || !destino.getActividad().getStatus()) {
            log.warn("Visita a la cita {} de una estación o actividad desactivada: se guarda sin enlazar", destino.getId());
            return null;
        }
        destino.setStatus(true);
        destino.setEstado(ProgramacionEntity.PUBLICADA);
        destino.setRetiradaEn(null);
        destino.setPendienteRetiro(false);
        return programacionRepository.save(destino);
    }


    /**
     * Compara el registro guardado con lo que llega en la edición, campo por campo, con los
     * mismos valores que quedarían guardados (motivoNoCatalogado y descripcionLibre solo aplican
     * sin actividad). La actividad se guarda por nombre para que el historial se lea sin
     * consultar el catálogo.
     */
    private List<CambioCampo> calcularCambios(EjecucionEntity actual, EjecucionEditRequest request,
            ActividadEntity nuevaActividad) {
        List<CambioCampo> cambios = new ArrayList<>();
        agregarSiCambio(cambios, "fecha", actual.getFecha(), request.fecha());
        agregarSiCambio(cambios, "mesEjecucion", actual.getMesEjecucion(), request.mesEjecucion());
        agregarSiCambio(cambios, "semanaEjecucion", actual.getSemanaEjecucion(), request.semanaEjecucion());
        agregarSiCambio(cambios, "tipoMantenimiento", actual.getTipoMantenimiento(), request.tipoMantenimiento());
        agregarSiCambio(cambios, "tipoActividad", actual.getTipoActividad(), request.tipoActividad());
        agregarSiCambio(cambios, "actividad",
                actual.getActividad() != null ? actual.getActividad().getNombre() : null,
                nuevaActividad != null ? nuevaActividad.getNombre() : null);
        agregarSiCambio(cambios, "motivoNoCatalogado", actual.getMotivoNoCatalogado(),
                nuevaActividad == null ? request.motivoNoCatalogado() : null);
        agregarSiCambio(cambios, "resultado", actual.getResultado(), request.resultado());
        agregarSiCambio(cambios, "observaciones", actual.getObservaciones(), request.observaciones());
        agregarSiCambio(cambios, "descripcionLibre", actual.getDescripcionLibre(),
                nuevaActividad == null ? request.descripcionLibre() : null);
        return cambios;
    }

    private void agregarSiCambio(List<CambioCampo> cambios, String campo, Object antes, Object despues) {
        if (!Objects.equals(antes, despues)) {
            cambios.add(new CambioCampo(campo,
                    antes != null ? antes.toString() : null,
                    despues != null ? despues.toString() : null));
        }
    }

    /**
     * mantiene el seguimiento alineado con el resultado editado.
     * hallazgo → CONFORME: se desactiva. CONFORME → hallazgo: se crea, o se reactiva en ABIERTO
     * con los datos de cierre limpios. hallazgo → hallazgo: no cambia.
     */
    private void sincronizarSeguimiento(EjecucionEntity ejecucion, String resultadoAnterior, UserEntity usuario) {
        boolean teniaHallazgo = !"CONFORME".equals(resultadoAnterior);
        boolean tieneHallazgo = !"CONFORME".equals(ejecucion.getResultado());
        if (teniaHallazgo == tieneHallazgo) {
            return;
        }

        var existente = hallazgoSeguimientoRepository.findByEjecucion_Id(ejecucion.getId());
        if (!tieneHallazgo) {
            existente.ifPresent(seguimiento -> {
                seguimiento.setStatus(false);
                seguimiento.setActualizadoPor(usuario);
                seguimiento.setActualizadoEn(calendario.ahora());
                hallazgoSeguimientoRepository.save(seguimiento);
            });
            return;
        }

        HallazgoSeguimientoEntity seguimiento = existente.orElseGet(() ->
                HallazgoSeguimientoEntity.builder().ejecucion(ejecucion).build());
        seguimiento.setEstado("ABIERTO");
        seguimiento.setStatus(true);
        seguimiento.setResueltoEnEjecucion(null);
        seguimiento.setResueltoMismaVisita(false);
        seguimiento.setObservacionesCierre(null);
        seguimiento.setCerradoPor(null);
        seguimiento.setCerradoEn(null);
        seguimiento.setActualizadoPor(usuario);
        seguimiento.setActualizadoEn(calendario.ahora());
        hallazgoSeguimientoRepository.save(seguimiento);
    }

    private static boolean conjuntoObligatorio(DisciplinaEntity disciplina) {
        return DisciplinaEntity.CONJUNTOS_OBLIGATORIO.equals(disciplina.getConjuntos());
    }

    /** Largo de «¿Otro componente crítico?» (V61). */
    static final int LARGO_CRITICO_OTRO = 200;

    /** El crítico escrito, limpio; solo en disciplinas que preguntan por lo crítico (en las demás se ignora). */
    static String criticoOtro(String texto, DisciplinaEntity disciplina) {
        return Boolean.TRUE.equals(disciplina.getUsaCriticos()) ? textoCorto(texto, LARGO_CRITICO_OTRO) : null;
    }

    /** Texto sin espacios sobrantes, vacío → null, recortado a {@code largo}. */
    static String textoCorto(String texto, int largo) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String limpio = texto.trim().replaceAll("\\s+", " ");
        return limpio.length() > largo ? limpio.substring(0, largo) : limpio;
    }

    /** Texto de "Otros": sin espacios sobrantes, vacío → null, recortado al largo de la columna. */
    /**
     * Por qué no se hizo a tiempo una cita vencida: un motivo de la lista, o «Otro motivo» (sin motivo y con
     * texto). Ninguno de los dos = no aplica.
     */
    private record MotivoRetraso(MotivoRetrasoEntity motivo, String detalle) {
        static final MotivoRetraso NINGUNO = new MotivoRetraso(null, null);

        /** Para el historial de ediciones; null si no hay. */
        String describir() {
            if (motivo != null) {
                return motivo.getNombre();
            }
            return detalle != null ? "Otro: " + detalle : null;
        }
    }

    /**
     * Desde el móvil nunca se rechaza (pudo registrarse sin señal con una lista vieja): un motivo que ya no
     * existe se pierde, pero el texto de «Otro» se guarda; uno quitado de la lista se guarda igual (el operario
     * lo eligió). El servidor no lo exige: las colas de móviles anteriores a esta pregunta no lo traen.
     */
    private MotivoRetraso motivoRetrasoDelMovil(java.util.UUID uuidCliente, Long motivoId, String detalle) {
        if (motivoId != null) {
            var motivo = motivoRetrasoRepository.findById(motivoId);
            if (motivo.isPresent()) {
                return new MotivoRetraso(motivo.get(), null);
            }
            log.warn("Visita {} con el motivo de retraso {} que no existe: se guarda sin él", uuidCliente, motivoId);
        }
        String texto = textoMotivoRetraso(detalle);
        return texto == null ? MotivoRetraso.NINGUNO : new MotivoRetraso(null, texto);
    }

    /**
     * Edición: ambos null = no se cambia; id = ese motivo (uno quitado de la lista solo si ya era el de la
     * visita); id null + texto = «Otro motivo»; id null + texto vacío = se quita.
     */
    private MotivoRetraso motivoRetrasoEditado(EjecucionEntity actual, Long motivoId, String detalle) {
        if (motivoId == null && detalle == null) {
            return new MotivoRetraso(actual.getMotivoRetraso(), actual.getMotivoRetrasoDetalle());
        }
        if (motivoId != null) {
            MotivoRetrasoEntity motivo = motivoRetrasoRepository.findById(motivoId)
                    .orElseThrow(() -> new BadRequestException("Motivo de retraso desconocido: id=" + motivoId));
            boolean eraElDeLaVisita = actual.getMotivoRetraso() != null && actual.getMotivoRetraso().getId().equals(motivoId);
            if (!Boolean.TRUE.equals(motivo.getStatus()) && !eraElDeLaVisita) {
                throw new BadRequestException("El motivo «" + motivo.getNombre() + "» ya no está en la lista");
            }
            return new MotivoRetraso(motivo, null);
        }
        if (detalle.isBlank()) {
            return MotivoRetraso.NINGUNO;
        }
        String texto = detalle.trim().replaceAll("\\s+", " ");
        if (texto.length() > LARGO_MAXIMO_MOTIVO_RETRASO) {
            throw new BadRequestException("El motivo del retraso admite máximo " + LARGO_MAXIMO_MOTIVO_RETRASO + " caracteres");
        }
        return new MotivoRetraso(null, texto);
    }

    private static String textoMotivoRetraso(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String limpio = texto.trim().replaceAll("\\s+", " ");
        return limpio.length() > LARGO_MAXIMO_MOTIVO_RETRASO ? limpio.substring(0, LARGO_MAXIMO_MOTIVO_RETRASO) : limpio;
    }

    private static String textoOtro(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String limpio = texto.trim().replaceAll("\\s+", " ");
        return limpio.length() > LARGO_MAXIMO_OTRO ? limpio.substring(0, LARGO_MAXIMO_OTRO) : limpio;
    }

    /** Nombres ordenados y separados por coma, para el historial de ediciones; null si no hay ninguno. */
    private static <T> String nombres(Set<T> items, Function<T, String> nombre) {
        return items.isEmpty() ? null : items.stream().map(nombre).sorted().collect(Collectors.joining(", "));
    }

    private static void requerido(Object valor, String campo) {
        if (valor == null) {
            throw new BadRequestException(campo + " es obligatorio.");
        }
    }

    /** Fechas imposibles (1900, 2099) entraban y aparecían como años con datos en la web. */
    private static final LocalDate FECHA_MINIMA = LocalDate.of(2000, 1, 1);
    private static final java.time.format.DateTimeFormatter DD_MM = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /**
     * Holgado a propósito: el móvil muestra 500 pero hasta ahora no cortaba el texto, y un
     * registro ya encolado que el backend rechace se quedaría reintentando para siempre.
     */
    static final int LARGO_MAXIMO_TEXTO = 2000;
    private static final int AÑOS_FUTUROS_PERMITIDOS = 5;

    private void validarPeriodo(LocalDate fecha, Integer mes, Integer semana) {
        requerido(fecha, "fecha");
        requerido(mes, "mesEjecucion");
        requerido(semana, "semanaEjecucion");
        // Una visita no puede ser de una fecha futura (S-01): un celular con la hora adelantada o un
        // error al digitar entraba en los indicadores. Un día de holgura por la zona horaria.
        // El mes/semana de ejecución sí puede diferir de la fecha: el móvil deja asignar la visita
        // a otro periodo a propósito (periodoAjustadoManualmente).
        LocalDate fechaMaxima = calendario.hoy().plusDays(diasFuturosVisita);
        if (fecha.isBefore(FECHA_MINIMA)) {
            throw new BadRequestException("fecha fuera de rango: " + fecha + " (debe ser desde " + FECHA_MINIMA + ").");
        }
        if (fecha.isAfter(fechaMaxima)) {
            throw new BadRequestException("La fecha de la visita (" + fecha.format(DD_MM)
                    + ") es futura. Revise la fecha y la hora del celular.");
        }
        if (mes < 1 || mes > 12) {
            throw new BadRequestException("mesEjecucion debe estar entre 1 y 12: " + mes);
        }
        if (semana < 1 || semana > 4) {
            throw new BadRequestException("semanaEjecucion debe estar entre 1 y 4: " + semana);
        }
    }

    private static void validarLargo(String texto, String campo) {
        if (texto != null && texto.length() > LARGO_MAXIMO_TEXTO) {
            throw new BadRequestException(campo + " supera el máximo de " + LARGO_MAXIMO_TEXTO + " caracteres.");
        }
    }

    private void validarCoherencia(String disciplina, String tipoMantenimiento, String tipoActividad,
            Long actividadId, String motivoNoCatalogado, String resultado, String observaciones,
            String descripcionLibre) {
        // Set.of(...).contains(null) lanza NPE: un null llegaba como 500 en vez de 400.
        if (tipoMantenimiento == null || !TIPO_MANTENIMIENTO_VALIDOS.contains(tipoMantenimiento)) {
            throw new BadRequestException("tipoMantenimiento inválido: " + tipoMantenimiento);
        }
        if (resultado == null || !RESULTADO_VALIDOS.contains(resultado)) {
            throw new BadRequestException("resultado inválido: " + resultado);
        }
        if (tipoActividad == null || !TIPO_ACTIVIDAD_VALIDOS.contains(tipoActividad)) {
            throw new BadRequestException(
                    "tipoActividad inválido para disciplina " + disciplina + ": " + tipoActividad);
        }
        // Con «Conforme» no hay nada que explicar (QA 2026-12-21): pueden ir vacías y se guardan como "".
        if ((observaciones == null || observaciones.isBlank()) && !"CONFORME".equals(resultado)) {
            throw new BadRequestException("observaciones es obligatorio cuando el resultado no es Conforme.");
        }
        validarLargo(observaciones, "observaciones");
        validarLargo(descripcionLibre, "descripcionLibre");

        boolean tieneActividad = actividadId != null;
        if (!tieneActividad) {
            if (motivoNoCatalogado == null) {
                throw new BadRequestException("motivoNoCatalogado es obligatorio cuando actividadId es null.");
            }
            if (!MOTIVO_NO_CATALOGADO_VALIDOS.contains(motivoNoCatalogado)) {
                throw new BadRequestException(
                        "motivoNoCatalogado inválido para disciplina " + disciplina + ": " + motivoNoCatalogado);
            }
            if (descripcionLibre == null || descripcionLibre.isBlank()) {
                throw new BadRequestException("descripcionLibre es obligatoria cuando actividadId es null.");
            }
        } else if (motivoNoCatalogado != null) {
            throw new BadRequestException("motivoNoCatalogado debe ser null cuando actividadId no es null.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void exigirQueSeaSuya(Long ejecucionId, UserPrincipal usuario) {
        EjecucionEntity visita = ejecucionRepository.findById(ejecucionId)
                .orElseThrow(() -> new ResourceNotFoundException("Ejecución no encontrada: id=" + ejecucionId));
        if (visita.getUsuario() == null || usuario == null || !visita.getUsuario().getId().equals(usuario.id())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo puedes cambiar las visitas que registraste tú");
        }
    }

    @Override
    @Transactional
    public EjecucionResponse editarEjecucion(Long id, EjecucionEditRequest request, UserPrincipal usuario) {
        if (request.motivoEdicion() == null || request.motivoEdicion().trim().length() < 15) {
            throw new BadRequestException("motivoEdicion debe tener al menos 15 caracteres.");
        }

        validarPeriodo(request.fecha(), request.mesEjecucion(), request.semanaEjecucion());
        validarLargo(request.motivoEdicion(), "motivoEdicion");
        EjecucionEntity entity = ejecucionRepository.findByIdParaEditar(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ejecución no encontrada: id=" + id));
        // S-03: si otra persona la editó después de que se abrió el formulario, no se pisan sus cambios.
        if (request.version() != null && !request.version().equals(entity.getVersion())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Otra persona cambió esta visita mientras "
                    + "la editabas. Recarga para ver la versión nueva y vuelve a aplicar tus cambios.");
        }

        // Un registro que viene de una cita del cronograma o de una orden de trabajo conserva su actividad.
        Long actividadActualId = entity.getActividad() != null ? entity.getActividad().getId() : null;
        if (entity.getProgramacion() != null && !Objects.equals(request.actividadId(), actividadActualId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La actividad de un registro del cronograma no se puede cambiar");
        }
        if (entity.getOrden() != null && !Objects.equals(request.actividadId(), actividadActualId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La actividad de un registro de una orden de trabajo no se puede cambiar");
        }
        // Pasar a Conforme un hallazgo que tiene una orden en curso la dejaría huérfana (el operario la
        // seguiría viendo para corregir algo que ya no existe): primero hay que anularla.
        if ("CONFORME".equals(request.resultado()) && !"CONFORME".equals(entity.getResultado())) {
            ordenTrabajoRepository.vigenteDeHallazgo(entity.getId()).filter(OrdenTrabajoEntity::enCurso).ifPresent(o -> {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Este hallazgo tiene la orden de trabajo "
                        + o.getConsecutivo() + " en curso: pida al supervisor que la anule antes de marcarlo Conforme.");
            });
        }

        String disciplina = entity.getDisciplina().getCodigo();
        validarCoherencia(disciplina, request.tipoMantenimiento(), request.tipoActividad(),
                request.actividadId(), request.motivoNoCatalogado(), request.resultado(),
                request.observaciones(), request.descripcionLibre());

        ActividadEntity actividad = null;
        if (request.actividadId() != null) {
            actividad = actividadRepository.findById(request.actividadId())
                    .orElseThrow(() -> new ResourceNotFoundException("Actividad no encontrada: id=" + request.actividadId()));
            // Solo al cambiarla: un registro viejo que ya la tiene se puede seguir corrigiendo.
            if (!actividad.getId().equals(actividadActualId)
                    && !actividad.getDisciplina().getId().equals(entity.getDisciplina().getId())) {
                throw new BadRequestException("actividad inválida para disciplina " + disciplina + ": id="
                        + actividad.getId() + " es de " + actividad.getDisciplina().getCodigo());
            }
        }

        // null = el cliente no los envía (Civil, móvil anterior): se dejan como estaban.
        Set<ConjuntoEntity> conjuntos = request.conjuntoIds() == null ? entity.getConjuntos()
                : marcasDeVisita.conjuntos(request.conjuntoIds(), entity.getDisciplina(), true);
        if (request.conjuntoIds() != null && conjuntoObligatorio(entity.getDisciplina()) && conjuntos.isEmpty()
                && textoOtro(request.conjuntoOtro() != null ? request.conjuntoOtro() : entity.getConjuntoOtro()) == null) {
            throw new BadRequestException("En " + disciplina + " hay que marcar al menos un conjunto");
        }
        conjuntos = new HashSet<>(conjuntos);
        boolean tocaElementos = request.elementosMarcados() != null || request.elementosOtros() != null
                || request.elementoIds() != null;
        List<MarcasDeVisita.Marca> marcas = tocaElementos
                ? marcasDeVisita.deLaVisita(request.elementosMarcados(), request.elementosOtros(), request.elementoIds(),
                        conjuntos, entity.getDisciplina(), entity.getEstacion(), true, entity.getElementos())
                : MarcasDeVisita.guardadas(entity);
        // Un conjunto que se quita se lleva sus elementos.
        if (request.conjuntoIds() != null && !tocaElementos) {
            Set<ConjuntoEntity> finales = conjuntos;
            marcas = marcas.stream().filter(m -> m.conjunto() == null || finales.contains(m.conjunto())).toList();
        }
        marcas = MarcasDeVisita.soloConHallazgo(marcas, request.resultado());
        MotivoRetraso motivoRetraso = motivoRetrasoEditado(entity, request.motivoRetrasoId(), request.motivoRetrasoDetalle());
        String conjuntoOtro = request.conjuntoOtro() == null ? entity.getConjuntoOtro() : textoOtro(request.conjuntoOtro());
        String elementoOtro = request.elementoOtro() == null ? entity.getElementoOtro() : textoOtro(request.elementoOtro());
        if (request.criticoOtro() != null && !request.criticoOtro().isBlank()
                && !Boolean.TRUE.equals(entity.getDisciplina().getUsaCriticos())) {
            throw new BadRequestException("En " + disciplina + " no se registran componentes críticos");
        }
        String criticoOtro = request.criticoOtro() == null ? entity.getCriticoOtro()
                : criticoOtro(request.criticoOtro(), entity.getDisciplina());

        List<CambioCampo> cambios = calcularCambios(entity, request, actividad);
        agregarSiCambio(cambios, "conjuntos", nombres(entity.getConjuntos(), ConjuntoEntity::getNombre),
                nombres(conjuntos, ConjuntoEntity::getNombre));
        agregarSiCambio(cambios, "elementos",
                MarcasDeVisita.describir(MarcasDeVisita.guardadas(entity)),
                MarcasDeVisita.describir(marcas));
        agregarSiCambio(cambios, "conjuntoOtro", entity.getConjuntoOtro(), conjuntoOtro);
        agregarSiCambio(cambios, "elementoOtro", entity.getElementoOtro(), elementoOtro);
        agregarSiCambio(cambios, "criticoOtro", entity.getCriticoOtro(), criticoOtro);
        agregarSiCambio(cambios, "motivoRetraso",
                new MotivoRetraso(entity.getMotivoRetraso(), entity.getMotivoRetrasoDetalle()).describir(),
                motivoRetraso.describir());
        String repuestosAntes = HojaVidaVisita.describirRepuestos(entity.getRepuestos());
        String horasAntes = HojaVidaVisita.describirLecturas(entity.getLecturasHoras());
        LocalDate fechaAntes = entity.getFecha();

        String resultadoAnterior = entity.getResultado();

        entity.setFecha(request.fecha());
        entity.setMesEjecucion(request.mesEjecucion());
        entity.setSemanaEjecucion(request.semanaEjecucion());
        entity.setTipoMantenimiento(request.tipoMantenimiento());
        entity.setTipoActividad(request.tipoActividad());
        entity.setActividad(actividad);
        entity.setMotivoNoCatalogado(actividad == null ? request.motivoNoCatalogado() : null);
        entity.setResultado(request.resultado());
        entity.setObservaciones(Objects.requireNonNullElse(request.observaciones(), "").trim());
        entity.setDescripcionLibre(actividad == null ? request.descripcionLibre() : null);
        entity.setConjuntos(new HashSet<>(conjuntos));
        MarcasDeVisita.aplicar(entity, marcas);
        entity.setConjuntoOtro(conjuntoOtro);
        entity.setElementoOtro(elementoOtro);
        if (!Objects.equals(entity.getCriticoOtro(), criticoOtro)) {
            entity.setCriticoOtro(criticoOtro);
            entity.setCriticoOtroVisto(false); // otro texto: el administrador lo vuelve a revisar
        }
        entity.setMotivoRetraso(motivoRetraso.motivo());
        entity.setMotivoRetrasoDetalle(motivoRetraso.detalle());

        // Hoja de vida (null = el cliente no los envía: se dejan como estaban). Si la edición falla más
        // abajo, la transacción se deshace y nada de esto queda.
        if (Boolean.TRUE.equals(entity.getDisciplina().getUsaRepuestos())) {
            if (request.lecturasHoras() != null) {
                hojaVidaVisita.aplicarLecturas(entity, request.lecturasHoras(), true);
            }
            if (request.repuestos() != null) {
                hojaVidaVisita.aplicarRepuestos(entity, request.repuestos(), true);
            } else if (!fechaAntes.equals(entity.getFecha())) {
                hojaVidaVisita.recalcularProximos(entity);
            }
        } else if (request.repuestos() != null && !request.repuestos().isEmpty()) {
            throw new BadRequestException("En " + disciplina + " no se registran repuestos");
        }
        agregarSiCambio(cambios, "repuestos", repuestosAntes, HojaVidaVisita.describirRepuestos(entity.getRepuestos()));
        agregarSiCambio(cambios, "horas", horasAntes, HojaVidaVisita.describirLecturas(entity.getLecturasHoras()));
        if (cambios.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La edición no modifica ningún campo");
        }
        entity.subirVersion();
        ejecucionRepository.save(entity);

        UserEntity usuarioEntity = userRepositoryJpa.getUserEntityById(usuario.id());
        sincronizarSeguimiento(entity, resultadoAnterior, usuarioEntity);
        ejecucionEdicionRepository.save(EjecucionEdicionEntity.builder()
                .ejecucion(entity)
                .usuario(usuarioEntity)
                .motivo(request.motivoEdicion().trim())
                .cambios(CambioCampo.aJson(cambios))
                .build());

        saveActionUseCase.save("El usuario " + usuarioEntity.getUsername()
                + " editó la ejecución #" + entity.getId() + " en la estación " + entity.getEstacion().getNombre());
        eventos.ejecucionCambio(entity.getEstacion().getId(), entity.getId(), "EDITADA");

        return toResponse(entity);
    }

    @Override
    @Transactional
    public EvidenciaResponse agregarEvidencia(Long ejecucionId, MultipartFile file) throws IOException {
        EjecucionEntity ejecucion = ejecucionRepository.findById(ejecucionId)
                .orElseThrow(() -> new ResourceNotFoundException("Ejecución no encontrada: id=" + ejecucionId));

        var stored = evidenciaStorageService.store(file, ejecucionId);
        borrarArchivoSiNoSeGuarda(stored.rutaRelativa());

        // Idempotente por (ejecucionId, hash): WorkManager reintenta la subida ante
        // cualquier fallo de red, incluido un timeout justo después de que el servidor
        // ya guardó el archivo. Sin esto, ese reintento crearía una foto duplicada.
        var existente = evidenciaRepository.findByEjecucion_IdAndHashSha256(ejecucionId, stored.hashSha256());
        if (existente.isPresent()) {
            evidenciaStorageService.delete(stored.rutaRelativa());
            return EvidenciaResponse.fromEntity(existente.get());
        }

        EvidenciaEntity entity = EvidenciaEntity.builder()
                .ejecucion(ejecucion)
                .rutaArchivo(stored.rutaRelativa())
                .nombreOriginal(stored.nombreOriginal())
                .hashSha256(stored.hashSha256())
                .build();

        EvidenciaEntity guardada = evidenciaRepository.save(entity);
        // S-05/H-26: la foto también queda en la auditoría (el usuario sale de la sesión).
        saveActionUseCase.save("Se agregó una foto a la ejecución #" + ejecucionId
                + " en la estación " + ejecucion.getEstacion().getNombre());
        return EvidenciaResponse.fromEntity(guardada);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Optional<EvidenciaResponse> buscarEvidencia(Long ejecucionId, MultipartFile file) throws IOException {
        return evidenciaRepository.findByEjecucion_IdAndHashSha256(ejecucionId, evidenciaStorageService.hash(file))
                .map(EvidenciaResponse::fromEntity);
    }

    /**
     * El archivo se escribe antes de insertar la fila: si la transacción no se confirma (dos subidas
     * simultáneas de la misma foto chocan con el índice único de V39, o cualquier otro error), se borra.
     * Sin esto quedaban fotos huérfanas en disco.
     */
    private void borrarArchivoSiNoSeGuarda(String rutaRelativa) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    try {
                        evidenciaStorageService.delete(rutaRelativa);
                    } catch (IOException e) {
                        log.warn("No se pudo borrar la foto que no quedó guardada: {}", rutaRelativa, e);
                    }
                }
            }
        });
    }

    @Override
    public EjecucionResponse obtenerEjecucion(Long id) {
        EjecucionEntity entity = ejecucionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ejecución no encontrada: id=" + id));
        return toResponse(entity);
    }

    @Override
    public EjecucionResponse obtenerEjecucionPorProgramacion(Long programacionId) {
        EjecucionEntity entity = ejecucionRepository.findFirstByProgramacion_IdOrderByIdDesc(programacionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No hay ejecución registrada para la cita: programacionId=" + programacionId));
        return toResponse(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ObservacionesFrecuentesResponse> observacionesFrecuentes(String disciplina, Integer limite) {
        int tope = limite == null ? 5 : Math.max(1, Math.min(10, limite));
        Map<String, List<String>> porTipo = new java.util.LinkedHashMap<>();
        for (Object[] fila : ejecucionRepository.observacionesFrecuentes(disciplina, tope)) {
            porTipo.computeIfAbsent(((String) fila[0]).trim(), k -> new ArrayList<>()).add((String) fila[1]);
        }
        return porTipo.entrySet().stream()
                .map(e -> new ObservacionesFrecuentesResponse(e.getKey(), e.getValue()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> criticosFrecuentes(String disciplina, Integer limite) {
        int tope = limite == null ? 10 : Math.max(1, Math.min(30, limite));
        return ejecucionRepository.criticosFrecuentes(disciplina, tope);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<EjecucionResponse> listarEjecuciones(
            Long estacionId, LocalDate fechaInicio, LocalDate fechaFin, Boolean esProgramada,
            List<String> resultado, Long actividadId, String tipoMantenimiento, String tipoActividad,
            List<String> seguimiento, String disciplina, Boolean conOrden, Long elementoId, String buscar,
            Pageable pageable) {
        // Sin rango: todo lo que el registro acepta (ver validarPeriodo). Antes el tope era "hoy" en la
        // zona del servidor, y una visita con fecha de mañana (teléfono en UTC de noche, que en Colombia
        // todavía es hoy) no aparecía en la lista aunque ya estaba guardada.
        LocalDate desde = fechaInicio != null ? fechaInicio : FECHA_MINIMA;
        LocalDate hasta = fechaFin != null ? fechaFin : LocalDate.of(calendario.anioActual() + AÑOS_FUTUROS_PERMITIDOS, 12, 31);
        var spec = EjecucionSpecifications.filtrar(
                estacionId, desde, hasta, esProgramada, resultado, actividadId, tipoMantenimiento, tipoActividad,
                seguimiento, disciplina, conOrden, elementoId)
                .and(EjecucionSpecifications.buscar(buscar));
        Page<EjecucionEntity> pagina = ejecucionRepository.findAll(spec,
                Paginas.estable(pageable, Sort.by(Sort.Direction.DESC, "fecha")));
        Map<Long, EjecucionResponse> respuestas = toResponses(pagina.getContent());
        return pagina.map(e -> respuestas.get(e.getId()));
    }

    private EjecucionResponse toResponse(EjecucionEntity entity) {
        return toResponses(List.of(entity)).get(entity.getId());
    }

    /**
     * Fotos, ediciones, seguimiento y orden vigente de varias ejecuciones con una consulta por tipo.
     * Antes eran cuatro consultas por fila: listar 200 visitas tardaba más de 2 s.
     */
    private Map<Long, EjecucionResponse> toResponses(List<EjecucionEntity> entidades) {
        List<Long> ids = entidades.stream().map(EjecucionEntity::getId).toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<EvidenciaResponse>> evidencias = evidenciaRepository.findByEjecucion_IdInOrderByIdAsc(ids).stream()
                .collect(Collectors.groupingBy(e -> e.getEjecucion().getId(),
                        Collectors.mapping(EvidenciaResponse::fromEntity, Collectors.toList())));
        Map<Long, List<EjecucionEdicionResponse>> ediciones = ejecucionEdicionRepository
                .findByEjecucion_IdInOrderByEditadoEnAsc(ids).stream()
                .collect(Collectors.groupingBy(e -> e.getEjecucion().getId(),
                        Collectors.mapping(EjecucionEdicionResponse::fromEntity, Collectors.toList())));
        Map<Long, HallazgoSeguimientoEntity> seguimientos = hallazgoSeguimientoRepository.findByEjecucion_IdIn(ids).stream()
                .filter(HallazgoSeguimientoEntity::getStatus)
                .collect(Collectors.toMap(s -> s.getEjecucion().getId(), Function.identity(), (a, b) -> a));
        Map<Long, OrdenTrabajoEntity> ordenes = seguimientos.isEmpty() ? Map.of()
                : ordenTrabajoRepository.vigentesDeHallazgos(List.copyOf(seguimientos.keySet())).stream()
                        .collect(Collectors.toMap(o -> o.getEjecucionOrigen().getId(), Function.identity(), (a, b) -> a));

        Map<Long, EjecucionResponse> respuestas = new HashMap<>();
        for (EjecucionEntity entity : entidades) {
            Long id = entity.getId();
            HallazgoSeguimientoEntity s = seguimientos.get(id);
            respuestas.put(id, EjecucionResponse.fromEntity(entity,
                    evidencias.getOrDefault(id, List.of()),
                    ediciones.getOrDefault(id, List.of()),
                    s == null ? null : SeguimientoResponse.fromEntity(s, ordenes.get(id))));
        }
        return respuestas;
    }
}
