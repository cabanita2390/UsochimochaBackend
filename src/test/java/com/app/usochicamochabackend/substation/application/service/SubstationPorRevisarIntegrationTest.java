package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.substation.application.dto.EjecucionRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionResponse;
import com.app.usochicamochabackend.substation.application.dto.ElementoMarcadoRequest;
import com.app.usochicamochabackend.substation.application.dto.ElementoOtroRequest;
import com.app.usochicamochabackend.substation.application.dto.PorRevisarResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationEjecucionUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationPorRevisarUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.ActividadEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ListaRepuestosEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.RepuestoEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ActividadRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.DisciplinaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ListaRepuestosRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.RepuestoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** «Por revisar» (V61): lo escrito a mano en el celular espera al administrador. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SubstationPorRevisarIntegrationTest {

    @MockitoBean
    private com.app.usochicamochabackend.substation.application.port.SubstationEventosPort eventos;

    @Autowired private SubstationPorRevisarUseCase porRevisarUseCase;
    @Autowired private SubstationEjecucionUseCase ejecucionUseCase;
    @Autowired private UserRepositoryJpa userRepositoryJpa;
    @Autowired private DisciplinaRepository disciplinaRepository;
    @Autowired private EstacionRepository estacionRepository;
    @Autowired private ActividadRepository actividadRepository;
    @Autowired private ConjuntoRepository conjuntoRepository;
    @Autowired private ElementoRepository elementoRepository;
    @Autowired private ConjuntoElementoRepository conjuntoElementoRepository;
    @Autowired private ListaRepuestosRepository listaRepuestosRepository;
    @Autowired private RepuestoRepository repuestoRepository;

    private UserPrincipal operario;
    private UserPrincipal admin;
    private DisciplinaEntity electromecanico;
    private DisciplinaEntity electrico;
    private EstacionEntity ayalas;
    private ActividadEntity inspeccion;
    private ConjuntoEntity valvulas;
    private ConjuntoElementoEntity mariposa;

    @BeforeEach
    void setUp() {
        UserEntity user = userRepositoryJpa.save(UserEntity.builder()
                .username("mecanico.revisar").fullName("Orlando Rodríguez").email("revisar@example.com")
                .role("OPERARIO").password("x").status(true).build());
        operario = new UserPrincipal(user.getId(), user.getUsername());
        UserEntity jefe = userRepositoryJpa.save(UserEntity.builder()
                .username("admin.revisar").fullName("Administrador").email("admin.revisar@example.com")
                .role("ADMIN").password("x").status(true).build());
        admin = new UserPrincipal(jefe.getId(), jefe.getUsername());

        electrico = disciplinaRepository.save(DisciplinaEntity.builder().capturaMovil(true).codigo("ELECTRICO").nombre("Eléctrico")
                .conjuntos(DisciplinaEntity.CONJUNTOS_OPCIONAL).usaElementos(true).build());
        electromecanico = disciplinaRepository.save(DisciplinaEntity.builder().capturaMovil(true).codigo("ELECTROMECANICO")
                .nombre("Electromecánico").conjuntos(DisciplinaEntity.CONJUNTOS_OBLIGATORIO).usaElementos(true)
                .usaCriticos(true).usaEstado(true).build());
        ayalas = estacionRepository.save(EstacionEntity.builder()
                .nombre("Ayalas").tipo("BOMBEO").frecuenciaBase("TRIMESTRAL").status(true).build());
        inspeccion = actividadRepository.save(ActividadEntity.builder().capturaMovilHabilitada(true).nombre("Inspección equipos electromecánicos")
                .disciplina(electromecanico).capturaMovilHabilitada(true).status(true).build());
        valvulas = conjuntoRepository.save(ConjuntoEntity.builder().nombre("Válvulas").disciplina(electromecanico).build());
        ElementoEntity elemento = elementoRepository.save(ElementoEntity.builder().nombre("Válvula mariposa")
                .disciplina(electromecanico).build());
        mariposa = conjuntoElementoRepository.save(ConjuntoElementoEntity.builder().conjunto(valvulas).elemento(elemento).build());
    }

    private EjecucionResponse visita(String criticoOtro, List<ElementoOtroRequest> otros) {
        return ejecucionUseCase.registrarEjecucion(new EjecucionRequest(LocalDate.of(2026, 3, 22), 3, 4, ayalas.getId(),
                "ELECTROMECANICO", "PREVENTIVO", "INSPECCION", inspeccion.getId(), null, null, "CONFORME",
                "Se revisan las válvulas", null, UUID.randomUUID(), null, List.of(valvulas.getId()), null, null, null,
                List.of(new ElementoMarcadoRequest(valvulas.getId(), mariposa.getElemento().getId(), null, null, null,
                        null, null, null, null)),
                otros, null, null, null, null, criticoOtro), operario);
    }

    @Test
    void reuneLoEscritoEnElCelularHastaQueSeRevisa() {
        EjecucionResponse v = visita("Sello mecánico goteando", List.of(new ElementoOtroRequest(valvulas.getId(), "Válvula de pie")));
        visita(null, null);  // sin crítico escrito: no aparece

        // Un repuesto provisional en un elemento y otro en una lista; uno ya revisado no aparece.
        repuestoRepository.save(RepuestoEntity.builder().conjuntoElemento(mariposa).nombre("Empaque 8\"")
                .clave("empaque8").provisional(true).build());
        repuestoRepository.save(RepuestoEntity.builder().conjuntoElemento(mariposa).nombre("Eje")
                .clave("eje").build());
        ListaRepuestosEntity rodamientos = listaRepuestosRepository.save(ListaRepuestosEntity.builder()
                .disciplina(electromecanico).nombre("Rodamientos").build());
        repuestoRepository.save(RepuestoEntity.builder().lista(rodamientos).nombre("6315 C3")
                .clave("6315c3").provisional(true).build());

        PorRevisarResponse r = porRevisarUseCase.listar("ELECTROMECANICO");
        assertEquals(List.of("Válvula de pie"), r.elementos().stream().map(PorRevisarResponse.Elemento::elemento).toList());
        assertEquals("Válvulas", r.elementos().get(0).conjunto());
        // QA 2026-12-17: quién y cuándo, de la primera visita que lo usó (sin visita, vacío).
        assertEquals("Orlando Rodríguez", r.elementos().get(0).operario());
        assertEquals(v.fecha(), r.elementos().get(0).fecha());
        assertNull(r.repuestos().get(0).operario(), "creado sin visita: nadie lo escribió en el celular");
        assertEquals(List.of("Empaque 8\"", "6315 C3"), r.repuestos().stream().map(PorRevisarResponse.Repuesto::nombre).toList());
        assertEquals("Válvula mariposa", r.repuestos().get(0).elemento());
        assertEquals("Rodamientos", r.repuestos().get(1).lista());
        assertEquals(1, r.criticos().size());
        PorRevisarResponse.Critico critico = r.criticos().get(0);
        assertEquals(v.id(), critico.ejecucionId());
        assertEquals("Sello mecánico goteando", critico.texto());
        assertEquals("Orlando Rodríguez", critico.operario());
        assertEquals("Ayalas", critico.estacion());
        assertEquals(4, r.total());

        // Otra disciplina no ve nada; sin disciplina, todo.
        assertEquals(0, porRevisarUseCase.listar("ELECTRICO").total());
        assertEquals(4, porRevisarUseCase.listar(null).total());

        porRevisarUseCase.marcarCriticoVisto(v.id(), admin);
        porRevisarUseCase.marcarCriticoVisto(v.id(), admin);  // dos veces no falla
        assertEquals(List.of(), porRevisarUseCase.listar("ELECTROMECANICO").criticos());
        assertEquals(true, ejecucionUseCase.obtenerEjecucion(v.id()).criticoOtroVisto());
    }

    @Test
    void sinCriticoEscritoNoHayNadaQueMarcar() {
        EjecucionResponse v = visita(null, null);
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> porRevisarUseCase.marcarCriticoVisto(v.id(), admin));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
    }
}
