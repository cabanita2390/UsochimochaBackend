package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.common.text.ClaveNombre;
import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import com.app.usochicamochabackend.substation.application.dto.MotivoRetrasoRequest;
import com.app.usochicamochabackend.substation.application.dto.MotivoRetrasoResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationMotivoRetrasoUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.MotivoRetrasoEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.EjecucionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.MotivoRetrasoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SubstationMotivoRetrasoService implements SubstationMotivoRetrasoUseCase {

    private final MotivoRetrasoRepository motivoRetrasoRepository;
    private final EjecucionRepository ejecucionRepository;
    private final SaveActionUseCase saveActionUseCase;

    @Override
    @Transactional(readOnly = true)
    public List<MotivoRetrasoResponse> listar(boolean incluirInactivos) {
        List<MotivoRetrasoEntity> motivos = incluirInactivos
                ? motivoRetrasoRepository.findAllByOrderByOrdenAscNombreAsc()
                : motivoRetrasoRepository.findByStatusTrueOrderByOrdenAscNombreAsc();
        Map<Long, Long> visitas = new HashMap<>();
        for (Object[] fila : ejecucionRepository.contarPorMotivoRetraso()) {
            visitas.put((Long) fila[0], ((Number) fila[1]).longValue());
        }
        return motivos.stream()
                .map(m -> MotivoRetrasoResponse.fromEntity(m, visitas.getOrDefault(m.getId(), 0L)))
                .toList();
    }

    @Override
    @Transactional
    public MotivoRetrasoResponse crear(MotivoRetrasoRequest request, UserPrincipal usuario) {
        String nombre = nombreMotivo(request.nombre());
        validarLibre(nombre, null);
        int orden = request.orden() != null ? request.orden()
                : motivoRetrasoRepository.findAllByOrderByOrdenAscNombreAsc().stream()
                        .mapToInt(MotivoRetrasoEntity::getOrden).max().orElse(0) + 1;
        MotivoRetrasoEntity guardado = motivoRetrasoRepository.save(
                MotivoRetrasoEntity.builder().nombre(nombre).orden(orden).build());
        saveActionUseCase.save("El usuario " + usuario.username() + " ha creado el motivo de retraso «" + nombre + "»");
        return MotivoRetrasoResponse.fromEntity(guardado, 0);
    }

    @Override
    @Transactional
    public MotivoRetrasoResponse actualizar(Long id, MotivoRetrasoRequest request, UserPrincipal usuario) {
        MotivoRetrasoEntity m = buscar(id);
        String nombre = nombreMotivo(request.nombre());
        if (Boolean.TRUE.equals(m.getStatus())) {
            validarLibre(nombre, m.getId());
        }
        String antes = m.getNombre();
        m.setNombre(nombre);
        if (request.orden() != null) {
            m.setOrden(request.orden());
        }
        MotivoRetrasoEntity guardado = motivoRetrasoRepository.save(m);
        saveActionUseCase.save("El usuario " + usuario.username() + " ha editado el motivo de retraso «" + antes
                + "»" + (antes.equals(nombre) ? "" : " (ahora «" + nombre + "»)"));
        return MotivoRetrasoResponse.fromEntity(guardado, ejecucionRepository.countByMotivoRetraso_Id(id));
    }

    @Override
    @Transactional
    public MotivoRetrasoResponse cambiarEstado(Long id, boolean activo, UserPrincipal usuario) {
        MotivoRetrasoEntity m = buscar(id);
        if (activo && !Boolean.TRUE.equals(m.getStatus())) {
            validarLibre(m.getNombre(), m.getId());
        }
        m.setStatus(activo);
        MotivoRetrasoEntity guardado = motivoRetrasoRepository.save(m);
        saveActionUseCase.save("El usuario " + usuario.username() + (activo ? " ha reactivado" : " ha quitado")
                + " el motivo de retraso «" + m.getNombre() + "»");
        return MotivoRetrasoResponse.fromEntity(guardado, ejecucionRepository.countByMotivoRetraso_Id(id));
    }

    private static String nombreMotivo(String texto) {
        String nombre = SubstationCatalogAdminService.normalizarNombre(texto == null ? "" : texto);
        if (nombre.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre es obligatorio");
        }
        if (nombre.length() > 120) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre admite máximo 120 caracteres");
        }
        return nombre;
    }

    /** Único entre los activos, sin mayúsculas ni tildes. */
    private void validarLibre(String nombre, Long propioId) {
        String clave = ClaveNombre.de(nombre);
        motivoRetrasoRepository.findByStatusTrueOrderByOrdenAscNombreAsc().stream()
                .filter(o -> !o.getId().equals(propioId) && ClaveNombre.de(o.getNombre()).equals(clave))
                .findFirst()
                .ifPresent(o -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya hay un motivo «" + o.getNombre() + "» en la lista");
                });
    }

    private MotivoRetrasoEntity buscar(Long id) {
        return motivoRetrasoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Motivo de retraso no encontrado: " + id));
    }
}
