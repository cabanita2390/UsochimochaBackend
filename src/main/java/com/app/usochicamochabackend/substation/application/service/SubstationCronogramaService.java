package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import com.app.usochicamochabackend.substation.application.dto.AniosCronogramaResponse;
import com.app.usochicamochabackend.substation.application.dto.AsignacionResultado;
import com.app.usochicamochabackend.substation.application.dto.AsignarCitasRequest;
import com.app.usochicamochabackend.substation.application.dto.CambiarSemanaRequest;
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
import com.app.usochicamochabackend.substation.infrastructure.entity.ActividadEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ProgramacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.PublicacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.CronogramaCambioEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.PublicacionSemanaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.SolicitudPublicacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ActividadRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ProgramacionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.PublicacionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.CronogramaCambioRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.PublicacionSemanaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.SolicitudPublicacionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class SubstationCronogramaService implements SubstationCronogramaUseCase {

    private final ProgramacionRepository programacionRepository;
    private final PublicacionRepository publicacionRepository;
    private final PublicacionSemanaRepository publicacionSemanaRepository;
    private final CronogramaCambioRepository cambioRepository;
    private final SolicitudPublicacionRepository solicitudRepository;
    private final CalendarioMantenimiento calendario;
    private final ActividadRepository actividadRepository;
    private final EstacionRepository estacionRepository;
    private final EjecucionRepository ejecucionRepository;
    private final UserRepositoryJpa userRepositoryJpa;
    private final SaveActionUseCase saveActionUseCase;

    @Override
    @Transactional(readOnly = true)
    public CronogramaResponse obtenerCronograma(Integer anio, String disciplina, UserPrincipal usuario) {
        List<CronogramaResponse.Cita> todas = programacionRepository.citasDelCronograma(anio).stream()
                .map(SubstationCronogramaService::aCita)
                .toList();

        // El borrador se publica completo (todas las disciplinas), así que la barra lo cuenta
        // entero aunque la grilla esté filtrada.
        int altas = (int) todas.stream().filter(c -> ProgramacionEntity.BORRADOR.equals(c.estado())).count();
        // Las bajas incluyen las de estaciones desactivadas (no salen en la grilla, pero se publican).
        int bajas = programacionRepository.countByAnioAndStatusTrueAndPendienteRetiroTrue(anio);
        int semanas = programacionRepository.countByAnioAndStatusTrueAndCambioSemanaTrue(anio);

        PublicacionEntity ultima = publicacionRepository.findFirstByAnioAndRevertidaFalseOrderByIdDesc(anio)
                .orElse(null);
        boolean puedeDeshacer = ultima != null && !ultima.getInicial() && altas + bajas + semanas == 0;

        List<CronogramaResponse.Cita> citas = disciplina == null || disciplina.isBlank()
                ? todas
                : todas.stream().filter(c -> c.disciplina().equals(disciplina)).toList();

        return new CronogramaResponse(
                anio,
                calendario.anioActual(),
                calendario.mesActual(),
                ultima == null ? null : aUltimaPublicacion(ultima),
                new CronogramaResponse.Borrador(altas, bajas, semanas),
                solicitudRepository.findFirstByAnioAndEstado(anio, SolicitudPublicacionEntity.PENDIENTE)
                        .map(SolicitudPublicacionResponse::fromEntity).orElse(null),
                ultimaRechazada(anio, ultima, altas + bajas + semanas),
                ultima != null && !esAdmin(autor(usuario)),
                puedeDeshacer,
                citas);
    }

    @Override
    @Transactional
    public AsignacionResultado asignar(AsignarCitasRequest request, UserPrincipal usuario) {
        validarAnioProgramable(request.anio());
        UserEntity autor = exigirBorradorEditable(request.anio(), usuario);
        ActividadEntity actividad = actividadRepository.findById(request.actividadId())
                .filter(ActividadEntity::getStatus)
                .filter(a -> !Boolean.TRUE.equals(a.getDeUnUso())) // la de una orden no se programa
                .orElseThrow(() -> badRequest("Actividad inexistente o inactiva: id=" + request.actividadId()));
        boolean sinMes = Boolean.TRUE.equals(request.sinMes());
        List<Integer> pedidos = request.meses() == null ? List.of() : request.meses();
        if (sinMes && !pedidos.isEmpty()) {
            throw badRequest("Una cita sin mes no lleva meses");
        }
        if (sinMes && request.semana() != null) {
            throw badRequest("Una cita sin mes no lleva semana");
        }
        validarSemana(request.semana());
        if (!sinMes && pedidos.isEmpty()) {
            throw badRequest("Elija al menos un mes o «Sin mes fijo»");
        }
        if (pedidos.stream().anyMatch(m -> m == null || m < 1 || m > 12)) {
            throw badRequest("Los meses deben estar entre 1 y 12");
        }
        // La cita sin mes (V62) es una sola por estación y actividad, con mes null.
        List<Integer> meses = sinMes ? java.util.Collections.singletonList(null)
                : pedidos.stream().distinct().sorted().toList();
        List<Long> estacionIds = request.estacionIds().stream().distinct().toList();
        Map<Long, EstacionEntity> estaciones = estacionRepository.findAllById(estacionIds).stream()
                .collect(Collectors.toMap(EstacionEntity::getId, Function.identity()));
        if (estaciones.size() != estacionIds.size()) {
            throw badRequest("Alguna estación no existe");
        }

        Set<String> vigentes = clavesVigentes(request.anio());
        int creadas = 0, duplicadas = 0, mesCerrado = 0, inactivas = 0;
        for (Long estacionId : estacionIds) {
            EstacionEntity estacion = estaciones.get(estacionId);
            for (Integer mes : meses) {
                if (!estacion.getStatus()) {
                    inactivas++;
                } else if (calendario.mesCerrado(request.anio(), mes)) {
                    mesCerrado++;
                } else if (!vigentes.add(clave(estacionId, actividad.getId(), mes))) {
                    duplicadas++;
                } else {
                    guardarNueva(nuevoBorrador(request.anio(), mes, request.semana(), estacion, actividad, autor));
                    creadas++;
                }
            }
        }

        if (creadas > 0) {
            saveActionUseCase.save("El usuario " + autor.getUsername() + " ha asignado " + creadas
                    + " citas de " + actividad.getNombre() + " en el cronograma " + request.anio() + " (borrador)");
        }
        return new AsignacionResultado(creadas, duplicadas, mesCerrado, inactivas);
    }

    @Override
    @Transactional
    public void quitar(Long citaId, UserPrincipal usuario) {
        ProgramacionEntity cita = citaVigente(citaId);
        exigirBorradorEditable(cita.getAnio(), usuario);
        if (ejecucionRepository.existsByProgramacion_Id(citaId)) {
            throw conflicto("No se puede quitar una cita que ya tiene una ejecución registrada");
        }
        if (calendario.mesCerrado(cita.getAnio(), cita.getMes())) {
            throw conflicto("No se puede quitar una cita de un mes cerrado");
        }
        if (ProgramacionEntity.BORRADOR.equals(cita.getEstado())) {
            cita.setStatus(false); // alta sin publicar: se descarta
        } else {
            cita.setPendienteRetiro(true); // el móvil la sigue viendo hasta publicar
            cita.olvidarCambioDeSemana(); // se quita: ya no importa en qué semana iba a quedar
        }
        programacionRepository.save(cita);
        saveActionUseCase.save("El usuario " + usuario.username() + " ha quitado del cronograma "
                + cita.getAnio() + " la cita " + describir(cita) + " (borrador)");
    }

    @Override
    @Transactional
    public void restaurar(Long citaId, UserPrincipal usuario) {
        ProgramacionEntity cita = citaVigente(citaId);
        exigirBorradorEditable(cita.getAnio(), usuario);
        if (!cita.getPendienteRetiro()) {
            throw conflicto("La cita no está marcada para quitar");
        }
        if (!cita.getEstacion().getStatus()) {
            throw conflicto("La estación " + cita.getEstacion().getNombre() + " está desactivada: actívela antes de restaurar la cita");
        }
        if (!cita.getActividad().getStatus()) {
            throw conflicto("La actividad " + cita.getActividad().getNombre() + " está desactivada: actívela antes de restaurar la cita");
        }
        cita.setPendienteRetiro(false);
        programacionRepository.save(cita);
        saveActionUseCase.save("El usuario " + usuario.username() + " ha restaurado en el cronograma "
                + cita.getAnio() + " la cita " + describir(cita));
    }

    /** Todas o ninguna: si una no se puede mover, el usuario ve por qué y no queda la mitad acomodada. */
    @Override
    @Transactional
    public void cambiarSemana(CambiarSemanaRequest request, UserPrincipal usuario) {
        validarSemana(request.semana());
        // En orden de id, para que dos personas acomodando a la vez no se bloqueen entre sí.
        List<ProgramacionEntity> citas = request.citaIds().stream().distinct().sorted().map(this::citaVigente).toList();
        citas.stream().map(ProgramacionEntity::getAnio).distinct().forEach(a -> exigirBorradorEditable(a, usuario));
        for (ProgramacionEntity c : citas) {
            if (c.getMes() == null) {
                throw badRequest("La cita " + describir(c) + " no tiene mes: no se puede poner en una semana");
            }
            if (c.getPendienteRetiro()) {
                throw conflicto("La cita " + describir(c) + " se va a quitar: restáurela antes de cambiarle la semana");
            }
            if (ejecucionRepository.existsByProgramacion_Id(c.getId())) {
                throw conflicto("La cita " + describir(c) + " ya se ejecutó");
            }
            if (calendario.mesCerrado(c.getAnio(), c.getMes())) {
                throw conflicto("La cita " + describir(c) + " es de un mes cerrado");
            }
            if (ProgramacionEntity.BORRADOR.equals(c.getEstado())) {
                c.setSemana(request.semana());
            } else if (java.util.Objects.equals(c.getSemana(), request.semana())) {
                c.olvidarCambioDeSemana(); // volvió a la publicada
            } else {
                c.setSemanaNueva(request.semana());
                c.setCambioSemana(true);
            }
        }
        programacionRepository.saveAll(citas);
        ProgramacionEntity primera = citas.get(0);
        saveActionUseCase.save("El usuario " + usuario.username() + " ha puesto en "
                + (request.semana() == null ? "«sin semana»" : "la semana " + request.semana()) + " "
                + (citas.size() == 1 ? "la cita " + describir(primera) : citas.size() + " citas")
                + " del cronograma " + primera.getAnio() + " (borrador)");
    }

    /**
     * Copia las citas publicadas de un año al borrador de otro, también las sin mes (V62): en el destino quedan sin
     * mes, con plazo hasta su 31/12. Lo que ya está (misma estación, actividad y mes, o sin mes) no se repite.
     */
    @Override
    @Transactional
    public AsignacionResultado copiarAnio(CopiarAnioRequest request, UserPrincipal usuario) {
        int origen = request.anioOrigen(), destino = request.anioDestino();
        validarAnioProgramable(destino);
        if (origen == destino) {
            throw badRequest("El año de destino debe ser distinto al de origen");
        }
        if (programacionRepository.existsByAnioAndStatusTrueAndEstado(destino, ProgramacionEntity.PUBLICADA)) {
            throw conflicto("El cronograma " + destino + " ya tiene citas publicadas");
        }
        UserEntity autor = exigirBorradorEditable(destino, usuario);

        Set<String> vigentes = clavesVigentes(destino);
        int creadas = 0, duplicadas = 0, mesCerrado = 0, inactivas = 0;
        for (ProgramacionEntity c : programacionRepository.findByAnioAndStatusTrueAndEstado(origen, ProgramacionEntity.PUBLICADA)) {
            if (!c.getActividad().getStatus()) {
                continue; // actividad desactivada: no se programa más
            }
            if (!c.getEstacion().getStatus()) {
                inactivas++;
            } else if (calendario.mesCerrado(destino, c.getMes())) {
                mesCerrado++;
            } else if (!vigentes.add(clave(c.getEstacion().getId(), c.getActividad().getId(), c.getMes()))) {
                duplicadas++;
            } else {
                guardarNueva(nuevoBorrador(destino, c.getMes(), c.getSemana(), c.getEstacion(), c.getActividad(), autor));
                creadas++;
            }
        }

        saveActionUseCase.save("El usuario " + autor.getUsername() + " ha copiado " + creadas
                + " citas del cronograma " + origen + " al " + destino + " (borrador)");
        return new AsignacionResultado(creadas, duplicadas, mesCerrado, inactivas);
    }

    @Override
    @Transactional
    public DescarteResultado descartarBorrador(Integer anio, UserPrincipal usuario) {
        UserEntity autor = exigirBorradorEditable(anio, usuario);
        int altas = 0, conservadas = 0;
        for (ProgramacionEntity c : programacionRepository.findByAnioAndStatusTrueAndEstado(anio, ProgramacionEntity.BORRADOR)) {
            if (ejecucionRepository.existsByProgramacion_Id(c.getId())) {
                conservadas++; // nunca se toca una cita con ejecución
                continue;
            }
            c.setStatus(false);
            programacionRepository.save(c);
            altas++;
        }
        List<ProgramacionEntity> retiros = programacionRepository.findByAnioAndStatusTrueAndPendienteRetiroTrue(anio);
        retiros.forEach(c -> c.setPendienteRetiro(false));
        programacionRepository.saveAll(retiros);
        List<ProgramacionEntity> movidas = programacionRepository.findByAnioAndStatusTrueAndCambioSemanaTrue(anio);
        movidas.forEach(ProgramacionEntity::olvidarCambioDeSemana);
        programacionRepository.saveAll(movidas);
        // Solo un administrador llega aquí con una solicitud pendiente: sin borrador ya no hay qué aprobar.
        pendienteParaResponder(anio).ifPresent(s -> responder(s, SolicitudPublicacionEntity.RECHAZADA, autor,
                "Se descartó el borrador", null));

        saveActionUseCase.save("El usuario " + usuario.username() + " ha descartado el borrador del cronograma "
                + anio + " (" + altas + " altas, " + retiros.size() + " retiros, " + movidas.size() + " cambios de semana)");
        return new DescarteResultado(altas, retiros.size(), conservadas);
    }

    @Override
    @Transactional(readOnly = true)
    public ResumenBorradorResponse resumenBorrador(Integer anio) {
        List<ProgramacionEntity> cambios = programacionRepository.cambiosPendientes(anio);
        Map<EstacionEntity, List<ProgramacionEntity>> porEstacion = cambios.stream()
                .collect(Collectors.groupingBy(ProgramacionEntity::getEstacion));
        List<ResumenBorradorResponse.Estacion> estaciones = porEstacion.entrySet().stream()
                .sorted(Comparator.comparing(e -> e.getKey().getNombre()))
                .map(e -> new ResumenBorradorResponse.Estacion(
                        e.getKey().getId(),
                        e.getKey().getNombre(),
                        e.getValue().stream()
                                .map(c -> new ResumenBorradorResponse.Cambio(c.getId(), c.getMes(),
                                        c.getActividad().getNombre(), tipoDeCambio(c),
                                        c.getCambioSemana() ? c.getSemanaNueva() : c.getSemana(),
                                        c.getCambioSemana() ? c.getSemana() : null))
                                .sorted(Comparator.comparing(ResumenBorradorResponse.Cambio::mes,
                                                Comparator.nullsLast(Comparator.naturalOrder()))
                                        .thenComparing(ResumenBorradorResponse.Cambio::tipo)
                                        .thenComparing(ResumenBorradorResponse.Cambio::actividadNombre))
                                .toList()))
                .toList();
        int altas = (int) cambios.stream().filter(SubstationCronogramaService::esAlta).count();
        int bajas = (int) cambios.stream().filter(ProgramacionEntity::getPendienteRetiro).count();
        return new ResumenBorradorResponse(altas, bajas, cambios.size() - altas - bajas, estaciones.size(), estaciones);
    }

    @Override
    @Transactional
    public PublicacionResultado publicar(Integer anio, String comentario, UserPrincipal usuario) {
        UserEntity autor = autor(usuario);
        if (!esAdmin(autor) && publicacionRepository.findFirstByAnioAndRevertidaFalseOrderByIdDesc(anio).isPresent()) {
            throw conflicto("El cronograma " + anio + " ya está publicado: los cambios necesitan la aprobación de un administrador");
        }
        // Un administrador que publica con una solicitud pendiente está publicando ese mismo borrador.
        SolicitudPublicacionEntity pendiente = pendienteParaResponder(anio).orElse(null);
        return publicarBorrador(anio, limpio(comentario), autor, pendiente);
    }

    private PublicacionResultado publicarBorrador(Integer anio, String comentario, UserEntity autor,
            SolicitudPublicacionEntity solicitud) {
        List<ProgramacionEntity> cambios = programacionRepository.cambiosPendientesParaPublicar(anio);
        if (cambios.isEmpty()) {
            throw conflicto("No hay cambios en borrador para publicar");
        }
        PublicacionEntity publicacion = publicacionRepository.save(PublicacionEntity.builder()
                .anio(anio)
                .usuario(autor)
                .publicadoEn(calendario.ahora())
                .altas(0)
                .bajas(0)
                // El porqué del cambio es el del supervisor; lo que conteste el administrador queda en la solicitud.
                .comentario(solicitud != null ? solicitud.getComentario() : comentario)
                .build());

        int altas = 0, bajas = 0, semanas = 0;
        List<PublicacionResultado.NoAplicada> noAplicadas = new ArrayList<>();
        List<CronogramaCambioEntity> aplicados = new ArrayList<>();
        for (ProgramacionEntity c : cambios) {
            if (esAlta(c)) {
                aplicados.add(CronogramaCambioEntity.de(c, CronogramaCambioEntity.ALTA));
                c.setEstado(ProgramacionEntity.PUBLICADA);
                c.setPublicadaEn(publicacion);
                altas++;
            } else if (!c.getPendienteRetiro()) {
                // Solo cambia de semana. Si mientras tanto se ejecutó, ya no importa: queda como estaba.
                if (!ejecucionRepository.existsByProgramacion_Id(c.getId())) {
                    aplicados.add(CronogramaCambioEntity.de(c, CronogramaCambioEntity.SEMANA));
                    publicacionSemanaRepository.save(PublicacionSemanaEntity.builder().publicacion(publicacion)
                            .programacion(c).semanaAntes(c.getSemana()).semanaDespues(c.getSemanaNueva()).build());
                    c.setSemana(c.getSemanaNueva());
                    semanas++;
                }
                c.olvidarCambioDeSemana();
            } else if (ejecucionRepository.existsByProgramacion_Id(c.getId())) {
                // El técnico la ejecutó mientras estaba marcada para quitar: se conserva.
                c.setPendienteRetiro(false);
                noAplicadas.add(new PublicacionResultado.NoAplicada(c.getId(), "Tiene ejecución registrada"));
            } else {
                aplicados.add(CronogramaCambioEntity.de(c, CronogramaCambioEntity.BAJA));
                c.setEstado(ProgramacionEntity.RETIRADA);
                c.setPendienteRetiro(false);
                c.setRetiradaEn(publicacion);
                bajas++;
            }
        }
        programacionRepository.saveAll(cambios);
        aplicados.forEach(x -> x.setPublicacion(publicacion));
        cambioRepository.saveAll(aplicados);
        publicacion.setAltas(altas);
        publicacion.setBajas(bajas);
        publicacion.setSemanas(semanas);
        publicacionRepository.save(publicacion);
        if (solicitud != null) {
            responder(solicitud, SolicitudPublicacionEntity.APROBADA, autor, comentario, publicacion);
        }

        saveActionUseCase.save("El usuario " + autor.getUsername() + " ha publicado a móvil el cronograma "
                + anio + ": +" + altas + " −" + bajas + (semanas > 0 ? ", " + semanas + " cambios de semana" : "")
                + (solicitud != null ? " (pedido por " + solicitud.getSolicitadaPor().getUsername() + ")" : ""));
        return new PublicacionResultado(publicacion.getId(), altas, bajas, semanas, noAplicadas);
    }

    @Override
    @Transactional
    public PublicacionResultado deshacerUltimaPublicacion(Integer anio, UserPrincipal usuario) {
        PublicacionEntity publicacion = publicacionRepository
                .findFirstByAnioAndRevertidaFalseAndInicialFalseOrderByIdDesc(anio)
                .orElseThrow(() -> conflicto("No hay publicaciones para deshacer"));
        if (!programacionRepository.cambiosPendientes(anio).isEmpty()) {
            throw conflicto("Hay cambios en borrador: publíquelos o descártelos antes de deshacer");
        }

        int altas = 0, bajas = 0, semanas = 0;
        List<PublicacionResultado.NoAplicada> noAplicadas = new ArrayList<>();
        List<ProgramacionEntity> modificadas = new ArrayList<>();
        // Altas de esa publicación: vuelven al borrador, salvo las que ya se ejecutaron.
        for (ProgramacionEntity c : programacionRepository
                .findByPublicadaEn_IdAndStatusTrueAndEstado(publicacion.getId(), ProgramacionEntity.PUBLICADA)) {
            if (ejecucionRepository.existsByProgramacion_Id(c.getId())) {
                noAplicadas.add(new PublicacionResultado.NoAplicada(c.getId(), "Tiene ejecución registrada"));
                continue;
            }
            c.setEstado(ProgramacionEntity.BORRADOR);
            c.setPublicadaEn(null);
            modificadas.add(c);
            altas++;
        }
        // Bajas de esa publicación: el móvil las vuelve a ver y quedan en el borrador como "se quitará".
        for (ProgramacionEntity c : programacionRepository
                .findByRetiradaEn_IdAndStatusTrueAndEstado(publicacion.getId(), ProgramacionEntity.RETIRADA)) {
            if (programacionRepository.existsByAnioAndMesAndEstacion_IdAndActividad_IdAndStatusTrueAndEstadoNot(
                    c.getAnio(), c.getMes(), c.getEstacion().getId(), c.getActividad().getId(), ProgramacionEntity.RETIRADA)) {
                noAplicadas.add(new PublicacionResultado.NoAplicada(c.getId(), "Ya hay una cita vigente igual"));
                continue;
            }
            c.setEstado(ProgramacionEntity.PUBLICADA);
            c.setRetiradaEn(null);
            c.setPendienteRetiro(true);
            modificadas.add(c);
            bajas++;
        }
        // Cambios de semana de esa publicación: vuelve la semana anterior y el cambio queda en el borrador.
        for (PublicacionSemanaEntity m : publicacionSemanaRepository.findByPublicacion_IdOrderById(publicacion.getId())) {
            ProgramacionEntity c = m.getProgramacion();
            if (!c.getStatus() || !ProgramacionEntity.PUBLICADA.equals(c.getEstado()) || c.getPendienteRetiro()
                    || ejecucionRepository.existsByProgramacion_Id(c.getId())) {
                continue;
            }
            c.setSemana(m.getSemanaAntes());
            c.setSemanaNueva(m.getSemanaDespues());
            c.setCambioSemana(true);
            modificadas.add(c);
            semanas++;
        }
        programacionRepository.saveAll(modificadas);

        UserEntity autor = userRepositoryJpa.getUserEntityById(usuario.id());
        publicacion.setRevertida(true);
        publicacion.setRevertidaPor(autor);
        publicacion.setRevertidaEn(calendario.ahora());
        publicacionRepository.save(publicacion);

        saveActionUseCase.save("El usuario " + autor.getUsername() + " ha deshecho la publicación #"
                + publicacion.getId() + " del cronograma " + anio + ": " + altas + " altas y " + bajas
                + " bajas vuelven al borrador" + (semanas > 0 ? ", con " + semanas + " cambios de semana" : ""));
        return new PublicacionResultado(publicacion.getId(), altas, bajas, semanas, noAplicadas);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicacionResponse> historialPublicaciones(Integer anio) {
        return publicacionRepository.findByAnioOrderByIdDesc(anio).stream()
                .map(PublicacionResponse::fromEntity)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CronogramaCambioResponse> historialCambios(Integer anio) {
        return cambioRepository.delAnio(anio);
    }

    // ---------------------------------------------------------------------
    // Aprobación de las modificaciones (V76)
    // ---------------------------------------------------------------------

    @Override
    @Transactional
    public SolicitudPublicacionResponse solicitar(SolicitudPublicacionRequest request, UserPrincipal usuario) {
        int anio = request.anio();
        String comentario = limpio(request.comentario());
        if (comentario == null) {
            throw badRequest("Escriba por qué se modifica el cronograma");
        }
        UserEntity autor = exigirBorradorEditable(anio, usuario);
        if (publicacionRepository.findFirstByAnioAndRevertidaFalseOrderByIdDesc(anio).isEmpty()) {
            throw conflicto("El cronograma " + anio + " no se ha publicado: se puede publicar sin aprobación");
        }
        if (solicitudRepository.findFirstByAnioAndEstado(anio, SolicitudPublicacionEntity.PENDIENTE).isPresent()) {
            throw conflicto("Ya hay una solicitud esperando respuesta para el cronograma " + anio);
        }
        ResumenBorradorResponse cambios = resumenBorrador(anio);
        if (cambios.altas() + cambios.bajas() + cambios.semanas() == 0) {
            throw conflicto("No hay cambios en borrador para enviar");
        }
        SolicitudPublicacionEntity solicitud;
        try {
            solicitud = solicitudRepository.saveAndFlush(SolicitudPublicacionEntity.builder()
                    .anio(anio).solicitadaPor(autor).solicitadaEn(calendario.ahora()).comentario(comentario)
                    .altas(cambios.altas()).bajas(cambios.bajas()).semanas(cambios.semanas()).build());
        } catch (DataIntegrityViolationException e) {
            throw conflicto("Ya hay una solicitud esperando respuesta para el cronograma " + anio);
        }
        // Copia de lo pedido: si se rechaza o se retira, el borrador sigue cambiando y ya no se sabría qué se pidió.
        List<CronogramaCambioEntity> pedidos = programacionRepository.cambiosPendientes(anio).stream()
                .map(c -> CronogramaCambioEntity.de(c, tipoDeCambio(c))).toList();
        pedidos.forEach(x -> x.setSolicitud(solicitud));
        cambioRepository.saveAll(pedidos);
        saveActionUseCase.save("El usuario " + autor.getUsername() + " ha pedido aprobar cambios del cronograma " + anio
                + ": +" + cambios.altas() + " −" + cambios.bajas() + ", " + cambios.semanas()
                + " cambios de semana. Motivo: " + comentario);
        return SolicitudPublicacionResponse.fromEntity(solicitud);
    }

    @Override
    @Transactional
    public PublicacionResultado aprobarSolicitud(Long id, String respuesta, UserPrincipal usuario) {
        SolicitudPublicacionEntity solicitud = solicitudPendiente(id);
        return publicarBorrador(solicitud.getAnio(), limpio(respuesta), exigirAdmin(usuario), solicitud);
    }

    @Override
    @Transactional
    public SolicitudPublicacionResponse rechazarSolicitud(Long id, String motivo, UserPrincipal usuario) {
        UserEntity autor = exigirAdmin(usuario);
        if (limpio(motivo) == null) {
            throw badRequest("Escriba por qué se rechaza");
        }
        SolicitudPublicacionEntity solicitud = solicitudPendiente(id);
        responder(solicitud, SolicitudPublicacionEntity.RECHAZADA, autor, limpio(motivo), null);
        saveActionUseCase.save("El usuario " + autor.getUsername() + " ha rechazado los cambios del cronograma "
                + solicitud.getAnio() + " que pidió " + solicitud.getSolicitadaPor().getUsername() + ". Motivo: " + limpio(motivo));
        return SolicitudPublicacionResponse.fromEntity(solicitud);
    }

    @Override
    @Transactional
    public SolicitudPublicacionResponse retirarSolicitud(Long id, UserPrincipal usuario) {
        UserEntity autor = autor(usuario);
        SolicitudPublicacionEntity solicitud = solicitudPendiente(id);
        if (!esAdmin(autor) && !solicitud.getSolicitadaPor().getId().equals(autor.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo la retira quien la pidió o un administrador");
        }
        responder(solicitud, SolicitudPublicacionEntity.RETIRADA, autor, null, null);
        saveActionUseCase.save("El usuario " + autor.getUsername() + " ha retirado la solicitud de cambios del cronograma "
                + solicitud.getAnio());
        return SolicitudPublicacionResponse.fromEntity(solicitud);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SolicitudPublicacionResponse> solicitudesPendientes() {
        return solicitudRepository.findByEstadoOrderById(SolicitudPublicacionEntity.PENDIENTE).stream()
                .map(SolicitudPublicacionResponse::fromEntity).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SolicitudPublicacionResponse> historialSolicitudes(Integer anio) {
        return solicitudRepository.findByAnioOrderByIdDesc(anio).stream()
                .map(SolicitudPublicacionResponse::fromEntity).toList();
    }

    private UserEntity autor(UserPrincipal usuario) {
        return userRepositoryJpa.getUserEntityById(usuario.id());
    }

    private static boolean esAdmin(UserEntity u) {
        return u != null && "ADMIN".equals(u.getRole());
    }

    private UserEntity exigirAdmin(UserPrincipal usuario) {
        UserEntity u = autor(usuario);
        if (!esAdmin(u)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo un administrador responde la solicitud");
        }
        return u;
    }

    /** Con una solicitud pendiente, el supervisor no puede cambiar lo que el administrador está revisando. */
    private UserEntity exigirBorradorEditable(Integer anio, UserPrincipal usuario) {
        UserEntity u = autor(usuario);
        if (!esAdmin(u) && solicitudRepository.findFirstByAnioAndEstado(anio, SolicitudPublicacionEntity.PENDIENTE).isPresent()) {
            throw conflicto("Los cambios del cronograma " + anio + " esperan la aprobación del administrador: retire la solicitud para seguir editando");
        }
        return u;
    }

    private SolicitudPublicacionEntity solicitudPendiente(Long id) {
        SolicitudPublicacionEntity s = solicitudRepository.findByIdParaResponder(id)
                .orElseThrow(() -> new ResourceNotFoundException("Solicitud no encontrada: id=" + id));
        if (!SolicitudPublicacionEntity.PENDIENTE.equals(s.getEstado())) {
            throw conflicto("Esta solicitud ya se respondió o se retiró");
        }
        return s;
    }

    /** La pendiente del año, bloqueada y todavía sin respuesta. */
    private java.util.Optional<SolicitudPublicacionEntity> pendienteParaResponder(Integer anio) {
        return solicitudRepository.findFirstByAnioAndEstado(anio, SolicitudPublicacionEntity.PENDIENTE)
                .flatMap(s -> solicitudRepository.findByIdParaResponder(s.getId()))
                .filter(s -> SolicitudPublicacionEntity.PENDIENTE.equals(s.getEstado()));
    }

    private void responder(SolicitudPublicacionEntity s, String estado, UserEntity quien, String respuesta,
            PublicacionEntity publicacion) {
        s.setEstado(estado);
        s.setRespuesta(respuesta);
        s.setRespondidaPor(quien);
        s.setRespondidaEn(calendario.ahora());
        s.setPublicacion(publicacion);
        solicitudRepository.save(s);
    }

    /** El aviso «rechazada» se ve mientras siga el borrador que se rechazó: al publicar o descartarlo ya no aplica. */
    private SolicitudPublicacionResponse ultimaRechazada(Integer anio, PublicacionEntity ultima, int cambios) {
        if (cambios == 0) {
            return null;
        }
        return solicitudRepository.findByAnioOrderByIdDesc(anio).stream().findFirst()
                .filter(s -> SolicitudPublicacionEntity.RECHAZADA.equals(s.getEstado()))
                .filter(s -> ultima == null || s.getRespondidaEn().isAfter(ultima.getPublicadoEn()))
                .map(SolicitudPublicacionResponse::fromEntity).orElse(null);
    }

    private static String limpio(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }

    private static void validarSemana(Integer semana) {
        if (semana != null && (semana < 1 || semana > 4)) {
            throw badRequest("La semana debe estar entre 1 y 4");
        }
    }

    private static String tipoDeCambio(ProgramacionEntity c) {
        return esAlta(c) ? "ALTA" : c.getPendienteRetiro() ? "BAJA" : "SEMANA";
    }

    private static boolean esAlta(ProgramacionEntity c) {
        return ProgramacionEntity.BORRADOR.equals(c.getEstado());
    }

    @Override
    @Transactional(readOnly = true)
    public AniosCronogramaResponse anios() {
        int actual = calendario.anioActual();
        return new AniosCronogramaResponse(actual, List.of(actual, actual + 1),
                programacionRepository.aniosConDatos().stream().map(Number::intValue).toList());
    }

    /** Solo el año actual y el siguiente se programan (la grilla ofrece esos dos). */
    private void validarAnioProgramable(Integer anio) {
        int actual = calendario.anioActual();
        if (anio == null || !calendario.esAnioProgramable(anio)) {
            throw badRequest("Solo se puede programar el año actual (" + actual + ") o el siguiente (" + (actual + 1) + ")");
        }
    }

    /**
     * Inserta una cita nueva. Si otro usuario asignó la misma cita al mismo tiempo, el índice
     * único salta aquí (no al confirmar) y se responde un 409 que se entiende.
     */
    private void guardarNueva(ProgramacionEntity cita) {
        try {
            programacionRepository.saveAndFlush(cita);
        } catch (DataIntegrityViolationException e) {
            throw conflicto("Otro usuario modificó el cronograma al mismo tiempo: recargue e intente de nuevo");
        }
    }

    /** Con bloqueo: si hay una publicación en curso, espera a que termine y lee el estado nuevo. */
    private ProgramacionEntity citaVigente(Long citaId) {
        return programacionRepository.findByIdParaActualizar(citaId)
                .filter(c -> c.getStatus() && !ProgramacionEntity.RETIRADA.equals(c.getEstado()))
                .orElseThrow(() -> new ResourceNotFoundException("Cita no encontrada en el cronograma: id=" + citaId));
    }

    /** estación-actividad-mes de las citas vigentes del año (no se crean duplicados). */
    private Set<String> clavesVigentes(int anio) {
        return programacionRepository.findByAnioAndStatusTrueAndEstadoNot(anio, ProgramacionEntity.RETIRADA).stream()
                .map(c -> clave(c.getEstacion().getId(), c.getActividad().getId(), c.getMes()))
                .collect(Collectors.toCollection(HashSet::new));
    }

    private static String clave(Long estacionId, Long actividadId, Integer mes) {
        return estacionId + "-" + actividadId + "-" + mes;
    }

    private static ProgramacionEntity nuevoBorrador(int anio, Integer mes, Integer semana, EstacionEntity estacion,
            ActividadEntity actividad, UserEntity autor) {
        return ProgramacionEntity.builder()
                .anio(anio)
                .mes(mes)
                .semana(semana)
                .estacion(estacion)
                .actividad(actividad)
                .estado(ProgramacionEntity.BORRADOR)
                .creadaPor(autor)
                .build();
    }

    private static String describir(ProgramacionEntity c) {
        return c.getActividad().getNombre() + " · " + c.getEstacion().getNombre() + " · "
                + (c.getMes() == null ? "sin mes" : "mes " + c.getMes());
    }

    private static ResponseStatusException badRequest(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }

    private static ResponseStatusException conflicto(String mensaje) {
        return new ResponseStatusException(HttpStatus.CONFLICT, mensaje);
    }

    private static CronogramaResponse.Cita aCita(Object[] fila) {
        long ejecuciones = ((Number) fila[8]).longValue();
        boolean cambiaSemana = Boolean.TRUE.equals(fila[11]);
        return new CronogramaResponse.Cita(
                (Long) fila[0],
                fila[1] == null ? null : ((Number) fila[1]).intValue(), // null = sin mes (V62)
                (Long) fila[2],
                (Long) fila[3],
                (String) fila[4],
                (String) fila[5],
                (Boolean) fila[6],
                ejecuciones > 0,
                (LocalDate) fila[7],
                (Integer) (cambiaSemana ? fila[10] : fila[9]),
                cambiaSemana,
                cambiaSemana ? (Integer) fila[9] : null);
    }

    private static CronogramaResponse.UltimaPublicacion aUltimaPublicacion(PublicacionEntity p) {
        String usuario = p.getInicial() || p.getUsuario() == null
                ? PublicacionResponse.CARGA_INICIAL
                : p.getUsuario().getFullName();
        return new CronogramaResponse.UltimaPublicacion(
                p.getId(), p.getPublicadoEn(), usuario, p.getAltas(), p.getBajas(), p.getInicial());
    }
}
