package com.app.usochicamochabackend.catalog.application.service;

import com.app.usochicamochabackend.catalog.application.dto.CatalogDTO;
import com.app.usochicamochabackend.catalog.infrastructure.entity.UbicacionEntity;
import com.app.usochicamochabackend.catalog.infrastructure.repository.UbicacionRepository;
import com.app.usochicamochabackend.common.text.InputTextNormalizer;
import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UbicacionService {
    private final UbicacionRepository repository;
    private final SaveActionUseCase saveActionUseCase;

    private static String requireTitleName(String raw) {
        String n = InputTextNormalizer.normalizeTitleWords(raw);
        if (n == null || n.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre es obligatorio");
        }
        return n;
    }

    public List<CatalogDTO> findAll() {
        return repository.findByStatusTrue().stream()
                .map(u -> new CatalogDTO(u.getId(), u.getNombreUbicacion(), u.getActivo()))
                .toList();
    }

    public CatalogDTO create(CatalogDTO dto) {
        String nombre = requireTitleName(dto.name());
        var previa = repository.findFirstByNombreUbicacionIgnoreCase(nombre);
        if (previa.isPresent() && Boolean.TRUE.equals(previa.get().getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe una ubicación con ese nombre.");
        }
        // Una eliminada con el mismo nombre se restaura en vez de crear otra igual.
        UbicacionEntity entity = previa.orElseGet(() -> UbicacionEntity.builder().build());
        entity.setNombreUbicacion(nombre);
        entity.setActivo(true);
        entity.setStatus(true);
        UbicacionEntity saved = repository.save(entity);
        saveActionUseCase.save("Se creó la ubicación " + nombre);
        return new CatalogDTO(saved.getId(), saved.getNombreUbicacion(), saved.getActivo());
    }

    public CatalogDTO update(Integer id, CatalogDTO dto) {
        UbicacionEntity entity = repository.findByIdAndStatusTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("No existe la ubicación " + id));
        String nombre = requireTitleName(dto.name());
        if (repository.existsByNombreUbicacionIgnoreCaseAndIdNot(nombre, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe una ubicación con ese nombre.");
        }
        entity.setNombreUbicacion(nombre);
        entity.setActivo(dto.active());
        UbicacionEntity saved = repository.save(entity);
        saveActionUseCase.save("Se actualizó la ubicación " + nombre);
        return new CatalogDTO(saved.getId(), saved.getNombreUbicacion(), saved.getActivo());
    }

    public void delete(Integer id) {
        // Borrado lógico (antes DELETE físico, y 204 aunque no existiera).
        UbicacionEntity entity = repository.findByIdAndStatusTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("No existe la ubicación " + id));
        entity.setStatus(false);
        entity.setActivo(false);
        repository.save(entity);
        saveActionUseCase.save("Se eliminó la ubicación " + entity.getNombreUbicacion());
    }
}
