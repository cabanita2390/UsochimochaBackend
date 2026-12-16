package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionEditRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionResponse;
import com.app.usochicamochabackend.substation.application.dto.ElementoDeConjuntoResponse;
import com.app.usochicamochabackend.substation.application.dto.ElementoMarcadoRequest;
import com.app.usochicamochabackend.substation.application.dto.ElementoMarcadoResponse;
import com.app.usochicamochabackend.substation.application.dto.ElementoOtroRequest;
import com.app.usochicamochabackend.substation.application.dto.EquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.EquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoRequest;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoResponse;
import com.app.usochicamochabackend.substation.application.dto.LecturaHorasRequest;
import com.app.usochicamochabackend.substation.application.dto.RepuestoVisitaRequest;
import com.app.usochicamochabackend.substation.application.dto.RepuestoVisitaResponse;
import com.app.usochicamochabackend.substation.application.dto.SubsistemaRequest;
import com.app.usochicamochabackend.substation.application.port.SubstationCatalogAdminUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationEjecucionUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationEquiposUseCase;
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
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El par motor-bomba (V61, D24/D25): el móvil marca la línea y el servidor reparte cada elemento al motor, a la bomba o
 * a los dos según su destino; si a la línea le falta uno, va al que haya; la bomba lleva las horas de su motor.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SubstationParMotorBombaIntegrationTest {

    @MockitoBean
    private com.app.usochicamochabackend.substation.application.port.SubstationEventosPort eventos;

    @Autowired private SubstationEjecucionUseCase ejecucionUseCase;
    @Autowired private SubstationCatalogAdminUseCase catalogAdminUseCase;
    @Autowired private SubstationEquiposUseCase equiposUseCase;
    @Autowired private com.app.usochicamochabackend.substation.application.port.SubstationHojaVidaUseCase hojaVidaUseCase;
    @Autowired private jakarta.persistence.EntityManager entityManager;
    @Autowired private UserRepositoryJpa userRepositoryJpa;
    @Autowired private DisciplinaRepository disciplinaRepository;
    @Autowired private EstacionRepository estacionRepository;
    @Autowired private ActividadRepository actividadRepository;

    private UserPrincipal usuario;
    private EstacionEntity ayalas;
    private ActividadEntity inspeccion;
    private ItemCatalogoResponse par;
    private Long linea1;
    private Long linea2;
    private EquipoResponse motor1;
    private EquipoResponse bomba1;
    private EquipoResponse motor2;
    private ElementoDeConjuntoResponse alineacion; // a los dos
    private ElementoDeConjuntoResponse rodamientosMotor;
    private ElementoDeConjuntoResponse sello;      // de la bomba, con repuesto por horas

    @BeforeEach
    void setUp() {
        UserEntity user = userRepositoryJpa.save(UserEntity.builder()
                .username("admin.par").fullName("Administrador").email("par@example.com")
                .role("ADMIN").password("x").status(true).build());
        usuario = new UserPrincipal(user.getId(), user.getUsername());

        disciplinaRepository.save(DisciplinaEntity.builder().capturaMovil(true).codigo("ELECTROMECANICO").nombre("Electromecánico")
                .conjuntos(DisciplinaEntity.CONJUNTOS_OBLIGATORIO).usaElementos(true).usaEquipos(true)
                .usaRepuestos(true).usaEstado(true).build());
        ayalas = estacionRepository.save(EstacionEntity.builder()
                .nombre("Ayalas").tipo("BOMBEO").frecuenciaBase("TRIMESTRAL").status(true).build());
        inspeccion = actividadRepository.save(ActividadEntity.builder().capturaMovilHabilitada(true).nombre("Inspección motor-bomba")
                .disciplina(disciplinaRepository.findByCodigo("ELECTROMECANICO").orElseThrow())
                .capturaMovilHabilitada(true).status(true).build());

        par = catalogAdminUseCase.crearConjunto(new ItemCatalogoRequest("Motor-Bomba", "ELECTROMECANICO", "MOTOR",
                false, true, null, true), usuario);
        catalogAdminUseCase.guardarElementosConjunto(par.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(null, "Alineación", false, null, null, null, null, null, null),
                new ConjuntoElementosRequest.Item(null, "Rodamientos del motor", false, null, null, null, null, "MOTOR", null),
                new ConjuntoElementosRequest.Item(null, "Sello mecánico", false, List.of(
                        new ConjuntoElementosRequest.RepuestoItem(null, "Sello 1,5 pulgadas", "unidad", null, 2000)),
                        null, null, null, "BOMBA", true))), usuario);
        alineacion = elemento("Alineación");
        rodamientosMotor = elemento("Rodamientos del motor");
        sello = elemento("Sello mecánico");

        linea1 = equiposUseCase.crearSubsistema(new SubsistemaRequest(ayalas.getId(), "Línea 1", null), usuario).id();
        linea2 = equiposUseCase.crearSubsistema(new SubsistemaRequest(ayalas.getId(), "Línea 2", null), usuario).id();
        motor1 = equipo("Motor 1", linea1, "MOTOR");
        bomba1 = equipo("Bomba 1", linea1, "BOMBA");
        motor2 = equipo("Motor 2", linea2, "MOTOR"); // la línea 2 no tiene bomba cargada
    }

    private ElementoDeConjuntoResponse elemento(String nombre) {
        return catalogAdminUseCase.listarConjuntos("ELECTROMECANICO", false).stream()
                .filter(c -> c.id().equals(par.id())).findFirst().orElseThrow()
                .elementos().stream().filter(e -> e.nombre().equals(nombre)).findFirst().orElseThrow();
    }

    private EquipoResponse equipo(String nombre, Long linea, String rol) {
        return equiposUseCase.crearEquipo(new EquipoRequest(ayalas.getId(), par.id(), nombre, null, null, null, null,
                null, null, null, null, null, null, null, List.of(), linea, rol), usuario);
    }

    private EjecucionRequest visita(List<ElementoMarcadoRequest> marcas, List<ElementoOtroRequest> otros,
            List<RepuestoVisitaRequest> repuestos, List<LecturaHorasRequest> lecturas) {
        return visitaEl(LocalDate.of(2026, 3, 22), marcas, otros, repuestos, lecturas);
    }

    private EjecucionRequest visitaEl(LocalDate fecha, List<ElementoMarcadoRequest> marcas) {
        return visitaEl(fecha, marcas, null, null, null);
    }

    private EjecucionRequest visitaEl(LocalDate fecha, List<ElementoMarcadoRequest> marcas, List<ElementoOtroRequest> otros,
            List<RepuestoVisitaRequest> repuestos, List<LecturaHorasRequest> lecturas) {
        return new EjecucionRequest(fecha, fecha.getMonthValue(), 4, ayalas.getId(), "ELECTROMECANICO", "PREVENTIVO", "MANTENIMIENTO",
                inspeccion.getId(), null, null, "CONFORME", "Mantenimiento de la línea", null, UUID.randomUUID(), null,
                List.of(par.id()), null, null, null, marcas, otros, repuestos, lecturas, null, null, null);
    }

    private ElementoMarcadoRequest enLinea(ElementoDeConjuntoResponse e, Long linea, String estado) {
        return new ElementoMarcadoRequest(par.id(), e.id(), null, null, null, null, null, null, estado, linea);
    }

    /** Equipo → elementos marcados en él. */
    private static Map<String, List<String>> porEquipo(EjecucionResponse v) {
        return v.elementos().stream().collect(Collectors.groupingBy(ElementoMarcadoResponse::equipoNombre,
                java.util.TreeMap::new, Collectors.mapping(ElementoMarcadoResponse::nombre,
                        Collectors.collectingAndThen(Collectors.toList(), l -> l.stream().sorted().toList()))));
    }

    @Test
    void laMarcaDeLaLineaSeRepartePorElDestinoDeCadaElemento() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(
                enLinea(alineacion, linea1, "BUENO"), enLinea(rodamientosMotor, linea1, "REGULAR"),
                enLinea(sello, linea1, "MALO")), null, null, null), usuario);

        assertEquals(Map.of(
                "Bomba 1", List.of("Alineación", "Sello mecánico"),
                "Motor 1", List.of("Alineación", "Rodamientos del motor")), porEquipo(v));
        // Lo de la marca va a cada fila.
        assertTrue(v.elementos().stream().filter(m -> m.nombre().equals("Alineación"))
                .allMatch(m -> "BUENO".equals(m.estado())));
        assertEquals("MALO", v.elementos().stream().filter(m -> m.nombre().equals("Sello mecánico"))
                .findFirst().orElseThrow().estado());
    }

    @Test
    void conElEquipoElegidoYSinLineaSeTomaLaLineaDeEseEquipo() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(
                new ElementoMarcadoRequest(par.id(), alineacion.id(), null, bomba1.id())), null, null, null), usuario);
        assertEquals(Map.of("Bomba 1", List.of("Alineación"), "Motor 1", List.of("Alineación")), porEquipo(v));
    }

    @Test
    void siALaLineaLeFaltaUnoTodoVaAlQueHay() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(
                enLinea(alineacion, linea2, null), enLinea(sello, linea2, null)), null, null, null), usuario);
        assertEquals(Map.of("Motor 2", List.of("Alineación", "Sello mecánico")), porEquipo(v));
    }

    @Test
    void elOtroElementoDeUnParLlevaElDestinoElegido() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(), List.of(
                new ElementoOtroRequest(par.id(), "Impulsor", null, null, "BOMBA", linea1),
                new ElementoOtroRequest(par.id(), "Base metálica", null, null, null, linea1)), null, null), usuario);

        assertEquals(Map.of("Bomba 1", List.of("Base metálica", "Impulsor"), "Motor 1", List.of("Base metálica")),
                porEquipo(v));
        assertEquals("BOMBA", elemento("Impulsor").destino());
        assertEquals("AMBOS", elemento("Base metálica").destino(), "Sin destino (APK viejo): los dos");
    }

    @Test
    void laBombaLlevaLasHorasDeSuMotor() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(enLinea(sello, linea1, null)), null,
                List.of(new RepuestoVisitaRequest(null, par.id(), sello.id(), sello.repuestos().get(0).id(), null, null,
                        BigDecimal.ONE, linea1)),
                List.of(new LecturaHorasRequest(bomba1.id(), 1500))), usuario);

        assertEquals(motor1.id(), v.lecturasHoras().get(0).equipoId(), "La lectura de la bomba queda en el motor");
        RepuestoVisitaResponse r = v.repuestos().get(0);
        assertEquals(bomba1.id(), r.equipoId(), "El sello es de la bomba");
        assertEquals(3500, r.proximoCambioHoras(), "1500 h del motor + 2000 h del sello");

        EquipoResponse bomba = equiposUseCase.equiposParaConfiguracion(ayalas.getId()).stream()
                .filter(e -> e.id().equals(bomba1.id())).findFirst().orElseThrow();
        assertEquals(1500, bomba.ultimaLecturaHoras());
        assertEquals("BOMBA", bomba.rolPar());
    }

    @Test
    void alEditarFilaPorFilaNoSeVuelveARepartir() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(enLinea(alineacion, linea1, null)),
                null, null, null), usuario);
        EjecucionResponse editada = ejecucionUseCase.editarEjecucion(v.id(), new EjecucionEditRequest(v.fecha(),
                v.mesEjecucion(), v.semanaEjecucion(), v.tipoMantenimiento(), v.tipoActividad(), v.actividadId(),
                v.motivoNoCatalogado(), v.resultado(), v.observaciones(), v.descripcionLibre(),
                "La alineación fue solo de la bomba", null, null, null, null,
                List.of(new ElementoMarcadoRequest(par.id(), alineacion.id(), null, bomba1.id())), null), usuario);
        assertEquals(Map.of("Bomba 1", List.of("Alineación")), porEquipo(editada));
    }

    @Test
    void elPapelEnElParNecesitaLineaYUnoDeCadaPorLinea() {
        ResponseStatusException sinLinea = assertThrows(ResponseStatusException.class,
                () -> equipo("Motor suelto", null, "MOTOR"));
        assertEquals(HttpStatus.BAD_REQUEST, sinLinea.getStatusCode());
        ResponseStatusException otroMotor = assertThrows(ResponseStatusException.class,
                () -> equipo("Motor 1B", linea1, "MOTOR"));
        assertEquals(HttpStatus.CONFLICT, otroMotor.getStatusCode());
        assertTrue(par.variosEquipos(), "Un par siempre tiene varios por estación");
        assertTrue(par.esPar());
    }

    @Test
    void laHojaDeVidaDiceComoQuedoCadaElemento() {
        ejecucionUseCase.registrarEjecucion(visita(List.of(
                enLinea(alineacion, linea1, "BUENO"), enLinea(sello, linea1, "MALO")), null, null, null), usuario);
        entityManager.flush();
        entityManager.clear();

        var visitas = hojaVidaUseCase.visitasDeEquipo(bomba1.id(), "ELECTROMECANICO", 2026, false, false,
                org.springframework.data.domain.PageRequest.of(0, 10)).getContent();
        assertEquals(1, visitas.size());
        assertTrue(visitas.get(0).elementos().contains("Sello mecánico · Malo"), visitas.get(0).elementos());
        assertTrue(visitas.get(0).elementos().contains("Alineación · Bueno"), visitas.get(0).elementos());

        var selloEnLaBomba = hojaVidaUseCase.hojaVidaEquipo(bomba1.id(), "ELECTROMECANICO", 2026).elementos().stream()
                .filter(e -> e.nombre().equals("Sello mecánico")).findFirst().orElseThrow();
        assertEquals("Estado: Malo", selloEnLaBomba.historia().get(0).nota());
        assertEquals("MALO", selloEnLaBomba.estado());
    }

    @Test
    void elEstadoDelElementoEsElDeLaUltimaVisitaQueLoDijo() {
        ejecucionUseCase.registrarEjecucion(visita(List.of(enLinea(sello, linea1, "MALO")), null, null, null), usuario);
        ejecucionUseCase.registrarEjecucion(visitaEl(LocalDate.of(2026, 5, 10), List.of(enLinea(sello, linea1, "BUENO"))), usuario);
        // Una visita más nueva sin estado (un celular sin actualizar) no lo borra.
        ejecucionUseCase.registrarEjecucion(visitaEl(LocalDate.of(2026, 6, 2), List.of(enLinea(sello, linea1, null))), usuario);
        entityManager.flush();
        entityManager.clear();

        var elementos = hojaVidaUseCase.hojaVidaEquipo(bomba1.id(), "ELECTROMECANICO", 2026).elementos();
        assertEquals("BUENO", elementos.stream().filter(e -> e.nombre().equals("Sello mecánico")).findFirst().orElseThrow().estado());
        assertNull(elementos.stream().filter(e -> e.nombre().equals("Alineación")).findFirst().orElseThrow().estado(),
                "Nunca se marcó: sin estado");
    }
}
