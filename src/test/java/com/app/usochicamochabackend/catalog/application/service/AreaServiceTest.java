package com.app.usochicamochabackend.catalog.application.service;

import com.app.usochicamochabackend.catalog.application.dto.CatalogDTO;
import com.app.usochicamochabackend.catalog.infrastructure.entity.AreaEntity;
import com.app.usochicamochabackend.catalog.infrastructure.repository.AreaRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AreaServiceTest {

    @Mock
    private AreaRepository areaRepository;

    @Mock
    private com.app.usochicamochabackend.actions.application.port.SaveActionUseCase saveActionUseCase;

    @InjectMocks
    private AreaService areaService;

    @Test
    @DisplayName("findAll: devuelve lista mapeada correctamente")
    void findAll_DebeRetornarLista() {
        AreaEntity entity = AreaEntity.builder().id(1).nombre("Mecánica").activo(true).build();
        when(areaRepository.findByStatusTrue()).thenReturn(List.of(entity));

        List<CatalogDTO> result = areaService.findAll();

        assertEquals(1, result.size());
        assertEquals("Mecánica", result.get(0).name());
        assertTrue(result.get(0).active());
    }

    @Test
    @DisplayName("create: nombre válido → guarda y retorna DTO con id")
    void create_NombreValido_GuardaArea() {
        AreaEntity saved = AreaEntity.builder().id(5).nombre("Sistemas").activo(true).build();
        when(areaRepository.findFirstByNombre(anyString())).thenReturn(Optional.empty());
        when(areaRepository.save(any())).thenReturn(saved);

        CatalogDTO result = areaService.create(new CatalogDTO(null, "sistemas", true));

        assertEquals(5, result.id());
        assertEquals("Sistemas", result.name());
        verify(areaRepository).save(any(AreaEntity.class));
    }

    @Test
    @DisplayName("create: nombre en blanco → lanza 400")
    void create_NombreBlanco_LanzaBadRequest() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> areaService.create(new CatalogDTO(null, "   ", true)));
        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    @DisplayName("create: nombre duplicado → lanza 409")
    void create_NombreDuplicado_LanzaConflict() {
        when(areaRepository.findFirstByNombre(anyString()))
                .thenReturn(Optional.of(AreaEntity.builder().id(2).nombre("Sistemas").activo(true).status(true).build()));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> areaService.create(new CatalogDTO(null, "Sistemas", true)));
        assertEquals(409, ex.getStatusCode().value());
    }

    @Test
    @DisplayName("update: id existente y nombre válido → actualiza")
    void update_DatosValidos_Actualiza() {
        AreaEntity existing = AreaEntity.builder().id(1).nombre("Vieja").activo(true).build();
        AreaEntity saved = AreaEntity.builder().id(1).nombre("Nueva").activo(false).build();

        when(areaRepository.findByIdAndStatusTrue(1)).thenReturn(Optional.of(existing));
        when(areaRepository.existsByNombreAndIdNot(anyString(), eq(1))).thenReturn(false);
        when(areaRepository.save(any())).thenReturn(saved);

        CatalogDTO result = areaService.update(1, new CatalogDTO(null, "nueva", false));

        assertEquals("Nueva", result.name());
        assertFalse(result.active());
    }

    @Test
    @DisplayName("update: id no existente → lanza NoSuchElement")
    void update_IdNoExiste_LanzaExcepcion() {
        when(areaRepository.findByIdAndStatusTrue(99)).thenReturn(Optional.empty());
        assertThrows(com.app.usochicamochabackend.exception.ResourceNotFoundException.class,
                () -> areaService.update(99, new CatalogDTO(null, "Test", true)));
    }

    @Test
    @DisplayName("delete: borrado lógico (status y activo en false), nunca DELETE, y queda en la auditoría")
    void delete_BorradoLogico() {
        AreaEntity area = AreaEntity.builder().id(3).nombre("Sistemas").activo(true).status(true).build();
        when(areaRepository.findByIdAndStatusTrue(3)).thenReturn(Optional.of(area));

        areaService.delete(3);

        assertFalse(area.getStatus());
        assertFalse(area.getActivo());
        verify(areaRepository).save(area);
        verify(areaRepository, never()).deleteById(any());
        verify(saveActionUseCase).save(contains("Sistemas"));
    }

    @Test
    @DisplayName("delete: id inexistente o ya eliminado → 404 (antes 204)")
    void delete_NoExiste_404() {
        when(areaRepository.findByIdAndStatusTrue(9)).thenReturn(Optional.empty());
        assertThrows(com.app.usochicamochabackend.exception.ResourceNotFoundException.class, () -> areaService.delete(9));
    }

    @Test
    @DisplayName("create: con el nombre de una eliminada la restaura en vez de chocar con el índice único")
    void create_NombreDeEliminada_LaRestaura() {
        AreaEntity eliminada = AreaEntity.builder().id(7).nombre("Sistemas").activo(false).status(false).build();
        when(areaRepository.findFirstByNombre("Sistemas")).thenReturn(Optional.of(eliminada));
        when(areaRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        CatalogDTO result = areaService.create(new CatalogDTO(null, "sistemas", true));

        assertEquals(7, result.id());
        assertTrue(eliminada.getStatus());
        assertTrue(eliminada.getActivo());
    }
}
