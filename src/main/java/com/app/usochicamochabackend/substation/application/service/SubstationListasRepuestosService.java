package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.common.text.ClaveNombre;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import com.app.usochicamochabackend.substation.application.dto.ListaRepuestosRequest;
import com.app.usochicamochabackend.substation.application.dto.ListaRepuestosResponse;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationListasRepuestosUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionRepuestoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ListaRepuestosEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.RepuestoEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.DisciplinaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionRepuestoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ListaRepuestosRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.RepuestoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Listas de repuestos compartidas (V61, D19): las referencias que se repiten en muchos elementos (rodamientos,
 * sellos, empaques) se cargan una vez y cada elemento elige la lista en Configuración. Su vida útil es la del
 * preventivo. Lo que escriben los operarios con «Otro» cae en la lista, «Por revisar».
 */
@Service
@RequiredArgsConstructor
public class SubstationListasRepuestosService implements SubstationListasRepuestosUseCase {

    private static final int LARGO_NOMBRE = 120;

    private final ListaRepuestosRepository listaRepuestosRepository;
    private final RepuestoRepository repuestoRepository;
    private final ConjuntoElementoRepository conjuntoElementoRepository;
    private final DisciplinaRepository disciplinaRepository;
    private final CatalogoRepuestos catalogoRepuestos;
    private final EjecucionRepuestoRepository ejecucionRepuestoRepository;
    private final SaveActionUseCase saveActionUseCase;

    @Override
    @Transactional(readOnly = true)
    public List<ListaRepuestosResponse> listar(String disciplina, boolean incluirInactivas) {
        return listaRepuestosRepository.findByDisciplina_CodigoOrderByNombreAsc(disciplina).stream()
                .filter(l -> incluirInactivas || l.getStatus())
                .map(this::respuesta)
                .toList();
    }

    @Override
    @Transactional
    public ListaRepuestosResponse crear(ListaRepuestosRequest request, UserPrincipal usuario) {
        DisciplinaEntity disciplina = disciplinaRepository.findByCodigo(request.disciplina())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Disciplina desconocida: " + request.disciplina()));
        String nombre = nombre(request.nombre());
        validarLibre(disciplina, nombre, null);
        ListaRepuestosEntity lista = listaRepuestosRepository.save(ListaRepuestosEntity.builder()
                .disciplina(disciplina).nombre(nombre).build());
        if (request.repuestos() != null) {
            catalogoRepuestos.guardarRepuestos(lista, request.repuestos());
        }
        saveActionUseCase.save("El usuario " + usuario.username() + " ha creado la lista de repuestos «" + nombre
                + "» (" + disciplina.getCodigo() + ")");
        return respuesta(lista);
    }

    @Override
    @Transactional
    public ListaRepuestosResponse actualizar(Long id, ListaRepuestosRequest request, UserPrincipal usuario) {
        ListaRepuestosEntity lista = buscar(id);
        String nombre = nombre(request.nombre());
        if (lista.getStatus()) {
            validarLibre(lista.getDisciplina(), nombre, id);
        }
        lista.setNombre(nombre);
        listaRepuestosRepository.save(lista);
        if (request.repuestos() != null) {
            catalogoRepuestos.guardarRepuestos(lista, request.repuestos());
        }
        saveActionUseCase.save("El usuario " + usuario.username() + " ha editado la lista de repuestos «" + nombre + "»");
        return respuesta(lista);
    }

    @Override
    @Transactional
    public ListaRepuestosResponse cambiarEstado(Long id, boolean activa, UserPrincipal usuario) {
        ListaRepuestosEntity lista = buscar(id);
        if (!activa) {
            List<String> usadaEn = usadaEn(id);
            if (!usadaEn.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "«" + lista.getNombre() + "» la usan "
                        + String.join(", ", usadaEn) + ": primero quítasela a esos elementos.");
            }
        } else if (!lista.getStatus()) {
            validarLibre(lista.getDisciplina(), lista.getNombre(), id);
        }
        lista.setStatus(activa);
        listaRepuestosRepository.save(lista);
        saveActionUseCase.save("El usuario " + usuario.username() + (activa ? " ha reactivado" : " ha quitado")
                + " la lista de repuestos «" + lista.getNombre() + "»");
        return respuesta(lista);
    }

    private ListaRepuestosResponse respuesta(ListaRepuestosEntity l) {
        return new ListaRepuestosResponse(l.getId(), l.getNombre(), l.getDisciplina().getCodigo(), l.getStatus(),
                conUso(repuestoRepository.findByLista_IdOrderByOrdenAscIdAsc(l.getId()).stream()
                        .filter(RepuestoEntity::getStatus).toList()),
                usadaEn(l.getId()));
    }

    private List<RepuestoResponse> conUso(List<RepuestoEntity> repuestos) {
        if (repuestos.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> visitas = ejecucionRepuestoRepository.visitasPorRepuesto(
                        repuestos.stream().map(RepuestoEntity::getId).toList()).stream()
                .collect(Collectors.toMap(f -> (Long) f[0], f -> (Long) f[1]));
        return repuestos.stream()
                .map(r -> RepuestoResponse.conUso(r, visitas.getOrDefault(r.getId(), 0L),
                        Boolean.TRUE.equals(r.getProvisional())
                                ? ejecucionRepuestoRepository.findFirstByRepuesto_IdOrderByIdAsc(r.getId())
                                        .map(EjecucionRepuestoEntity::getEjecucion).orElse(null)
                                : null))
                .toList();
    }

    private List<String> usadaEn(Long listaId) {
        return conjuntoElementoRepository.findByListaRepuestos_IdAndStatusTrue(listaId).stream()
                .map(ce -> ce.getConjunto().getNombre() + " › " + ce.getElemento().getNombre())
                .sorted().toList();
    }

    /** Dos listas activas de la disciplina no se llaman igual (sin mayúsculas, tildes ni espacios de más). */
    private void validarLibre(DisciplinaEntity disciplina, String nombre, Long propiaId) {
        String clave = ClaveNombre.de(nombre);
        listaRepuestosRepository.findByDisciplina_CodigoOrderByNombreAsc(disciplina.getCodigo()).stream()
                .filter(l -> l.getStatus() && !l.getId().equals(propiaId) && ClaveNombre.de(l.getNombre()).equals(clave))
                .findFirst()
                .ifPresent(l -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya hay una lista «" + l.getNombre() + "»");
                });
    }

    private static String nombre(String texto) {
        String limpio = SubstationCatalogAdminService.normalizarNombre(texto);
        if (limpio.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre es obligatorio");
        }
        return limpio.length() > LARGO_NOMBRE ? limpio.substring(0, LARGO_NOMBRE) : limpio;
    }

    /** Las listas de un componente de tipo (V74) se editan en el tipo, no en la pestaña Repuestos. */
    private ListaRepuestosEntity buscar(Long id) {
        ListaRepuestosEntity lista = listaRepuestosRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Lista de repuestos no encontrada: " + id));
        if (lista.esDeComponente()) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,
                    "«" + lista.getNombre() + "» es de un componente de tipo de equipo: se edita en el tipo");
        }
        return lista;
    }
}
