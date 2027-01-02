package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.substation.application.dto.ConfirmarRepuestoRequest;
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
    @Autowired private com.app.usochicamochabackend.substation.application.port.SubstationCatalogAdminUseCase catalogAdminUseCase;
    @Autowired private jakarta.persistence.EntityManager entityManager;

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
                .usaCriticos(true).usaEstado(true).usaRepuestos(true).build());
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

    @Test
    void confirmarDejaLaListaSinAbrirLaConfiguracion() {
        visita(null, List.of(new ElementoOtroRequest(valvulas.getId(), "Válvula de pie")));
        RepuestoEntity bueno = repuestoRepository.save(RepuestoEntity.builder().conjuntoElemento(mariposa).nombre("6311 ZZ")
                .clave("6311zz").build());
        RepuestoEntity escrito = repuestoRepository.save(RepuestoEntity.builder().conjuntoElemento(mariposa).nombre("SKF 6311 ZZ")
                .clave("skf6311zz").provisional(true).build());

        PorRevisarResponse r = porRevisarUseCase.listar("ELECTROMECANICO");
        assertEquals(List.of(new PorRevisarResponse.Opcion(bueno.getId(), "6311 ZZ")), r.repuestos().get(0).opciones());

        ResponseStatusException repetido = assertThrows(ResponseStatusException.class,
                () -> porRevisarUseCase.confirmarRepuesto(escrito.getId(), new ConfirmarRepuestoRequest("6311-zz"), admin));
        assertEquals(HttpStatus.CONFLICT, repetido.getStatusCode());
        assertEquals("6311 ZZ SKF", porRevisarUseCase.confirmarRepuesto(escrito.getId(), new ConfirmarRepuestoRequest("6311 ZZ SKF"), admin).nombre());
        porRevisarUseCase.confirmarElemento(r.elementos().get(0).conjuntoElementoId(), admin);
        assertEquals(0, porRevisarUseCase.listar("ELECTROMECANICO").total());
    }

    @Test
    void alConfirmarSeLePoneLaVidaUtilYLasVisitasQueLoUsaronSeRecalculan() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(new EjecucionRequest(LocalDate.of(2026, 3, 22), 3, 4,
                ayalas.getId(), "ELECTROMECANICO", "PREVENTIVO", "INSPECCION", inspeccion.getId(), null, null, "CONFORME",
                "Se cambia la cruceta", null, UUID.randomUUID(), null, List.of(valvulas.getId()), null, null, null,
                List.of(new ElementoMarcadoRequest(valvulas.getId(), mariposa.getElemento().getId(), null, null, null,
                        null, null, null, null)), null,
                List.of(new com.app.usochicamochabackend.substation.application.dto.RepuestoVisitaRequest(null,
                        valvulas.getId(), mariposa.getElemento().getId(), null, null, "Cruceta acople", java.math.BigDecimal.ONE)),
                null, null, null, null), operario);
        assertEquals(1, v.repuestos().size());
        assertNull(v.repuestos().get(0).proximoCambioFecha(), "Escrito a mano: sin vida útil");
        Long id = v.repuestos().get(0).repuestoId();

        // Sin cambiarVidaUtil (web anterior) la deja como estaba.
        porRevisarUseCase.confirmarRepuesto(id, new ConfirmarRepuestoRequest(null), admin);
        assertNull(repuestoRepository.findById(id).orElseThrow().getVidaUtilMeses());

        porRevisarUseCase.confirmarRepuesto(id, new ConfirmarRepuestoRequest(null, 6, null, true), admin);
        assertEquals(6, repuestoRepository.findById(id).orElseThrow().getVidaUtilMeses());
        assertEquals(LocalDate.of(2026, 9, 22), ejecucionUseCase.obtenerEjecucion(v.id()).repuestos().get(0).proximoCambioFecha());

        // «Sin vida útil»: los dos null con cambiarVidaUtil.
        porRevisarUseCase.confirmarRepuesto(id, new ConfirmarRepuestoRequest(null, null, null, true), admin);
        assertNull(ejecucionUseCase.obtenerEjecucion(v.id()).repuestos().get(0).proximoCambioFecha());
    }

    // ---------------------------------------------------------------------
    // Revisión 2026-12-22: guardar en Configuración no decide por el administrador
    // ---------------------------------------------------------------------

    @Test
    void loQueLlegaDelCelularHaceQueUnaPaginaAbiertaDesdeAntesNoLoBorreAlGuardar() {
        int vista = conjuntoRepository.findById(valvulas.getId()).orElseThrow().getVersion();
        visita(null, List.of(new ElementoOtroRequest(valvulas.getId(), "Válvula de pie")));
        entityManager.flush();
        entityManager.clear(); // cada pedido es su propia transacción: el guardado lee la versión de la base

        // La página se abrió antes de la visita: manda solo la mariposa con la versión que vio.
        var soloMariposa = new com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest(List.of(
                new com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest.Item(
                        mariposa.getElemento().getId(), null, false)), vista);
        ResponseStatusException viejo = assertThrows(ResponseStatusException.class,
                () -> catalogAdminUseCase.guardarElementosConjunto(valvulas.getId(), soloMariposa, admin));
        assertEquals(HttpStatus.CONFLICT, viejo.getStatusCode());
        assertEquals(List.of("Válvula de pie"), porRevisarUseCase.listar("ELECTROMECANICO").elementos().stream()
                .map(PorRevisarResponse.Elemento::elemento).toList(), "sigue ahí, por revisar");
    }

    @Test
    void guardarElConjuntoConUnPorRevisarNoLoConfirma() {
        visita(null, List.of(new ElementoOtroRequest(valvulas.getId(), "Válvula de pie")));
        RepuestoEntity escrito = repuestoRepository.save(RepuestoEntity.builder().conjuntoElemento(mariposa).nombre("Empaque 8\"")
                .clave("empaque8").provisional(true).build());
        entityManager.flush();
        entityManager.clear();
        Long dePie = conjuntoElementoRepository.findById(porRevisarUseCase.listar("ELECTROMECANICO").elementos().get(0)
                .conjuntoElementoId()).orElseThrow().getElemento().getId();
        int version = conjuntoRepository.findById(valvulas.getId()).orElseThrow().getVersion();

        // La web manda de vuelta todo lo que muestra, también lo «Por revisar».
        catalogAdminUseCase.guardarElementosConjunto(valvulas.getId(),
                new com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest(List.of(
                        new com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest.Item(
                                mariposa.getElemento().getId(), null, false, List.of(
                                        new com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest.RepuestoItem(
                                                escrito.getId(), "Empaque 8\"", null, null, null))),
                        new com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest.Item(dePie, null, false)),
                        version), admin);

        PorRevisarResponse r = porRevisarUseCase.listar("ELECTROMECANICO");
        assertEquals(List.of("Válvula de pie"), r.elementos().stream().map(PorRevisarResponse.Elemento::elemento).toList());
        assertEquals(List.of("Empaque 8\""), r.repuestos().stream().map(PorRevisarResponse.Repuesto::nombre).toList());
    }
}
