package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest;
import com.app.usochicamochabackend.substation.application.dto.EquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.EquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoRequest;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoResponse;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationCatalogAdminUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationEquiposUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationTiposEquipoUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ListaRepuestosEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.RepuestoEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.DisciplinaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ListaRepuestosRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.RepuestoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Tipos de equipo (V61): componentes y preventivo de la ficha F18, y la periodicidad tomada de un repuesto. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SubstationTiposEquipoIntegrationTest {

    @MockitoBean
    private com.app.usochicamochabackend.substation.application.port.SubstationEventosPort eventos;

    @Autowired private SubstationTiposEquipoUseCase tiposUseCase;
    @Autowired private SubstationCatalogAdminUseCase catalogAdminUseCase;
    @Autowired private SubstationEquiposUseCase equiposUseCase;
    @Autowired private UserRepositoryJpa userRepositoryJpa;
    @Autowired private DisciplinaRepository disciplinaRepository;
    @Autowired private EstacionRepository estacionRepository;
    @Autowired private ConjuntoElementoRepository conjuntoElementoRepository;
    @Autowired private RepuestoRepository repuestoRepository;
    @Autowired private ListaRepuestosRepository listaRepuestosRepository;

    private UserPrincipal usuario;
    private EstacionEntity ayalas;
    private ItemCatalogoResponse bombas;
    private Long rodamiento;  // vida útil 5000 h
    private Long empaque;     // sin vida útil
    private DisciplinaEntity electromecanico;

    @BeforeEach
    void setUp() {
        UserEntity user = userRepositoryJpa.save(UserEntity.builder()
                .username("admin.tipos").fullName("Administrador").email("tipos@example.com")
                .role("ADMIN").password("x").status(true).build());
        usuario = new UserPrincipal(user.getId(), user.getUsername());
        electromecanico = disciplinaRepository.save(DisciplinaEntity.builder().capturaMovil(true).codigo("ELECTROMECANICO").nombre("Electromecánico")
                .conjuntos(DisciplinaEntity.CONJUNTOS_OBLIGATORIO).usaElementos(true).usaEquipos(true).build());
        ayalas = estacionRepository.save(EstacionEntity.builder()
                .nombre("Ayalas").tipo("BOMBEO").frecuenciaBase("TRIMESTRAL").status(true).build());
        bombas = catalogAdminUseCase.crearConjunto(new ItemCatalogoRequest("Bomba", "ELECTROMECANICO", null), usuario);
        catalogAdminUseCase.guardarElementosConjunto(bombas.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(null, "Rodamientos", false, List.of(
                        new ConjuntoElementosRequest.RepuestoItem(null, "6313-C3", null, null, 5000),
                        new ConjuntoElementosRequest.RepuestoItem(null, "Empaque", null, null, null))))), usuario);
        var repuestos = catalogAdminUseCase.listarConjuntos("ELECTROMECANICO", false).get(0).elementos().get(0).repuestos();
        rodamiento = repuestos.get(0).id();
        empaque = repuestos.get(1).id();
    }

    private TipoEquipoResponse bombaEstandar() {
        return tiposUseCase.crear(new TipoEquipoRequest("Bomba de eje horizontal",
                List.of(new TipoEquipoRequest.Componente(null, "B-01", "Impulsor", "1"),
                        new TipoEquipoRequest.Componente(null, null, "Rodamientos", "2")),
                List.of(new TipoEquipoRequest.Preventivo(null, "Cambio de aceite", "Cada 3000 horas", "Hidráulico 68", null),
                        new TipoEquipoRequest.Preventivo(null, "Cambio de rodamientos", "esto se ignora", "Rodamientos 6313-C3",
                                rodamiento))), usuario);
    }

    @Test
    void laPeriodicidadEnlazadaAUnRepuestoSaleDeSuVidaUtil() {
        TipoEquipoResponse t = bombaEstandar();
        assertEquals(List.of("Impulsor", "Rodamientos"), t.componentes().stream().map(TipoEquipoResponse.Componente::descripcion).toList());
        assertEquals("Cada 3000 horas", t.preventivo().get(0).periodicidad());
        assertEquals("Cada 5000 horas", t.preventivo().get(1).periodicidad());
        assertEquals("6313-C3", t.preventivo().get(1).repuestoNombre());

        // Un repuesto sin vida útil no puede dar la periodicidad.
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> tiposUseCase.crear(new TipoEquipoRequest(
                "Bomba vertical", null, List.of(new TipoEquipoRequest.Preventivo(null, "Cambio de empaque", null, null, empaque))),
                usuario));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
    }

    @Test
    void editarReemplazaLasListasYNullNoLasToca() {
        TipoEquipoResponse t = bombaEstandar();
        TipoEquipoResponse soloNombre = tiposUseCase.actualizar(t.id(), new TipoEquipoRequest("Bomba horizontal", null, null), usuario);
        assertEquals(2, soloNombre.componentes().size());
        assertEquals(2, soloNombre.preventivo().size());

        TipoEquipoResponse editado = tiposUseCase.actualizar(t.id(), new TipoEquipoRequest("Bomba horizontal",
                List.of(new TipoEquipoRequest.Componente(t.componentes().get(1).id(), null, "Rodamientos", "2 juegos")),
                List.of()), usuario);
        assertEquals(List.of("2 juegos"), editado.componentes().stream().map(TipoEquipoResponse.Componente::cantidad).toList());
        assertEquals(List.of(), editado.preventivo());
    }

    @Test
    void elEquipoDiceSuTipoYDondeEstaElManual() {
        TipoEquipoResponse t = bombaEstandar();
        EquipoResponse bomba = equiposUseCase.crearEquipo(new EquipoRequest(ayalas.getId(), bombas.id(), "Bomba 1", null,
                null, null, null, null, null, null, true, null, null, null, List.of(), null, null, t.id(),
                "  Copia magnética (Mantenimiento) "), usuario);
        assertEquals(t.id(), bomba.tipoEquipoId());
        assertEquals("Bomba de eje horizontal", bomba.tipoEquipoNombre());
        assertEquals("Copia magnética (Mantenimiento)", bomba.ubicacionManual());

        // No se quita un tipo que tiene equipos; con 0 el equipo queda sin tipo y ya se puede quitar.
        ResponseStatusException enUso = assertThrows(ResponseStatusException.class,
                () -> tiposUseCase.cambiarEstado(t.id(), false, usuario));
        assertEquals(HttpStatus.CONFLICT, enUso.getStatusCode());
        EquipoResponse sinTipo = equiposUseCase.actualizarEquipo(bomba.id(), new EquipoRequest(ayalas.getId(), bombas.id(),
                "Bomba 1", null, null, null, null, null, null, null, true, null, null, null, null, null, null, 0L, null), usuario);
        assertNull(sinTipo.tipoEquipoId());
        assertEquals("Copia magnética (Mantenimiento)", sinTipo.ubicacionManual(), "null no la cambia");
        assertEquals(false, tiposUseCase.cambiarEstado(t.id(), false, usuario).activo());
    }

    @Test
    void dosTiposActivosNoSeLlamanIgual() {
        bombaEstandar();
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> tiposUseCase.crear(new TipoEquipoRequest("bomba de EJE  horizontal", null, null), usuario));
        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
    }

    /** Prueba del tipo al límite (2026-12-23, A): un componente nuevo solo del F18 (sin casillas) se guarda con sus repuestos. */
    @Test
    void unComponenteNuevoSinCasillasSeGuardaConSusRepuestos() {
        TipoEquipoResponse t = tiposUseCase.crear(new TipoEquipoRequest("Bomba F18", List.of(
                new TipoEquipoRequest.Componente(null, null, "Placa de datos", "1", List.of(), false, false, null, null,
                        List.of(), List.of()),
                new TipoEquipoRequest.Componente(null, null, "Sello", "1", List.of(), false, false, null, null,
                        List.of(new ConjuntoElementosRequest.RepuestoItem(null, "Sello 45 mm", null, 12, null)), List.of())),
                null), usuario);
        assertEquals(List.of("Placa de datos", "Sello"), t.componentes().stream().map(TipoEquipoResponse.Componente::descripcion).toList());
        assertEquals(List.of("Sello 45 mm"), t.componentes().get(1).repuestos().stream().map(r -> r.nombre()).toList());

        // Agregar otro a un tipo que ya existe.
        TipoEquipoResponse editado = tiposUseCase.actualizar(t.id(), new TipoEquipoRequest("Bomba F18", List.of(
                new TipoEquipoRequest.Componente(t.componentes().get(0).id(), null, "Placa de datos", "1", List.of(), false, false,
                        null, null, List.of(), List.of()),
                new TipoEquipoRequest.Componente(t.componentes().get(1).id(), null, "Sello", "1", List.of(), false, false,
                        null, null, null, List.of()),
                new TipoEquipoRequest.Componente(null, null, "Base", "1", List.of(), false, false, null, null,
                        List.of(new ConjuntoElementosRequest.RepuestoItem(null, "Pernos", null, 24, null)), List.of())),
                null, null, t.version()), usuario);
        assertEquals(3, editado.componentes().size());
        assertEquals(List.of("Pernos"), editado.componentes().get(2).repuestos().stream().map(r -> r.nombre()).toList());
        // Cada lista tiene su componente (ck_mant_lista_repuestos_duenio).
        assertEquals(0, listaRepuestosRepository.findAll().stream()
                .filter(l -> l.getNombre().startsWith("Bomba F18") && l.getTipoComponente() == null).count());
    }

    /** Prueba del tipo al límite (2026-12-23, E): «Duplicar tipo». */
    @Test
    void duplicarCopiaTodoYEnlazaElPreventivoASuCopia() {
        TipoEquipoResponse t = tiposUseCase.crear(new TipoEquipoRequest("Motor WEG", List.of(
                new TipoEquipoRequest.Componente(null, "M-01", "Rodamientos", "2", List.of("ELECTROMECANICO"), true, false, null, 20000,
                        List.of(new ConjuntoElementosRequest.RepuestoItem(null, "6316-C3", null, null, 15000)),
                        List.of(new TipoEquipoRequest.Medida("ELECTROMECANICO", "Temperatura", "NUMERO", "°C", null, null, false, null, null)))),
                null, "MOTOR", null), usuario);
        Long rod = t.componentes().get(0).repuestos().get(0).id();
        t = tiposUseCase.actualizar(t.id(), new TipoEquipoRequest("Motor WEG", null, List.of(
                new TipoEquipoRequest.Preventivo(null, "Cambio de rodamientos", null, null, rod),
                new TipoEquipoRequest.Preventivo(null, "Cambio de empaque", "Cada año", null, null),
                new TipoEquipoRequest.Preventivo(null, "Rodamiento del conjunto", null, null, rodamiento)), "MOTOR", t.version()), usuario);

        TipoEquipoResponse copia = tiposUseCase.duplicar(t.id(), usuario);
        assertEquals("Motor WEG (copia)", copia.nombre());
        assertEquals("MOTOR", copia.rol());
        assertEquals(0L, copia.equipos());
        var c = copia.componentes().get(0);
        assertEquals(List.of("M-01", "Rodamientos", "2"), List.of(c.codigo(), c.descripcion(), c.cantidad()));
        assertEquals(List.of("ELECTROMECANICO"), c.disciplinas());
        assertEquals(true, c.pideDetalle());
        assertEquals(20000, c.vidaUtilHoras());
        assertEquals(List.of("Temperatura"), c.medidas().stream().map(TipoEquipoResponse.Medida::nombre).toList());
        Long rodCopia = c.repuestos().get(0).id();
        assertFalse(rodCopia.equals(rod), "La copia tiene su propio repuesto");
        assertEquals(rodCopia, copia.preventivo().get(0).repuestoId());
        assertEquals("Cada 15000 horas", copia.preventivo().get(0).periodicidad());
        assertEquals("Cada año", copia.preventivo().get(1).periodicidad());
        // El de otra lista queda con su periodicidad escrita.
        assertNull(copia.preventivo().get(2).repuestoId());
        assertEquals("Cada 5000 horas", copia.preventivo().get(2).periodicidad());
        // El original no cambia y la segunda copia lleva número.
        assertEquals(rod, tiposUseCase.porIds(List.of(t.id())).get(t.id()).preventivo().get(0).repuestoId());
        assertEquals("Motor WEG (copia 2)", tiposUseCase.duplicar(t.id(), usuario).nombre());
    }
}
