package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionResponse;
import com.app.usochicamochabackend.substation.application.dto.ElementoDeConjuntoResponse;
import com.app.usochicamochabackend.substation.application.dto.ElementoMarcadoRequest;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoRequest;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoResponse;
import com.app.usochicamochabackend.substation.application.dto.ListaRepuestosRequest;
import com.app.usochicamochabackend.substation.application.dto.ListaRepuestosResponse;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
import com.app.usochicamochabackend.substation.application.dto.RepuestoVisitaRequest;
import com.app.usochicamochabackend.substation.application.port.SubstationCatalogAdminUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationEjecucionUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationEquiposUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationListasRepuestosUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.ActividadEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ActividadRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.DisciplinaRepository;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Listas de repuestos compartidas (V61, D19): varios elementos usan las mismas referencias; «Otro» cae en la lista y
 * las referencias se comparan sin espacios ni guiones.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SubstationListasRepuestosIntegrationTest {

    @MockitoBean
    private com.app.usochicamochabackend.substation.application.port.SubstationEventosPort eventos;

    @Autowired private SubstationEjecucionUseCase ejecucionUseCase;
    @Autowired private SubstationCatalogAdminUseCase catalogAdminUseCase;
    @Autowired private SubstationEquiposUseCase equiposUseCase;
    @Autowired private SubstationListasRepuestosUseCase listasUseCase;
    @Autowired private UserRepositoryJpa userRepositoryJpa;
    @Autowired private DisciplinaRepository disciplinaRepository;
    @Autowired private EstacionRepository estacionRepository;
    @Autowired private ActividadRepository actividadRepository;

    private UserPrincipal usuario;
    private EstacionEntity ayalas;
    private ActividadEntity inspeccion;
    private ItemCatalogoResponse bomba;
    private ItemCatalogoResponse reductor;
    private ListaRepuestosResponse rodamientos;

    @BeforeEach
    void setUp() {
        UserEntity user = userRepositoryJpa.save(UserEntity.builder()
                .username("admin.listas").fullName("Administrador").email("listas@example.com")
                .role("ADMIN").password("x").status(true).build());
        usuario = new UserPrincipal(user.getId(), user.getUsername());
        disciplinaRepository.save(DisciplinaEntity.builder().capturaMovil(true).codigo("ELECTROMECANICO").nombre("Electromecánico")
                .conjuntos(DisciplinaEntity.CONJUNTOS_OBLIGATORIO).usaElementos(true).usaEquipos(true)
                .usaRepuestos(true).build());
        ayalas = estacionRepository.save(EstacionEntity.builder()
                .nombre("Ayalas").tipo("BOMBEO").frecuenciaBase("TRIMESTRAL").status(true).build());
        inspeccion = actividadRepository.save(ActividadEntity.builder().capturaMovilHabilitada(true).nombre("Mantenimiento mecánico")
                .disciplina(disciplinaRepository.findByCodigo("ELECTROMECANICO").orElseThrow())
                .capturaMovilHabilitada(true).status(true).build());

        rodamientos = listasUseCase.crear(new ListaRepuestosRequest("ELECTROMECANICO", "Rodamientos de bombas", List.of(
                new ConjuntoElementosRequest.RepuestoItem(null, "6311-ZZ", null, 12, null),
                new ConjuntoElementosRequest.RepuestoItem(null, "6313 2RS", null, 12, null))), usuario);
        bomba = conjuntoConRodamientos("Bomba");
        reductor = conjuntoConRodamientos("Reductor");
    }

    private ItemCatalogoResponse conjuntoConRodamientos(String nombre) {
        ItemCatalogoResponse c = catalogAdminUseCase.crearConjunto(
                new ItemCatalogoRequest(nombre, "ELECTROMECANICO", null), usuario);
        catalogAdminUseCase.guardarElementosConjunto(c.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(null, "Rodamientos", false, null, null, null, null, null, null,
                        rodamientos.id()))), usuario);
        return c;
    }

    private ElementoDeConjuntoResponse rodamientosDe(ItemCatalogoResponse conjunto) {
        return catalogAdminUseCase.listarConjuntos("ELECTROMECANICO", false).stream()
                .filter(c -> c.id().equals(conjunto.id())).findFirst().orElseThrow()
                .elementos().get(0);
    }

    private EjecucionResponse cambio(ItemCatalogoResponse conjunto, Long repuestoId, String otro) {
        LocalDate fecha = LocalDate.of(2026, 3, 22);
        Long elemento = rodamientosDe(conjunto).id();
        return ejecucionUseCase.registrarEjecucion(new EjecucionRequest(fecha, 3, 4, ayalas.getId(), "ELECTROMECANICO",
                "PREVENTIVO", "MANTENIMIENTO", inspeccion.getId(), null, null, "CONFORME", "Cambio de rodamientos", null,
                UUID.randomUUID(), null, List.of(conjunto.id()), null, null, null,
                List.of(new ElementoMarcadoRequest(conjunto.id(), elemento, null)), null,
                List.of(new RepuestoVisitaRequest(null, conjunto.id(), elemento, repuestoId, null, otro, BigDecimal.ONE)),
                null), usuario);
    }

    @Test
    void guardarElConjuntoComoLoReenviaLaWebNoFallaYConservaLasPiezasPropias() {
        // Una pieza propia de antes de usar la lista.
        catalogAdminUseCase.guardarElementosConjunto(bomba.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(rodamientosDe(bomba).id(), null, false, List.of(
                        new ConjuntoElementosRequest.RepuestoItem(null, "Retenedor", null, 6, null)), null, null, null, null, null, 0L))), usuario);
        catalogAdminUseCase.guardarElementosConjunto(bomba.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(rodamientosDe(bomba).id(), null, false, null, null, null, null, null, null,
                        rodamientos.id()))), usuario);

        // La web reenvía lo que le dio la API: con lista, repuestos trae los de la lista (QA 2026-12-17: era un 400).
        ElementoDeConjuntoResponse visto = rodamientosDe(bomba);
        List<ConjuntoElementosRequest.RepuestoItem> comoLosVio = visto.repuestos().stream()
                .map(r -> new ConjuntoElementosRequest.RepuestoItem(r.id(), r.nombre(), r.unidad(), r.vidaUtilMeses(), r.vidaUtilHoras()))
                .toList();
        catalogAdminUseCase.guardarElementosConjunto(bomba.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(visto.id(), visto.nombre(), true, comoLosVio, null, null, List.of(), null, false,
                        rodamientos.id()))), usuario);
        assertTrue(rodamientosDe(bomba).pideDetalle(), "se guardó el cambio");
        assertEquals(List.of("6311-ZZ", "6313 2RS"), rodamientosDe(bomba).repuestos().stream().map(RepuestoResponse::nombre).toList());

        // Al pasar a piezas propias con lo que se veía de la lista: quedan esas piezas, copiadas como propias.
        catalogAdminUseCase.guardarElementosConjunto(bomba.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(visto.id(), visto.nombre(), true, comoLosVio, null, null, List.of(), null, false,
                        0L))), usuario);
        ElementoDeConjuntoResponse propio = rodamientosDe(bomba);
        assertNull(propio.listaRepuestosId());
        assertEquals(List.of("6311-ZZ", "6313 2RS"), propio.repuestos().stream().map(RepuestoResponse::nombre).toList());
        assertTrue(propio.repuestos().stream().noneMatch(r -> visto.repuestos().stream().anyMatch(v -> v.id().equals(r.id()))),
                "son copias propias; la lista queda igual");
        assertEquals(2, listasUseCase.listar("ELECTROMECANICO", false).get(0).repuestos().size());
    }

    @Test
    void cadaElementoConLaListaOfreceSusRepuestos() {
        ElementoDeConjuntoResponse enBomba = rodamientosDe(bomba);
        assertEquals(List.of("6311-ZZ", "6313 2RS"), enBomba.repuestos().stream().map(RepuestoResponse::nombre).toList());
        assertEquals(rodamientos.id(), enBomba.listaRepuestosId());
        assertEquals("Rodamientos de bombas", enBomba.listaRepuestosNombre());
        assertEquals(enBomba.repuestos(), rodamientosDe(reductor).repuestos());
        assertEquals(List.of("Bomba › Rodamientos", "Reductor › Rodamientos"),
                listasUseCase.listar("ELECTROMECANICO", false).get(0).usadaEn());
    }

    @Test
    void unRepuestoDeLaListaSirveEnCualquierElementoQueLaUse() {
        Long r6311 = rodamientosDe(bomba).repuestos().get(0).id();
        EjecucionResponse v = cambio(reductor, r6311, null);
        assertEquals(r6311, v.repuestos().get(0).repuestoId());
        assertEquals(LocalDate.of(2027, 3, 22), v.repuestos().get(0).proximoCambioFecha());
    }

    @Test
    void elOtroCaeEnLaListaYLaMismaReferenciaEscritaDistintoEsLaMisma() {
        EjecucionResponse v = cambio(bomba, null, "6311 zz");
        assertEquals(rodamientosDe(bomba).repuestos().get(0).id(), v.repuestos().get(0).repuestoId(),
                "«6311 zz» es «6311-ZZ»");

        EjecucionResponse nuevo = cambio(bomba, null, "6315-C3");
        RepuestoResponse provisional = rodamientosDe(reductor).repuestos().stream()
                .filter(r -> r.nombre().equals("6315-C3")).findFirst().orElseThrow();
        assertTrue(provisional.provisional(), "Queda «Por revisar», y en la lista: el reductor también lo ve");
        assertEquals(provisional.id(), nuevo.repuestos().get(0).repuestoId());
        assertEquals(provisional.id(), cambio(reductor, null, "6315 C3").repuestos().get(0).repuestoId());
    }

    @Test
    void seUneDentroDeLaListaPeroNoConUnRepuestoDeOtroDueno() {
        cambio(bomba, null, "6311 ZZ C3");
        Long provisional = rodamientosDe(bomba).repuestos().stream()
                .filter(RepuestoResponse::provisional).findFirst().orElseThrow().id();
        Long r6311 = rodamientosDe(bomba).repuestos().get(0).id();
        assertEquals(r6311, equiposUseCase.unirRepuesto(provisional, r6311, usuario).id());

        ItemCatalogoResponse motor = catalogAdminUseCase.crearConjunto(new ItemCatalogoRequest("Motor", "ELECTROMECANICO", null), usuario);
        catalogAdminUseCase.guardarElementosConjunto(motor.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(null, "Rodamientos", false, List.of(
                        new ConjuntoElementosRequest.RepuestoItem(null, "6205", null, null, null))))), usuario);
        Long propio = rodamientosDe(motor).repuestos().get(0).id();
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> equiposUseCase.unirRepuesto(propio, r6311, usuario));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
    }

    @Test
    void cambiarLaVidaUtilDeLaListaRecalculaLoYaRegistrado() {
        Long r6311 = rodamientosDe(bomba).repuestos().get(0).id();
        EjecucionResponse v = cambio(bomba, r6311, null);
        listasUseCase.actualizar(rodamientos.id(), new ListaRepuestosRequest("ELECTROMECANICO", "Rodamientos de bombas",
                List.of(new ConjuntoElementosRequest.RepuestoItem(r6311, "6311-ZZ", null, 6, null),
                        new ConjuntoElementosRequest.RepuestoItem(null, "6313 2RS", null, 12, null))), usuario);
        assertEquals(LocalDate.of(2026, 9, 22), ejecucionUseCase.obtenerEjecucion(v.id()).repuestos().get(0).proximoCambioFecha());
    }

    @Test
    void noSeQuitaUnaListaQueUsanYNoSeRepiteElNombre() {
        ResponseStatusException enUso = assertThrows(ResponseStatusException.class,
                () -> listasUseCase.cambiarEstado(rodamientos.id(), false, usuario));
        assertEquals(HttpStatus.CONFLICT, enUso.getStatusCode());
        ResponseStatusException repetida = assertThrows(ResponseStatusException.class,
                () -> listasUseCase.crear(new ListaRepuestosRequest("ELECTROMECANICO", "rodamientos  de BOMBAS", null), usuario));
        assertEquals(HttpStatus.CONFLICT, repetida.getStatusCode());

        // Al dejar de usarla (0) ya se puede quitar.
        for (ItemCatalogoResponse c : List.of(bomba, reductor)) {
            catalogAdminUseCase.guardarElementosConjunto(c.id(), new ConjuntoElementosRequest(List.of(
                    new ConjuntoElementosRequest.Item(rodamientosDe(c).id(), null, false, null, null, null, null, null,
                            null, 0L))), usuario);
        }
        assertEquals(false, listasUseCase.cambiarEstado(rodamientos.id(), false, usuario).activa());
    }
}
