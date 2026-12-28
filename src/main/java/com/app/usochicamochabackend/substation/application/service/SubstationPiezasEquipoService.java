package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationPiezasEquipoUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoComponenteEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.EquipoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.TipoEquipoComponenteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Las piezas de un solo equipo (V78). Son componentes como los de un tipo (disciplinas, repuestos, medidas, cambio total,
 * F18) con dueño el equipo: {@link PlantillaTipos#sincronizarPiezas} las pone en sus conjuntos y
 * {@link CatalogoElementos#paraEquipo} se las suma a lo de su tipo, que sigue recibiendo completo.
 */
@Service
@RequiredArgsConstructor
public class SubstationPiezasEquipoService implements SubstationPiezasEquipoUseCase {

    private final TipoEquipoComponenteRepository componenteRepository;
    private final EquipoRepository equipoRepository;
    private final SubstationTiposEquipoService tiposEquipo;
    private final CatalogoRepuestos catalogoRepuestos;
    private final CatalogoElementos catalogoElementos;
    private final PlantillaTipos plantillaTipos;
    private final SaveActionUseCase saveActionUseCase;

    @Override
    @Transactional(readOnly = true)
    public List<TipoEquipoResponse.Componente> deEquipo(Long equipoId) {
        return porEquipos(List.of(buscarEquipo(equipoId).getId())).getOrDefault(equipoId, List.of());
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, List<TipoEquipoResponse.Componente>> porEquipos(Collection<Long> equipoIds) {
        return equipoIds.isEmpty() ? Map.of()
                : componenteRepository.findByEquipo_IdInAndStatusTrueOrderByOrdenAscIdAsc(equipoIds).stream()
                        .collect(Collectors.groupingBy(c -> c.getEquipo().getId(),
                                Collectors.mapping(tiposEquipo::componente, Collectors.toList())));
    }

    @Override
    @Transactional
    public TipoEquipoResponse.Componente crear(Long equipoId, TipoEquipoRequest.Componente request, UserPrincipal usuario) {
        EquipoEntity equipo = buscarEquipo(equipoId);
        if (!Boolean.TRUE.equals(equipo.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "«" + equipo.getNombre() + "» está dado de baja: reactívalo antes");
        }
        List<TipoEquipoComponenteEntity> todas = componenteRepository.findByEquipo_IdOrderByOrdenAscIdAsc(equipoId);
        String clave = CatalogoElementos.claveSinRol(descripcion(request));
        // Una quitada antes con ese nombre vuelve a ser la misma, con sus repuestos y su historia.
        TipoEquipoComponenteEntity pieza = todas.stream()
                .filter(x -> !Boolean.TRUE.equals(x.getStatus()) && CatalogoElementos.claveSinRol(x.getDescripcion()).equals(clave))
                .findFirst()
                .orElseGet(() -> TipoEquipoComponenteEntity.builder().equipo(equipo).build());
        pieza.setStatus(true);
        pieza.setOrden(todas.stream().mapToInt(TipoEquipoComponenteEntity::getOrden).max().orElse(0) + 1);
        return guardar(equipo, pieza, true, Set.of(), request, usuario, "agregó la pieza");
    }

    @Override
    @Transactional
    public TipoEquipoResponse.Componente actualizar(Long equipoId, Long piezaId, TipoEquipoRequest.Componente request,
            UserPrincipal usuario) {
        EquipoEntity equipo = buscarEquipo(equipoId);
        TipoEquipoComponenteEntity pieza = buscarPieza(equipo, piezaId);
        // El nombre solo se vuelve a revisar si cambia: si su tipo trajo después una igual, la del equipo se sigue editando.
        boolean cambiaNombre = !CatalogoElementos.claveSinRol(pieza.getDescripcion())
                .equals(CatalogoElementos.claveSinRol(descripcion(request)));
        Set<Long> disciplinasAntes = pieza.getDisciplinas().stream().map(DisciplinaEntity::getId).collect(Collectors.toSet());
        return guardar(equipo, pieza, cambiaNombre, disciplinasAntes, request, usuario, "editó la pieza");
    }

    @Override
    @Transactional
    public void quitar(Long equipoId, Long piezaId, UserPrincipal usuario) {
        EquipoEntity equipo = buscarEquipo(equipoId);
        TipoEquipoComponenteEntity pieza = buscarPieza(equipo, piezaId);
        pieza.setStatus(false);
        componenteRepository.saveAndFlush(pieza);
        plantillaTipos.sincronizarPiezas(equipo);
        saveActionUseCase.save("El usuario " + usuario.username() + " quitó la pieza «" + pieza.getDescripcion() + "» de "
                + quien(equipo));
    }

    private TipoEquipoResponse.Componente guardar(EquipoEntity equipo, TipoEquipoComponenteEntity pieza, boolean revisarNombre,
            Set<Long> disciplinasAntes, TipoEquipoRequest.Componente request, UserPrincipal usuario, String que) {
        String nombre = descripcion(request);
        if (revisarNombre) {
            exigirQueNoLaTenga(equipo, nombre, pieza.getId());
        }
        pieza.setCodigo(SubstationTiposEquipoService.texto(request.codigo()));
        pieza.setDescripcion(nombre);
        pieza.setCantidad(SubstationTiposEquipoService.texto(request.cantidad()));
        tiposEquipo.aplicarPlantilla(pieza, request);
        for (DisciplinaEntity d : pieza.getDisciplinas()) {
            if (!disciplinasAntes.contains(d.getId()) && conjuntosVigentes(equipo).stream()
                    .noneMatch(c -> c.getDisciplina().getId().equals(d.getId()))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "«" + equipo.getNombre() + "» no está en ningún conjunto de "
                        + d.getNombre() + ": la pieza no se vería ahí");
            }
        }
        // Primero la pieza: su lista de repuestos necesita su id.
        TipoEquipoComponenteEntity guardada = componenteRepository.saveAndFlush(pieza);
        if (request.repuestos() != null) {
            catalogoRepuestos.guardarRepuestos(tiposEquipo.listaDe(guardada), request.repuestos());
            guardada = componenteRepository.saveAndFlush(guardada);
        }
        int recalculados = plantillaTipos.sincronizarPiezas(equipo);
        saveActionUseCase.save("El usuario " + usuario.username() + " " + que + " «" + nombre + "» solo de " + quien(equipo)
                + SubstationTiposEquipoService.recalculadas(recalculados));
        return tiposEquipo.componente(guardada);
    }

    /** 409 si el equipo ya tiene una pieza con ese nombre: suya, de su tipo (aunque la tenga desmarcada) o de sus conjuntos. */
    private void exigirQueNoLaTenga(EquipoEntity equipo, String nombre, Long piezaId) {
        String clave = CatalogoElementos.claveSinRol(nombre);
        if (componenteRepository.findByEquipo_IdOrderByOrdenAscIdAsc(equipo.getId()).stream()
                .anyMatch(x -> Boolean.TRUE.equals(x.getStatus()) && !x.getId().equals(piezaId)
                        && CatalogoElementos.claveSinRol(x.getDescripcion()).equals(clave))) {
            throw yaLaTiene(equipo, nombre, "ya la tiene como pieza propia.");
        }
        if (equipo.getTipoEquipo() != null) {
            equipo.getTipoEquipo().getComponentes().stream()
                    .filter(x -> Boolean.TRUE.equals(x.getStatus()) && CatalogoElementos.claveSinRol(x.getDescripcion()).equals(clave))
                    .findFirst()
                    .ifPresent(x -> {
                        throw yaLaTiene(equipo, nombre, equipo.getComponentesQuitados().contains(x.getId())
                                ? "su tipo ya la trae y aquí está desmarcada. Vuelve a marcar «Lo tiene»."
                                : "ya la recibe de su tipo «" + equipo.getTipoEquipo().getNombre() + "».");
                    });
        }
        Set<Long> vistos = new HashSet<>();
        for (ConjuntoEntity c : conjuntosVigentes(equipo)) {
            if (vistos.add(c.getId()) && catalogoElementos.paraEquipo(c, equipo).stream()
                    .anyMatch(e -> e.equipoId() == null && CatalogoElementos.claveSinRol(e.nombre()).equals(clave))) {
                throw yaLaTiene(equipo, nombre, "ya la recibe del conjunto «" + c.getNombre() + "».");
            }
        }
    }

    private static ResponseStatusException yaLaTiene(EquipoEntity equipo, String nombre, String porque) {
        return new ResponseStatusException(HttpStatus.CONFLICT, "«" + nombre + "»: " + equipo.getNombre() + " " + porque);
    }

    private static List<ConjuntoEntity> conjuntosVigentes(EquipoEntity equipo) {
        return equipo.conjuntosVigentes().stream().filter(c -> Boolean.TRUE.equals(c.getStatus())).toList();
    }

    private static String descripcion(TipoEquipoRequest.Componente request) {
        return SubstationTiposEquipoService.obligatorio(request.descripcion(), "La descripción de la pieza");
    }

    private static String quien(EquipoEntity e) {
        return e.getNombre() + " (" + e.getEstacion().getNombre() + ")";
    }

    private EquipoEntity buscarEquipo(Long id) {
        return equipoRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Equipo no encontrado: " + id));
    }

    private TipoEquipoComponenteEntity buscarPieza(EquipoEntity equipo, Long piezaId) {
        return componenteRepository.findById(piezaId)
                .filter(x -> x.getEquipo() != null && x.getEquipo().getId().equals(equipo.getId()) && Boolean.TRUE.equals(x.getStatus()))
                .orElseThrow(() -> new ResourceNotFoundException("Pieza no encontrada en «" + equipo.getNombre() + "»: " + piezaId));
    }
}
