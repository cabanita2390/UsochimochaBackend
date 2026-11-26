package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import com.app.usochicamochabackend.substation.application.dto.EquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.EquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationEquiposUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.DisciplinaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EquipoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class SubstationEquiposService implements SubstationEquiposUseCase {

    private final EquipoRepository equipoRepository;
    private final EstacionRepository estacionRepository;
    private final ConjuntoRepository conjuntoRepository;
    private final DisciplinaRepository disciplinaRepository;
    private final CatalogoEquipos catalogoEquipos;
    private final CatalogoRepuestos catalogoRepuestos;
    private final SaveActionUseCase saveActionUseCase;

    @Override
    @Transactional(readOnly = true)
    public List<EquipoResponse> equiposDeDisciplina(String disciplina) {
        return catalogoEquipos.conUltimaLectura(equipoRepository.activosDeDisciplina(disciplina));
    }

    @Override
    @Transactional(readOnly = true)
    public List<EquipoResponse> equiposParaConfiguracion(Long estacionId) {
        return catalogoEquipos.conUltimaLectura(equipoRepository.paraConfiguracion(estacionId));
    }

    @Override
    @Transactional
    public EquipoResponse crearEquipo(EquipoRequest request, UserPrincipal usuario) {
        EquipoEntity equipo = EquipoEntity.builder().origen(EquipoEntity.ORIGEN_ADMIN).build();
        aplicar(equipo, request);
        EquipoEntity guardado = equipoRepository.save(equipo);
        saveActionUseCase.save("El usuario " + usuario.username() + " ha creado el equipo " + guardado.getNombre()
                + " en la estación " + guardado.getEstacion().getNombre());
        return respuesta(guardado);
    }

    @Override
    @Transactional
    public EquipoResponse actualizarEquipo(Long id, EquipoRequest request, UserPrincipal usuario) {
        EquipoEntity equipo = buscar(id);
        aplicar(equipo, request);
        equipo.setActualizadoEn(LocalDateTime.now());
        EquipoEntity guardado = equipoRepository.save(equipo);
        saveActionUseCase.save("El usuario " + usuario.username() + " ha editado el equipo " + guardado.getNombre()
                + " en la estación " + guardado.getEstacion().getNombre());
        return respuesta(guardado);
    }

    @Override
    @Transactional
    public EquipoResponse cambiarEstadoEquipo(Long id, boolean activo, UserPrincipal usuario) {
        EquipoEntity equipo = buscar(id);
        if (activo && !equipo.getStatus()) {
            validarNombreLibre(equipo.getEstacion().getId(), equipo.getNombre(), equipo.getId());
        }
        equipo.setStatus(activo);
        equipo.setActualizadoEn(LocalDateTime.now());
        EquipoEntity guardado = equipoRepository.save(equipo);
        saveActionUseCase.save("El usuario " + usuario.username() + (activo ? " ha reactivado" : " ha dado de baja")
                + " el equipo " + guardado.getNombre() + " en la estación " + guardado.getEstacion().getNombre());
        return respuesta(guardado);
    }

    @Override
    @Transactional
    public RepuestoResponse unirRepuesto(Long origenId, Long destinoId, UserPrincipal usuario) {
        var destino = catalogoRepuestos.unir(origenId, destinoId);
        saveActionUseCase.save("El usuario " + usuario.username() + " ha unido el repuesto " + origenId
                + " con «" + destino.getNombre() + "»");
        return RepuestoResponse.fromEntity(destino);
    }

    private void aplicar(EquipoEntity equipo, EquipoRequest request) {
        EstacionEntity estacion = estacionRepository.findById(request.estacionId())
                .orElseThrow(() -> new ResourceNotFoundException("Estación no encontrada: " + request.estacionId()));
        ConjuntoEntity conjunto = conjuntoRepository.findById(request.conjuntoId())
                .orElseThrow(() -> new ResourceNotFoundException("Conjunto no encontrado: " + request.conjuntoId()));
        String nombre = SubstationCatalogAdminService.normalizarNombre(request.nombre());
        if (nombre.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre es obligatorio");
        }
        if (equipo.getStatus() == null || equipo.getStatus()) {
            validarNombreLibre(estacion.getId(), nombre, equipo.getId());
        }
        if (request.anioAdquisicion() != null && (request.anioAdquisicion() < 1900 || request.anioAdquisicion() > 2100)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El año de adquisición no es válido");
        }
        // La disciplina del conjunto siempre lo ve; las demás son las que se compartan (un motor en Electromecánico).
        Set<DisciplinaEntity> disciplinas = new HashSet<>();
        disciplinas.add(conjunto.getDisciplina());
        for (String codigo : request.disciplinas() == null ? List.<String>of() : request.disciplinas()) {
            disciplinas.add(disciplinaRepository.findByCodigo(codigo)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Disciplina desconocida: " + codigo)));
        }
        equipo.setEstacion(estacion);
        equipo.setConjunto(conjunto);
        equipo.setNombre(nombre);
        equipo.getDisciplinas().clear();
        equipo.getDisciplinas().addAll(disciplinas);
        equipo.setCodigo(texto(request.codigo()));
        equipo.setMarca(texto(request.marca()));
        equipo.setModelo(texto(request.modelo()));
        equipo.setPotencia(texto(request.potencia()));
        equipo.setSerie(texto(request.serie()));
        equipo.setAnioAdquisicion(request.anioAdquisicion());
        equipo.setTieneManual(request.tieneManual());
        equipo.setCargoResponsable(texto(request.cargoResponsable()));
        equipo.setObservaciones(texto(request.observaciones()));
        if (request.orden() != null) {
            equipo.setOrden(request.orden());
        }
    }

    /** Único por estación entre los activos (decisión 1: se llame igual en otra estación no importa). */
    private void validarNombreLibre(Long estacionId, String nombre, Long propioId) {
        equipoRepository.activoPorNombre(estacionId, nombre)
                .filter(otro -> !otro.getId().equals(propioId))
                .ifPresent(otro -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Ya hay un equipo «" + otro.getNombre() + "» en esta estación");
                });
    }

    private EquipoEntity buscar(Long id) {
        return equipoRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Equipo no encontrado: " + id));
    }

    private EquipoResponse respuesta(EquipoEntity e) {
        return catalogoEquipos.conUltimaLectura(List.of(e)).get(0);
    }

    private static String texto(String valor) {
        return SubstationService.textoCorto(valor, 500);
    }
}
