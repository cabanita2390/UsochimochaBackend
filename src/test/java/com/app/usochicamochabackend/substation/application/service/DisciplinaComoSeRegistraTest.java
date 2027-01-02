package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.substation.application.dto.DisciplinaRequest;
import com.app.usochicamochabackend.substation.application.dto.DisciplinaResponse;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.DisciplinaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EquipoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** PUT /disciplinas/{codigo}: «Cómo se registra» desde Configuración. */
@ExtendWith(MockitoExtension.class)
class DisciplinaComoSeRegistraTest {

    private static final UserPrincipal ADMIN = new UserPrincipal(1L, "admin");

    @Mock private DisciplinaRepository disciplinaRepository;
    @Mock private ConjuntoRepository conjuntoRepository;
    @Mock private EquipoRepository equipoRepository;
    @Mock private SaveActionUseCase saveActionUseCase;

    @InjectMocks
    private SubstationCatalogAdminService service;

    private static DisciplinaEntity electromecanico() {
        return DisciplinaEntity.builder().id(3L).codigo("ELECTROMECANICO").nombre("Electromecánico").sigla("M").orden(3)
                .capturaMovil(false).conjuntos(DisciplinaEntity.CONJUNTOS_OBLIGATORIO).usaElementos(true)
                .usaEquipos(true).usaRepuestos(false).usaCriticos(true).usaEstado(true).build();
    }

    private static DisciplinaEntity civil() {
        return DisciplinaEntity.builder().id(1L).codigo("CIVIL").nombre("Civil").sigla("C").orden(1)
                .capturaMovil(true).conjuntos(DisciplinaEntity.CONJUNTOS_NO).usaElementos(false).build();
    }

    private static DisciplinaRequest pedido(Boolean movil, String conjuntos, Boolean equipos, Boolean repuestos,
            Boolean criticos, Boolean estado) {
        return new DisciplinaRequest(movil, conjuntos, equipos, repuestos, criticos, estado);
    }

    private static HttpStatus estado(Throwable e) {
        return HttpStatus.valueOf(((ResponseStatusException) e).getStatusCode().value());
    }

    @Test
    void cambiaSoloLoPedidoYLoDejaEnLaBitacora() {
        DisciplinaEntity d = electromecanico();
        when(disciplinaRepository.findByCodigo("ELECTROMECANICO")).thenReturn(Optional.of(d));
        when(disciplinaRepository.save(d)).thenReturn(d);

        DisciplinaResponse r = service.actualizarDisciplina("ELECTROMECANICO",
                pedido(true, null, null, true, null, null), ADMIN);

        assertThat(r.capturaMovil()).isTrue();
        assertThat(r.usaRepuestos()).isTrue();
        // Lo que no vino queda igual.
        assertThat(r.conjuntos()).isEqualTo("OBLIGATORIO");
        assertThat(r.usaCriticos()).isTrue();
        assertThat(r.usaEstado()).isTrue();
        verify(saveActionUseCase).save(contains("cómo se registra Electromecánico: celular sí, repuestos sí"));
    }

    @Test
    void sinCambiosNoGuardaNiAudita() {
        DisciplinaEntity d = electromecanico();
        when(disciplinaRepository.findByCodigo("ELECTROMECANICO")).thenReturn(Optional.of(d));

        service.actualizarDisciplina("ELECTROMECANICO", pedido(false, "obligatorio", true, null, null, null), ADMIN);

        verify(disciplinaRepository, never()).save(any());
        verify(saveActionUseCase, never()).save(any());
    }

    @Test
    void combinacionesSinSentidoResponden400() {
        when(disciplinaRepository.findByCodigo("ELECTROMECANICO")).thenAnswer(i -> Optional.of(electromecanico()));
        when(disciplinaRepository.findByCodigo("CIVIL")).thenAnswer(i -> Optional.of(civil()));

        // Conjuntos desconocido.
        assertThatThrownBy(() -> service.actualizarDisciplina("ELECTROMECANICO", pedido(null, "A VECES", null, null, null, null), ADMIN))
                .satisfies(e -> assertThat(estado(e)).isEqualTo(HttpStatus.BAD_REQUEST));
        // Hoja de vida sin conjuntos.
        assertThatThrownBy(() -> service.actualizarDisciplina("CIVIL", pedido(null, null, true, null, null, null), ADMIN))
                .satisfies(e -> assertThat(estado(e)).isEqualTo(HttpStatus.BAD_REQUEST));
        // Repuestos sin hoja de vida.
        assertThatThrownBy(() -> service.actualizarDisciplina("CIVIL", pedido(null, "OPCIONAL", null, true, null, null), ADMIN))
                .satisfies(e -> assertThat(estado(e)).isEqualTo(HttpStatus.BAD_REQUEST));
        // Crítico o estado en una disciplina que no marca elementos.
        assertThatThrownBy(() -> service.actualizarDisciplina("CIVIL", pedido(null, null, null, null, null, true), ADMIN))
                .satisfies(e -> assertThat(estado(e)).isEqualTo(HttpStatus.BAD_REQUEST))
                .hasMessageContaining("Civil no marca elementos");
        verify(disciplinaRepository, never()).save(any());
    }

    @Test
    void noQuitaConjuntosNiEquiposQueSiguenActivos() {
        when(disciplinaRepository.findByCodigo("ELECTROMECANICO")).thenAnswer(i -> Optional.of(electromecanico()));
        when(conjuntoRepository.findByDisciplina_CodigoAndStatusTrueOrderByNombreAsc("ELECTROMECANICO"))
                .thenReturn(List.of(new ConjuntoEntity(), new ConjuntoEntity()));
        when(equipoRepository.activosDeDisciplina("ELECTROMECANICO")).thenReturn(List.of(new EquipoEntity()));

        assertThatThrownBy(() -> service.actualizarDisciplina("ELECTROMECANICO",
                pedido(null, "NO", false, null, false, false), ADMIN))
                .satisfies(e -> assertThat(estado(e)).isEqualTo(HttpStatus.CONFLICT))
                .hasMessageContaining("2 conjuntos activos");
        assertThatThrownBy(() -> service.actualizarDisciplina("ELECTROMECANICO",
                pedido(null, null, false, null, null, null), ADMIN))
                .satisfies(e -> assertThat(estado(e)).isEqualTo(HttpStatus.CONFLICT))
                .hasMessageContaining("1 equipo activo");
        verify(disciplinaRepository, never()).save(any());
    }

    @Test
    void sinEquiposActivosSePuedeQuitarLaHojaDeVida() {
        DisciplinaEntity d = electromecanico();
        when(disciplinaRepository.findByCodigo("ELECTROMECANICO")).thenReturn(Optional.of(d));
        when(equipoRepository.activosDeDisciplina("ELECTROMECANICO")).thenReturn(List.of());
        when(disciplinaRepository.save(d)).thenReturn(d);

        assertThat(service.actualizarDisciplina("ELECTROMECANICO", pedido(null, null, false, null, null, null), ADMIN)
                .usaEquipos()).isFalse();
    }

    @Test
    void disciplinaInexistenteResponde404() {
        when(disciplinaRepository.findByCodigo("MECANICO")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.actualizarDisciplina("MECANICO", pedido(true, null, null, null, null, null), ADMIN))
                .satisfies(e -> assertThat(estado(e)).isEqualTo(HttpStatus.NOT_FOUND));
    }
}
