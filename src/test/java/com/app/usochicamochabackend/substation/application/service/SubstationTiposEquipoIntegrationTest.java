package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest;
import com.app.usochicamochabackend.substation.application.dto.EquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.EquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoRequest;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoResponse;
import com.app.usochicamochabackend.substation.application.dto.RepuestoDesdeTipoRequest;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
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

    // ---- Opción B: un componente de la ficha se vuelve repuesto del elemento (lo ve el celular) ----

    private List<String> repuestosDeRodamientos() {
        return catalogAdminUseCase.listarConjuntos("ELECTROMECANICO", false).get(0).elementos().get(0).repuestos().stream()
                .map(x -> x.nombre()).toList();
    }

    private RepuestoDesdeTipoRequest pedido(String nombre, Integer meses, Integer horas) {
        var ce = conjuntoElementoRepository.findByConjunto_IdOrderByOrdenAscIdAsc(bombas.id()).get(0);
        return new RepuestoDesdeTipoRequest(bombas.id(), ce.getElemento().getId(), nombre, null, meses, horas);
    }

    @Test
    void unComponenteSeVuelveRepuestoDelElemento() {
        electromecanico.setUsaRepuestos(true);
        TipoEquipoResponse t = bombaEstandar();
        RepuestoResponse r = tiposUseCase.crearRepuesto(t.id(), pedido("  Retenedor  85x110 ", null, 4000), usuario);
        assertEquals("Retenedor 85x110", r.nombre());
        assertEquals(4000, r.vidaUtilHoras());
        assertEquals(List.of("6313-C3", "Empaque", "Retenedor 85x110"), repuestosDeRodamientos());

        // Otra vez el mismo (escrito distinto): 409, no se duplica.
        ResponseStatusException dup = assertThrows(ResponseStatusException.class,
                () -> tiposUseCase.crearRepuesto(t.id(), pedido("RETENEDOR 85X110", null, null), usuario));
        assertEquals(HttpStatus.CONFLICT, dup.getStatusCode());

        // Dar meses y horas a la vez no vale.
        ResponseStatusException vida = assertThrows(ResponseStatusException.class,
                () -> tiposUseCase.crearRepuesto(t.id(), pedido("Sello", 6, 4000), usuario));
        assertEquals(HttpStatus.BAD_REQUEST, vida.getStatusCode());
    }

    @Test
    void unPorRevisarConElMismoNombreSeConfirmaEnVezDeDuplicarse() {
        electromecanico.setUsaRepuestos(true);
        TipoEquipoResponse t = bombaEstandar();
        var ce = conjuntoElementoRepository.findByConjunto_IdOrderByOrdenAscIdAsc(bombas.id()).get(0);
        RepuestoEntity provisional = repuestoRepository.save(RepuestoEntity.builder().conjuntoElemento(ce)
                .nombre("Nucleo de acople").provisional(true).build());
        RepuestoResponse r = tiposUseCase.crearRepuesto(t.id(), pedido("Núcleo de acople", 12, null), usuario);
        assertEquals(provisional.getId(), r.id());
        assertEquals("Núcleo de acople", r.nombre());
        assertEquals(12, r.vidaUtilMeses());
        assertFalse(repuestoRepository.findById(r.id()).orElseThrow().getProvisional());
    }

    @Test
    void siElElementoUsaUnaListaElRepuestoVaALaLista() {
        electromecanico.setUsaRepuestos(true);
        TipoEquipoResponse t = bombaEstandar();
        var ce = conjuntoElementoRepository.findByConjunto_IdOrderByOrdenAscIdAsc(bombas.id()).get(0);
        ListaRepuestosEntity lista = listaRepuestosRepository.save(ListaRepuestosEntity.builder()
                .disciplina(electromecanico).nombre("Rodamientos SKF").build());
        ce.setListaRepuestos(lista);
        RepuestoResponse r = tiposUseCase.crearRepuesto(t.id(), pedido("6315-C3", null, 5000), usuario);
        RepuestoEntity guardado = repuestoRepository.findById(r.id()).orElseThrow();
        assertEquals(lista.getId(), guardado.getLista().getId());
        assertNull(guardado.getConjuntoElemento());
    }

    @Test
    void sinRepuestosEnLaDisciplinaOElementoAjenoNoSeCrea() {
        TipoEquipoResponse t = bombaEstandar();
        ResponseStatusException sinRepuestos = assertThrows(ResponseStatusException.class,
                () -> tiposUseCase.crearRepuesto(t.id(), pedido("Retenedor", null, null), usuario));
        assertEquals(HttpStatus.BAD_REQUEST, sinRepuestos.getStatusCode());

        electromecanico.setUsaRepuestos(true);
        assertThrows(RuntimeException.class, () -> tiposUseCase.crearRepuesto(t.id(),
                new RepuestoDesdeTipoRequest(bombas.id(), 999_999L, "Retenedor", null, null, null), usuario));
    }
}
