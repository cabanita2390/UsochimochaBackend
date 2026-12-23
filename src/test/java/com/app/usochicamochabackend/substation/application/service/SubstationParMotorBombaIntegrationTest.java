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
import com.app.usochicamochabackend.common.excel.LibroExcel;
import com.app.usochicamochabackend.common.excel.reporte.PeticionReporte;
import com.app.usochicamochabackend.common.excel.Periodo;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.io.ByteArrayInputStream;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    @Autowired private com.app.usochicamochabackend.substation.application.port.SubstationTiposEquipoUseCase tiposUseCase;
    @Autowired private com.app.usochicamochabackend.substation.application.port.SubstationHojaVidaUseCase hojaVidaUseCase;
    @Autowired private jakarta.persistence.EntityManager entityManager;
    @Autowired private UserRepositoryJpa userRepositoryJpa;
    @Autowired private DisciplinaRepository disciplinaRepository;
    @Autowired private EstacionRepository estacionRepository;
    @Autowired private ActividadRepository actividadRepository;
    @Autowired private ExportacionHojaVidaService exportacion;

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
        assertEquals("MALO", selloEnLaBomba.historia().get(0).estado());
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

    // ---------------------------------------------------------------------
    // V68: estado en todos los elementos, válvulas en la línea, alineación fuera de tolerancia
    // ---------------------------------------------------------------------

    private ElementoMarcadoRequest conIntervenido(ElementoDeConjuntoResponse e, Long linea, String estado, Boolean intervenido) {
        return new ElementoMarcadoRequest(par.id(), e.id(), null, null, null, null, null, null, estado, linea, intervenido);
    }

    private EjecucionEditRequest edicion(EjecucionResponse v, List<ElementoMarcadoRequest> marcas) {
        return new EjecucionEditRequest(v.fecha(), v.mesEjecucion(), v.semanaEjecucion(), v.tipoMantenimiento(),
                v.tipoActividad(), v.actividadId(), v.motivoNoCatalogado(), v.resultado(), v.observaciones(),
                v.descripcionLibre(), "Corrección del estado", null, null, null, null, marcas, null);
    }

    @Test
    void unElementoSoloCalificadoGuardaSuEstadoPeroNoCuentaComoTrabajo() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(
                conIntervenido(sello, linea1, "BUENO", true), conIntervenido(alineacion, linea1, "REGULAR", false),
                conIntervenido(rodamientosMotor, linea1, "MALO", false)), null, null, null), usuario);
        assertEquals(Map.of("Sello mecánico", true, "Rodamientos del motor", false, "Alineación", false),
                v.elementos().stream().collect(Collectors.toMap(ElementoMarcadoResponse::nombre,
                        ElementoMarcadoResponse::intervenido, (a, b) -> a)));
        entityManager.flush();
        entityManager.clear();

        var rodamientos = hojaVidaUseCase.hojaVidaEquipo(motor1.id(), "ELECTROMECANICO", 2026).elementos().stream()
                .filter(e -> e.nombre().equals("Rodamientos del motor")).findFirst().orElseThrow();
        assertEquals("MALO", rodamientos.estado());
        assertEquals(0, rodamientos.vecesAnio(), "nadie trabajó en él");
        assertNull(rodamientos.ultimaVez());
        assertEquals("MALO", rodamientos.historia().get(0).estado());
        assertEquals(false, rodamientos.historia().get(0).intervenido());
        assertTrue(hojaVidaUseCase.visitasDeEquipo(motor1.id(), "ELECTROMECANICO", 2026, false, false,
                org.springframework.data.domain.PageRequest.of(0, 10)).getContent().get(0).elementos()
                .contains("Rodamientos del motor · Malo (solo revisado)"));
    }

    @Test
    void desdeElMovilFaltarUnoNoRechazaPeroAlEditarSi() {
        // El catálogo del teléfono puede ser más viejo: se guarda igual.
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(
                conIntervenido(sello, linea1, "BUENO", true), conIntervenido(alineacion, linea1, "BUENO", false)),
                null, null, null), usuario);
        // En un grupo que ya tenía se exige lo que ya estaba calificado, no lo que nunca se calificó.
        EjecucionResponse editada = ejecucionUseCase.editarEjecucion(v.id(), edicion(v, List.of(
                conIntervenido(sello, linea1, "MALO", true), conIntervenido(alineacion, linea1, "BUENO", false))), usuario);
        var falta = assertThrows(com.app.usochicamochabackend.exception.BadRequestException.class,
                () -> ejecucionUseCase.editarEjecucion(v.id(), edicion(editada, List.of(
                        conIntervenido(sello, linea1, "MALO", true))), usuario));
        assertTrue(falta.getMessage().contains("Motor-Bomba › Alineación"), falta.getMessage());
        assertTrue(!falta.getMessage().contains("Rodamientos"), falta.getMessage());
        // Una línea que se agrega al editar va completa.
        var otraLinea = assertThrows(com.app.usochicamochabackend.exception.BadRequestException.class,
                () -> ejecucionUseCase.editarEjecucion(v.id(), edicion(editada, List.of(
                        conIntervenido(sello, linea1, "MALO", true), conIntervenido(alineacion, linea1, "BUENO", false),
                        conIntervenido(alineacion, linea2, "BUENO", true))), usuario));
        assertTrue(otraLinea.getMessage().contains("Rodamientos del motor"), otraLinea.getMessage());
    }

    @Test
    void unClienteQueNoDiceSiSeIntervinoConservaLoGuardado() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(
                conIntervenido(sello, linea1, "BUENO", true), conIntervenido(alineacion, linea1, "BUENO", false),
                conIntervenido(rodamientosMotor, linea1, null, false)), null, null, null), usuario);
        assertTrue(v.elementos().stream().noneMatch(m -> m.nombre().equals("Rodamientos del motor")),
                "ni intervenido ni calificado: no hay nada que guardar");
        EjecucionResponse igual = ejecucionUseCase.editarEjecucion(v.id(), edicion(v, List.of(
                enLinea(sello, linea1, "REGULAR"), enLinea(alineacion, linea1, "BUENO"))), usuario);
        assertTrue(igual.elementos().stream().filter(m -> m.nombre().equals("Alineación")).noneMatch(ElementoMarcadoResponse::intervenido));
        EjecucionResponse trabajado = ejecucionUseCase.editarEjecucion(v.id(), edicion(igual, List.of(
                enLinea(sello, linea1, "BUENO"), conIntervenido(alineacion, linea1, "BUENO", true))), usuario);
        assertTrue(trabajado.elementos().stream().allMatch(ElementoMarcadoResponse::intervenido));
    }

    @Test
    void unaLineaLlevaVariasValvulasYNoSonDelPar() {
        // En el conjunto por par no va una válvula (2026-12-23): el celular no la muestra ahí.
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> equipo("Válvula en el par", linea1, "VALVULA")).getStatusCode());
        ItemCatalogoResponse valvulas = catalogAdminUseCase.crearConjunto(new ItemCatalogoRequest("Válvulas",
                "ELECTROMECANICO", null, true, false, null), usuario);
        EquipoResponse control = valvula(valvulas, "Válvula de control 1", linea1);
        valvula(valvulas, "Mariposa 1", linea1);
        assertEquals("VALVULA", control.rolPar());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> valvula(valvulas, "Válvula suelta", null)).getStatusCode());
        // La marca de la línea sigue yendo solo al motor y a la bomba.
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(enLinea(alineacion, linea1, "BUENO")),
                null, null, null), usuario);
        assertEquals(Map.of("Bomba 1", List.of("Alineación"), "Motor 1", List.of("Alineación")), porEquipo(v));
    }

    @Test
    void enElF18CadaTipoDeValvulaVaEnLaColumnaDeSuLineaYALaMismaAlturaEnTodas() throws Exception {
        // Como el Excel de referencia: Bomba → Motor → Válvula de control → Mariposas, cada tipo alineado entre líneas.
        ItemCatalogoResponse valvulas = catalogAdminUseCase.crearConjunto(new ItemCatalogoRequest("Válvulas",
                "ELECTROMECANICO", null, true, false, null), usuario);
        catalogAdminUseCase.guardarElementosConjunto(valvulas.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(null, "Válvula de control de bomba", false, null, null, null, null, null, null))),
                usuario);
        Long elementoControl = catalogAdminUseCase.listarConjuntos("ELECTROMECANICO", false).stream()
                .filter(c -> c.id().equals(valvulas.id())).findFirst().orElseThrow().elementos().get(0).id();
        EquipoResponse control1 = valvula(valvulas, "Válvula control de bomba 1", linea1);
        valvula(valvulas, "Válvulas mariposa 1", linea1);
        valvula(valvulas, "Válvula control de bomba 2", linea2);
        valvula(valvulas, "Válvulas mariposa 2", linea2);
        // La válvula de control de la línea 1 tiene historial: su ficha es más alta que la de la línea 2.
        for (int dia = 2; dia <= 6; dia++) {
            LocalDate fecha = LocalDate.of(2026, 3, dia);
            ejecucionUseCase.registrarEjecucion(new EjecucionRequest(fecha, 3, 4, ayalas.getId(), "ELECTROMECANICO",
                    "PREVENTIVO", "MANTENIMIENTO", inspeccion.getId(), null, null, "CONFORME", "Revisión de la válvula", null,
                    UUID.randomUUID(), null, List.of(valvulas.id()), null, null, null,
                    List.of(new ElementoMarcadoRequest(valvulas.id(), elementoControl, null, control1.id(), null, null, null,
                            null, "BUENO", null)), null, null, null, null, null, null), usuario);
        }

        PeticionReporte p = new PeticionReporte(null, Map.of("estacionId", ayalas.getId().toString(),
                "disciplina", "ELECTROMECANICO", "anio", "2026"), null, "supervisor");
        byte[] f18;
        try (LibroExcel libro = new LibroExcel("Hoja de vida F18", "supervisor", Periodo.todo())) {
            exportacion.llenarF18(libro, p);
            f18 = libro.bytes();
        }
        Map<String, int[]> donde = new java.util.HashMap<>();
        boolean otros = false;
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(f18))) {
            for (Row fila : wb.getSheet("AYALAS")) {
                for (Cell c : fila) {
                    String v = c.getCellType() == CellType.STRING ? c.getStringCellValue() : "";
                    otros |= v.contains("OTROS EQUIPOS");
                    if (v.startsWith("Nombre Máquina:")) {
                        donde.put(v.substring("Nombre Máquina:".length()).trim(), new int[]{c.getRowIndex(), c.getColumnIndex()});
                    }
                }
            }
        }
        assertFalse(otros, "las válvulas de una línea no van a «OTROS EQUIPOS»");
        int[] motor1 = donde.get("MOTOR 1"), motor2 = donde.get("MOTOR 2");
        int[] c1 = donde.get("VÁLVULA CONTROL DE BOMBA 1"), c2 = donde.get("VÁLVULA CONTROL DE BOMBA 2");
        int[] m1 = donde.get("VÁLVULAS MARIPOSA 1"), m2 = donde.get("VÁLVULAS MARIPOSA 2");
        // Cada válvula en la columna de su línea.
        assertEquals(motor1[1], c1[1]);
        assertEquals(motor1[1], m1[1]);
        assertEquals(motor2[1], c2[1]);
        assertEquals(motor2[1], m2[1]);
        assertTrue(motor2[1] > motor1[1]);
        // Cada tipo a la misma altura en todas las líneas, aunque la ficha de control de la línea 1 sea más alta.
        assertEquals(c1[0], c2[0], "las válvulas de control empiezan en la misma fila");
        assertEquals(m1[0], m2[0], "las mariposas empiezan en la misma fila");
        assertTrue(motor1[0] < c1[0] && c1[0] < m1[0], "debajo del motor, la de control y después la mariposa");
    }

    private EquipoResponse valvula(ItemCatalogoResponse conjunto, String nombre, Long linea) {
        return equiposUseCase.crearEquipo(new EquipoRequest(ayalas.getId(), conjunto.id(), nombre, null, null, null, null,
                null, null, null, null, null, null, null, List.of(), linea, "VALVULA"), usuario);
    }

    @Test
    void laUltimaAlineacionFueraDeToleranciaPideAtencionHastaQueSeCorrige() {
        catalogAdminUseCase.guardarElementosConjunto(par.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(alineacion.id(), null, false, null, null, null, List.of(
                        new ConjuntoElementosRequest.MedidaItem(null, "Resultado", "OPCION", null, null, null, null,
                                List.of("Dentro de tolerancia", "Fuera de tolerancia"), null)), null, null),
                new ConjuntoElementosRequest.Item(sello.id(), null, false, null, null, null, null, "BOMBA", true))), usuario);
        Long resultado = elemento("Alineación").medidas().get(0).id();
        alinear(LocalDate.of(2026, 3, 22), resultado, "Fuera de tolerancia");
        var bomba = hojaVidaUseCase.hojaVidaEquipo(bomba1.id(), "ELECTROMECANICO", 2026);
        assertEquals("ALINEACION_FUERA", bomba.estado());
        assertEquals(List.of("«Alineación» quedó fuera de tolerancia el 22/03/2026."), bomba.atencion());
        assertEquals(2, hojaVidaUseCase.resumenEstaciones("ELECTROMECANICO", 2026).get(0).necesitanAtencion(), "motor y bomba");

        alinear(LocalDate.of(2026, 4, 2), resultado, "Dentro de tolerancia");
        assertEquals("SIN_NOVEDAD", hojaVidaUseCase.hojaVidaEquipo(bomba1.id(), "ELECTROMECANICO", 2026).estado());
    }

    private void alinear(LocalDate fecha, Long medida, String valor) {
        ejecucionUseCase.registrarEjecucion(visitaEl(fecha, List.of(new ElementoMarcadoRequest(par.id(), alineacion.id(),
                null, null, null, null, null,
                List.of(new com.app.usochicamochabackend.substation.application.dto.MedidaValorRequest(medida, valor)),
                "BUENO", linea1, true))), usuario);
        entityManager.flush();
        entityManager.clear();
    }

    // ---------------------------------------------------------------------
    // «¿En qué trabajaste?»: motor, bomba o los dos
    // ---------------------------------------------------------------------

    private ElementoMarcadoRequest enParte(ElementoDeConjuntoResponse e, String estado, boolean intervenido, String parte) {
        return new ElementoMarcadoRequest(par.id(), e.id(), null, null, null, null, null, null, estado, linea1, intervenido, parte);
    }

    @Test
    void conSoloLaBombaNadaQuedaEnElMotor() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(
                enParte(alineacion, "BUENO", true, "BOMBA"), enParte(sello, "REGULAR", false, "BOMBA")),
                List.of(new ElementoOtroRequest(par.id(), "Impulsor", null, "BUENO", "BOMBA", linea1, "BOMBA")),
                null, List.of(new LecturaHorasRequest(motor1.id(), 1500))), usuario);
        assertEquals(Map.of("Bomba 1", List.of("Alineación", "Impulsor", "Sello mecánico")), porEquipo(v));
        assertEquals(motor1.id(), v.lecturasHoras().get(0).equipoId(), "las horas siguen siendo del motor");
    }

    @Test
    void lasHorasDeUnaVisitaDeSoloLaBombaNoSonUnaVisitaDelMotor() {
        ejecucionUseCase.registrarEjecucion(visita(List.of(enParte(sello, "BUENO", true, "BOMBA")), null,
                List.of(new RepuestoVisitaRequest(bomba1.id(), par.id(), alineacion.id(), null, null, "Laina", BigDecimal.ONE, linea1)),
                List.of(new LecturaHorasRequest(motor1.id(), 1500))), usuario);
        entityManager.flush();
        entityManager.clear();
        var pagina = org.springframework.data.domain.PageRequest.of(0, 10);
        assertEquals(0, hojaVidaUseCase.visitasDeEquipo(motor1.id(), "ELECTROMECANICO", 2026, false, false, pagina).getTotalElements());
        assertEquals(1, hojaVidaUseCase.visitasDeEquipo(bomba1.id(), "ELECTROMECANICO", 2026, false, false, pagina).getTotalElements());
        assertEquals(1500, equiposUseCase.equiposParaConfiguracion(ayalas.getId()).stream()
                .filter(e -> e.id().equals(motor1.id())).findFirst().orElseThrow().ultimaLecturaHoras());
    }

    @Test
    void elMotorSoloCalificadoEnUnaVisitaDeSoloLaBombaNoTieneEsaVisita() {
        // Revisión 2026-12-21: con V68 el motor se califica aunque solo se trabaje la bomba; eso no es una visita suya.
        ejecucionUseCase.registrarEjecucion(visita(List.of(
                enParte(sello, "BUENO", true, "BOMBA"), enParte(rodamientosMotor, "BUENO", false, "BOMBA")), null, null,
                List.of(new LecturaHorasRequest(motor1.id(), 1500))), usuario);
        entityManager.flush();
        entityManager.clear();
        var pagina = org.springframework.data.domain.PageRequest.of(0, 10);
        // En su historial sale como «solo revisado», pero no es una visita suya en las cifras.
        assertTrue(hojaVidaUseCase.visitasDeEquipo(motor1.id(), "ELECTROMECANICO", 2026, false, false, pagina).getContent()
                .get(0).elementos().contains("(solo revisado)"));
        assertEquals(1, hojaVidaUseCase.visitasDeEquipo(bomba1.id(), "ELECTROMECANICO", 2026, false, false, pagina).getTotalElements());
        var filas = hojaVidaUseCase.hojaVidaEstacion(ayalas.getId(), "ELECTROMECANICO", 2026).equipos();
        var delMotor = filas.stream().filter(f -> f.equipoId().equals(motor1.id())).findFirst().orElseThrow();
        assertEquals(0, delMotor.visitasAnio());
        assertEquals(null, delMotor.ultimaVisita());
    }

    @Test
    void elRepuestoDeUnElementoDeLosDosVaAlEquipoElegido() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(enParte(alineacion, "BUENO", true, null)), null,
                List.of(new RepuestoVisitaRequest(bomba1.id(), par.id(), alineacion.id(), null, null, "Laina", BigDecimal.ONE, linea1)),
                null), usuario);
        assertEquals(Map.of("Bomba 1", List.of("Alineación"), "Motor 1", List.of("Alineación")), porEquipo(v),
                "sin decir la parte (móvil anterior): los dos");
        assertEquals(List.of(bomba1.id()), v.repuestos().stream().map(RepuestoVisitaResponse::equipoId).toList());
    }

    @Test
    void conSoloLaBombaElEstadoSePideDeTodosYLoDelMotorQuedaSoloRevisadoEnElMotor() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(
                enParte(sello, "BUENO", true, "BOMBA"), enParte(alineacion, "BUENO", false, "BOMBA"),
                enParte(rodamientosMotor, "REGULAR", false, "BOMBA")), null, null, null), usuario);
        assertEquals(Map.of("Bomba 1", List.of("Alineación", "Sello mecánico"), "Motor 1", List.of("Rodamientos del motor")),
                porEquipo(v));
        assertEquals(false, v.elementos().stream().filter(m -> m.nombre().equals("Rodamientos del motor")).findFirst()
                .orElseThrow().intervenido());

        // QA 2026-12-21: con solo la bomba, lo propio del motor ya no se exige (tampoco al editar).
        EjecucionResponse sinMotor = ejecucionUseCase.editarEjecucion(v.id(), edicion(v, List.of(
                enParte(sello, "BUENO", true, "BOMBA"), enParte(alineacion, "BUENO", false, "BOMBA"))), usuario);
        assertEquals(Map.of("Bomba 1", List.of("Alineación", "Sello mecánico")), porEquipo(sinMotor));
        // Pero lo compartido sí: falta la alineación. El sello tiene su propio paso: no lleva estado (QA 2026-12-21).
        var falta = assertThrows(com.app.usochicamochabackend.exception.BadRequestException.class,
                () -> ejecucionUseCase.editarEjecucion(v.id(), edicion(sinMotor, List.of(
                        enParte(sello, "BUENO", true, "BOMBA"))), usuario));
        assertTrue(falta.getMessage().contains("Alineación"), falta.getMessage());
        assertTrue(!falta.getMessage().contains("Sello"), falta.getMessage());

        // Eran los dos: lo compartido pasa a estar en el motor y en la bomba.
        EjecucionResponse losDos = ejecucionUseCase.editarEjecucion(v.id(), edicion(sinMotor, List.of(
                enParte(sello, "BUENO", true, "AMBOS"), enParte(alineacion, "BUENO", true, "AMBOS"),
                enParte(rodamientosMotor, "REGULAR", false, "AMBOS"))), usuario);
        assertEquals(Map.of("Bomba 1", List.of("Alineación", "Sello mecánico"),
                "Motor 1", List.of("Alineación", "Rodamientos del motor")), porEquipo(losDos));
    }

    // ---------------------------------------------------------------------
    // 2.ª ronda de QA de usuario nuevo (2026-12-21)
    // ---------------------------------------------------------------------

    @Test
    void enUnaEstacionSinMotorNiBombaLaPrimeraVisitaLosCreaEnUnaLineaNueva() {
        EstacionEntity laPlaya = estacionRepository.save(EstacionEntity.builder()
                .nombre("La Playa").tipo("BOMBEO").frecuenciaBase("TRIMESTRAL").status(true).build());
        LocalDate fecha = LocalDate.of(2026, 3, 22);
        List<ElementoMarcadoRequest> marcas = List.of(
                new ElementoMarcadoRequest(par.id(), alineacion.id(), null, null, null, null, null, null, "BUENO", null, true),
                new ElementoMarcadoRequest(par.id(), sello.id(), null, null, null, null, null, null, "REGULAR", null, true),
                new ElementoMarcadoRequest(par.id(), rodamientosMotor.id(), null, null, null, null, null, null, "BUENO", null, true));
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(new EjecucionRequest(fecha, 3, 4, laPlaya.getId(),
                "ELECTROMECANICO", "PREVENTIVO", "MANTENIMIENTO", inspeccion.getId(), null, null, "CONFORME", "Primera visita",
                null, UUID.randomUUID(), null, List.of(par.id()), null, null, null, marcas, null,
                List.of(new RepuestoVisitaRequest(null, par.id(), sello.id(), null, true, null, BigDecimal.ONE, null)),
                null, null, null, null), usuario);

        assertEquals(Map.of("Bomba · Línea 1", List.of("Alineación", "Sello mecánico"),
                "Motor · Línea 1", List.of("Alineación", "Rodamientos del motor")), porEquipo(v));
        var creados = equiposUseCase.equiposParaConfiguracion(laPlaya.getId());
        assertEquals(2, creados.size());
        assertTrue(creados.stream().allMatch(e -> "PRIMERA_VISITA".equals(e.origen()) && "Línea 1".equals(e.subsistemaNombre())));
        assertEquals("Bomba · Línea 1", v.repuestos().get(0).equipoNombre(), "El repuesto va a la línea creada");

        // La siguiente visita ya los encuentra: no crea otros.
        ejecucionUseCase.registrarEjecucion(new EjecucionRequest(fecha.plusDays(7), 3, 4, laPlaya.getId(),
                "ELECTROMECANICO", "PREVENTIVO", "MANTENIMIENTO", inspeccion.getId(), null, null, "CONFORME", "Segunda",
                null, UUID.randomUUID(), null, List.of(par.id()), null, null, null, marcas, null, null, null, null, null, null), usuario);
        assertEquals(2, equiposUseCase.equiposParaConfiguracion(laPlaya.getId()).size());
    }

    @Test
    void conConformeLasObservacionesPuedenIrVaciasPeroConHallazgoNo() {
        LocalDate fecha = LocalDate.of(2026, 3, 22);
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(new EjecucionRequest(fecha, 3, 4, ayalas.getId(),
                "ELECTROMECANICO", "PREVENTIVO", "MANTENIMIENTO", inspeccion.getId(), null, null, "CONFORME", null,
                null, UUID.randomUUID(), null, List.of(par.id()), null, null, null,
                List.of(enLinea(alineacion, linea1, null)), null, null, null, null, null, null), usuario);
        assertEquals("", v.observaciones());
        assertThrows(com.app.usochicamochabackend.exception.BadRequestException.class,
                () -> ejecucionUseCase.registrarEjecucion(new EjecucionRequest(fecha, 3, 4, ayalas.getId(),
                        "ELECTROMECANICO", "PREVENTIVO", "MANTENIMIENTO", inspeccion.getId(), null, null, "CON_HALLAZGOS", " ",
                        null, UUID.randomUUID(), null, List.of(par.id()), null, null, null,
                        List.of(enLinea(alineacion, linea1, null)), null, null, null, null, null, null), usuario));
    }
    // ---------------------------------------------------------------------
    // 4.ª ronda de QA (2026-12-21)
    // ---------------------------------------------------------------------

    @Test
    void enLaVisitaQueCreaLaLineaConSoloLaBombaElRepuestoYLasHorasVanDondeCorresponde() {
        EstacionEntity laPlaya = estacionRepository.save(EstacionEntity.builder()
                .nombre("La Playa").tipo("BOMBEO").frecuenciaBase("TRIMESTRAL").status(true).build());
        // Como en la base de QA: la estación ya tenía una «Línea 1» vacía.
        equiposUseCase.crearSubsistema(new SubsistemaRequest(laPlaya.getId(), "Línea 1", null), usuario);
        LocalDate fecha = LocalDate.of(2026, 3, 22);
        List<ElementoMarcadoRequest> marcas = List.of(
                new ElementoMarcadoRequest(par.id(), alineacion.id(), null, null, null, null, null, null, "BUENO", null, true, "BOMBA"),
                new ElementoMarcadoRequest(par.id(), sello.id(), null, null, null, null, null, null, "BUENO", null, false, "BOMBA"));
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(new EjecucionRequest(fecha, 3, 4, laPlaya.getId(),
                "ELECTROMECANICO", "PREVENTIVO", "MANTENIMIENTO", inspeccion.getId(), null, null, "CONFORME", "Primera visita",
                null, UUID.randomUUID(), null, List.of(par.id()), null, null, null, marcas, null,
                // El celular no conoce todavía los equipos: ni el repuesto ni las horas traen equipoId.
                List.of(new RepuestoVisitaRequest(null, par.id(), alineacion.id(), null, null, "Laina", BigDecimal.ONE, null)),
                List.of(new LecturaHorasRequest(null, 800, par.id())), null, null, null), usuario);

        assertEquals(Map.of("Bomba · Línea 1", List.of("Alineación", "Sello mecánico")), porEquipo(v));
        assertEquals(List.of("Bomba · Línea 1"), v.repuestos().stream().map(RepuestoVisitaResponse::equipoNombre).toList(),
                "el repuesto va a la bomba, donde se trabajó, no al motor");
        var motor = equiposUseCase.equiposParaConfiguracion(laPlaya.getId()).stream()
                .filter(e -> "MOTOR".equals(e.rolPar())).findFirst().orElseThrow();
        assertEquals(List.of(motor.id()), v.lecturasHoras().stream().map(l -> l.equipoId()).toList(),
                "las horas van al motor nuevo de la línea");
        assertEquals(800, motor.ultimaLecturaHoras());
    }

    @Test
    void elAcoplamientoSeMarcaComoUnaSolaPiezaDelPar() {
        catalogAdminUseCase.guardarElementosConjunto(par.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(alineacion.id(), null, false, null, null, null, null, null, null, null, true),
                new ConjuntoElementosRequest.Item(rodamientosMotor.id(), null, false, null, null, null, null, "MOTOR", null, null, true),
                new ConjuntoElementosRequest.Item(sello.id(), null, false, null, null, null, null, "BOMBA", true))), usuario);
        assertEquals(true, elemento("Alineación").piezaUnica());
        assertEquals(false, elemento("Rodamientos del motor").piezaUnica(), "solo en lo compartido del par");
        assertEquals(false, elemento("Sello mecánico").piezaUnica());
    }

    // ---------------------------------------------------------------------
    // Revisión senior (2026-12-22)
    // ---------------------------------------------------------------------

    @Test
    void loQueTienePasoPropioEntraSinEstadoAunqueLoDemasLoTenga() {
        // El sello tiene su propio paso (como la alineación láser): el celular no le pide estado.
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(
                enParte(alineacion, "BUENO", true, "AMBOS"), enParte(rodamientosMotor, "BUENO", false, "AMBOS"),
                enParte(sello, null, true, "AMBOS")), null, null, null), usuario);
        assertEquals(null, v.elementos().stream().filter(m -> m.nombre().equals("Sello mecánico")).findFirst()
                .orElseThrow().estado());
        // Lo demás sigue siendo todo o nada.
        assertThrows(com.app.usochicamochabackend.exception.BadRequestException.class,
                () -> ejecucionUseCase.registrarEjecucion(visita(List.of(
                        enParte(alineacion, "BUENO", true, "AMBOS"), enParte(rodamientosMotor, null, true, "AMBOS")),
                        null, null, null), usuario));
    }

    @Test
    void unaCantidadFueraDeTamanoNoDejaLaVisitaSinEntrar() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(enParte(sello, null, true, "BOMBA")), null,
                List.of(new RepuestoVisitaRequest(bomba1.id(), par.id(), sello.id(), null, null, "Sello", new BigDecimal("1E+999999999"), linea1),
                        new RepuestoVisitaRequest(bomba1.id(), par.id(), sello.id(), null, null, "Empaque", new BigDecimal("1.239"), linea1)),
                null), usuario);
        assertEquals(List.of("1", "1.24"), v.repuestos().stream()
                .map(r -> r.cantidad().stripTrailingZeros().toPlainString()).sorted().toList());
        // Al editar se avisa.
        var e = assertThrows(com.app.usochicamochabackend.exception.BadRequestException.class,
                () -> ejecucionUseCase.editarEjecucion(v.id(), new EjecucionEditRequest(v.fecha(), v.mesEjecucion(),
                        v.semanaEjecucion(), v.tipoMantenimiento(), v.tipoActividad(), v.actividadId(),
                        v.motivoNoCatalogado(), v.resultado(), v.observaciones(), v.descripcionLibre(),
                        "Corrijo la cantidad del repuesto", null, null, null, null,
                        List.of(enParte(sello, null, true, "BOMBA")), null,
                        List.of(new RepuestoVisitaRequest(bomba1.id(), par.id(), sello.id(), null, null, "Sello",
                                new BigDecimal("123456789"), linea1)), null, null, null, null), usuario));
        assertTrue(e.getMessage().contains("8 cifras"), e.getMessage());
    }

    @Test
    void unOperarioSoloPuedeCambiarSusPropiasVisitas() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(enLinea(alineacion, linea1, null)),
                null, null, null), usuario);
        ejecucionUseCase.exigirQueSeaSuya(v.id(), usuario); // la suya: pasa
        UserEntity otro = userRepositoryJpa.save(UserEntity.builder()
                .username("otro.operario").fullName("Otro").email("otro@example.com")
                .role("OPERARIO").password("x").status(true).build());
        var e = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> ejecucionUseCase.exigirQueSeaSuya(v.id(), new UserPrincipal(otro.getId(), otro.getUsername())));
        assertEquals(org.springframework.http.HttpStatus.FORBIDDEN, e.getStatusCode());
    }

    /** Prueba del tipo al límite (2026-12-23, B): un motor no toma el tipo de una bomba. */
    @Test
    void unEquipoSoloTomaUnTipoDeSuLugar() {
        var tipoBomba = tiposUseCase.crear(new com.app.usochicamochabackend.substation.application.dto.TipoEquipoRequest(
                "Bomba horizontal", List.of(), List.of(), "BOMBA", null), usuario);
        var tipoLibre = tiposUseCase.crear(new com.app.usochicamochabackend.substation.application.dto.TipoEquipoRequest(
                "Equipo genérico", List.of(), List.of(), null, null), usuario);
        Long linea = equiposUseCase.crearSubsistema(new SubsistemaRequest(ayalas.getId(), "Línea 9", null), usuario).id();
        EquipoResponse motor = equipo("Motor 9", linea, "MOTOR");
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> conTipo(motor, "MOTOR", tipoBomba.id()));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        assertTrue(e.getReason().contains("tipo de bomba"), e.getReason());
        // Un tipo sin rol vale en cualquier lugar, y el de bomba en una bomba.
        assertEquals(tipoLibre.id(), conTipo(motor, "MOTOR", tipoLibre.id()).tipoEquipoId());
        EquipoResponse bomba = equipo("Bomba 9", linea, "BOMBA");
        assertEquals(tipoBomba.id(), conTipo(bomba, "BOMBA", tipoBomba.id()).tipoEquipoId());
        // Pasar la bomba a motor con el tipo de bomba puesto tampoco.
        assertThrows(ResponseStatusException.class, () -> conTipo(bomba, "MOTOR", tipoBomba.id()));
    }

    private EquipoResponse conTipo(EquipoResponse e, String rol, Long tipoId) {
        return equiposUseCase.actualizarEquipo(e.id(), new EquipoRequest(ayalas.getId(), par.id(), e.nombre(), null, null,
                null, null, null, null, null, null, null, null, null, List.of(), e.subsistemaId(), rol, tipoId, null), usuario);
    }
}
