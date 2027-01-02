package com.app.usochicamochabackend.catalog.application.service;

import com.app.usochicamochabackend.catalog.application.dto.CatalogDTO;
import com.app.usochicamochabackend.catalog.infrastructure.entity.AreaEntity;
import com.app.usochicamochabackend.catalog.infrastructure.repository.AreaRepository;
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
public class AreaService {
    private final AreaRepository areaRepository;
    private final SaveActionUseCase saveActionUseCase;

    private static String requireTitleName(String raw) {
        String n = InputTextNormalizer.normalizeTitleWords(raw);
        if (n == null || n.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre es obligatorio");
        }
        return n;
    }

    public List<CatalogDTO> findAll() {
        return areaRepository.findByStatusTrue().stream()
                .map(a -> new CatalogDTO(a.getId(), a.getNombre(), a.getActivo()))
                .toList();
    }

    public CatalogDTO create(CatalogDTO dto) {
        String nombre = requireTitleName(dto.name());
        var previa = areaRepository.findFirstByNombre(nombre);
        if (previa.isPresent() && Boolean.TRUE.equals(previa.get().getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe un área con ese nombre.");
        }
        // Una eliminada con el mismo nombre se restaura (el nombre es único en la tabla).
        AreaEntity entity = previa.orElseGet(() -> AreaEntity.builder().nombre(nombre).build());
        entity.setActivo(true);
        entity.setStatus(true);
        AreaEntity saved = areaRepository.save(entity);
        saveActionUseCase.save("Se creó el área " + nombre);
        return new CatalogDTO(saved.getId(), saved.getNombre(), saved.getActivo());
    }

    public CatalogDTO update(Integer id, CatalogDTO dto) {
        AreaEntity entity = areaRepository.findByIdAndStatusTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("No existe el área " + id));
        String nombre = requireTitleName(dto.name());
        if (areaRepository.existsByNombreAndIdNot(nombre, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe un área con ese nombre.");
        }
        entity.setNombre(nombre);
        entity.setActivo(dto.active());
        AreaEntity saved = areaRepository.save(entity);
        saveActionUseCase.save("Se actualizó el área " + nombre);
        return new CatalogDTO(saved.getId(), saved.getNombre(), saved.getActivo());
    }

    public void delete(Integer id) {
        // Borrado lógico (antes DELETE físico, y 204 aunque no existiera).
        AreaEntity entity = areaRepository.findByIdAndStatusTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("No existe el área " + id));
        entity.setStatus(false);
        entity.setActivo(false);
        areaRepository.save(entity);
        saveActionUseCase.save("Se eliminó el área " + entity.getNombre());
    }
}
