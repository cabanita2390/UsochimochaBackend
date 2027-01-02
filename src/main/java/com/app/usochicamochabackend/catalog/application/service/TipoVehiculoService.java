package com.app.usochicamochabackend.catalog.application.service;

import com.app.usochicamochabackend.catalog.application.dto.CatalogDTO;
import com.app.usochicamochabackend.catalog.infrastructure.entity.TipoVehiculoEntity;
import com.app.usochicamochabackend.catalog.infrastructure.repository.TipoVehiculoRepository;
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
public class TipoVehiculoService {
    private final TipoVehiculoRepository repository;
    private final SaveActionUseCase saveActionUseCase;

    private static final String TIPO_MOTOCICLETA = "MOTOCICLETA";

    private static String requireUpperName(String raw) {
        String n = InputTextNormalizer.normalizeUpperToken(raw);
        if (n == null || n.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre es obligatorio");
        }
        return n;
    }

    public List<CatalogDTO> findAll() {
        return repository.findByStatusTrue().stream()
                .map(t -> new CatalogDTO(t.getId(), t.getNombreTipo(), t.getActivo()))
                .toList();
    }

    public CatalogDTO create(CatalogDTO dto) {
        String nombre = requireUpperName(dto.name());
        var previa = repository.findByNombreTipoIgnoreCase(nombre);
        if (previa.isPresent() && Boolean.TRUE.equals(previa.get().getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe un tipo de vehículo con ese nombre.");
        }
        // Uno eliminado con el mismo nombre se restaura (índice único por nombre, V21).
        TipoVehiculoEntity entity = previa.orElseGet(() -> TipoVehiculoEntity.builder().build());
        entity.setNombreTipo(nombre);
        entity.setActivo(true);
        entity.setStatus(true);
        TipoVehiculoEntity saved = repository.save(entity);
        saveActionUseCase.save("Se creó el tipo de vehículo " + nombre);
        return new CatalogDTO(saved.getId(), saved.getNombreTipo(), saved.getActivo());
    }

    public CatalogDTO update(Integer id, CatalogDTO dto) {
        TipoVehiculoEntity entity = repository.findByIdAndStatusTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("No existe el tipo de vehículo " + id));
        String nombre = requireUpperName(dto.name());
        var otra = repository.findByNombreTipoIgnoreCase(nombre);
        if (otra.isPresent() && !otra.get().getId().equals(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe un tipo de vehículo con ese nombre.");
        }
        entity.setNombreTipo(nombre);
        entity.setActivo(dto.active());
        TipoVehiculoEntity saved = repository.save(entity);
        saveActionUseCase.save("Se actualizó el tipo de vehículo " + nombre);
        return new CatalogDTO(saved.getId(), saved.getNombreTipo(), saved.getActivo());
    }

    public void delete(Integer id) {
        // Borrado lógico (antes DELETE físico, y 204 aunque no existiera).
        TipoVehiculoEntity entity = repository.findByIdAndStatusTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("No existe el tipo de vehículo " + id));
        if (TIPO_MOTOCICLETA.equalsIgnoreCase(entity.getNombreTipo())) {
            // MotoService lo busca por nombre para crear motos.
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El tipo MOTOCICLETA lo usa el sistema y no se puede eliminar.");
        }
        entity.setStatus(false);
        entity.setActivo(false);
        repository.save(entity);
        saveActionUseCase.save("Se eliminó el tipo de vehículo " + entity.getNombreTipo());
    }
}
