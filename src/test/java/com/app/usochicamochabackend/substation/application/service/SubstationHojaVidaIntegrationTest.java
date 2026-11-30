package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.common.excel.LibroExcel;
import com.app.usochicamochabackend.common.excel.Periodo;
import com.app.usochicamochabackend.common.excel.reporte.PeticionReporte;
import com.app.usochicamochabackend.exception.BadRequestException;
import com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionEditRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionResponse;
import com.app.usochicamochabackend.substation.application.dto.ElementoDeConjuntoResponse;
import com.app.usochicamochabackend.substation.application.dto.ElementoMarcadoRequest;
import com.app.usochicamochabackend.substation.application.dto.EquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.EquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaEquipoFila;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaEquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaEstacionResponse;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaResumenEstacion;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaVisitaResponse;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoRequest;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoResponse;
import com.app.usochicamochabackend.substation.application.dto.LecturaHorasRequest;
import com.app.usochicamochabackend.substation.application.dto.RepuestoResponse;
import com.app.usochicamochabackend.substation.application.dto.RepuestoVisitaRequest;
import com.app.usochicamochabackend.substation.application.port.SubstationCatalogAdminUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationEjecucionUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationEquiposUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationHojaVidaUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.ActividadEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ActividadRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.DisciplinaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EquipoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import jakarta.persistence.EntityManager;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Hoja de vida por estación (V55): equipos, repuestos, horas, la hoja de vida y sus dos Excel. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SubstationHojaVidaIntegrationTest {

    @MockitoBean
    private com.app.usochicamochabackend.substation.application.port.SubstationEventosPort eventos;

    @Autowired private SubstationEjecucionUseCase ejecucionUseCase;
    @Autowired private SubstationCatalogAdminUseCase catalogAdminUseCase;
    @Autowired private SubstationEquiposUseCase equiposUseCase;
    @Autowired private SubstationHojaVidaUseCase hojaVidaUseCase;
    @Autowired private ExportacionHojaVidaService exportacion;
    @Autowired private CalendarioMantenimiento calendario;
    @Autowired private UserRepositoryJpa userRepositoryJpa;
    @Autowired private DisciplinaRepository disciplinaRepository;
    @Autowired private EstacionRepository estacionRepository;
    @Autowired private ActividadRepository actividadRepository;
    @Autowired private ConjuntoRepository conjuntoRepository;
    @Autowired private ElementoRepository elementoRepository;
    @Autowired private ConjuntoElementoRepository conjuntoElementoRepository;
    @Autowired private EquipoRepository equipoRepository;
    @Autowired private EntityManager entityManager;

    private UserPrincipal usuario;
    private DisciplinaEntity electrico;
    private EstacionEntity ayalas;
    private ActividadEntity inspeccion;
    private ConjuntoEntity motores;
    private ConjuntoEntity transformador;
    private ElementoEntity borneras;
    private ElementoEntity cableado;
    private ElementoEntity silica;
    private EquipoEntity motor1;
    private EquipoEntity motor3;

    @BeforeEach
    void setUp() {
        UserEntity user = userRepositoryJpa.save(UserEntity.builder()
                .username("electricista.hv").fullName("Andrés Vargas").email("hv@example.com")
                .role("OPERARIO").password("x").status(true).build());
        usuario = new UserPrincipal(user.getId(), user.getUsername());

        electrico = disciplinaRepository.save(DisciplinaEntity.builder().codigo("ELECTRICO").nombre("Eléctrico")
                .conjuntos(DisciplinaEntity.CONJUNTOS_OBLIGATORIO).usaElementos(true).usaEquipos(true).usaRepuestos(true)
                .build());
        ayalas = estacionRepository.save(EstacionEntity.builder()
                .nombre("Ayalas").tipo("BOMBEO").frecuenciaBase("TRIMESTRAL").status(true).build());
        inspeccion = actividadRepository.save(ActividadEntity.builder()
                .nombre("Inspección eléctrica").disciplina(electrico).capturaMovilHabilitada(true).status(true).build());

        motores = conjuntoRepository.save(ConjuntoEntity.builder().nombre("Motores").disciplina(electrico)
                .variosEquipos(true).llevaHoras(true).build());
        transformador = conjuntoRepository.save(ConjuntoEntity.builder().nombre("Transformador").disciplina(electrico).build());
        borneras = elementoRepository.save(ElementoEntity.builder().nombre("Borneras de potencia").disciplina(electrico).build());
        cableado = elementoRepository.save(ElementoEntity.builder().nombre("Cableado y conexión").disciplina(electrico).build());
        silica = elementoRepository.save(ElementoEntity.builder().nombre("Estado de tarro sílica").disciplina(electrico).build());
        meter(motores, borneras);
        meter(motores, cableado);
        meter(transformador, silica);

        motor1 = equipo("Motor eléctrico 1");
        motor3 = equipo("Motor eléctrico 3");
    }

    private void meter(ConjuntoEntity conjunto, ElementoEntity elemento) {
        conjuntoElementoRepository.save(ConjuntoElementoEntity.builder().conjunto(conjunto).elemento(elemento).build());
    }

    private EquipoEntity equipo(String nombre) {
        return equipoRepository.save(EquipoEntity.builder().estacion(ayalas).conjunto(motores).nombre(nombre)
                .origen(EquipoEntity.ORIGEN_SCRIPT).disciplinas(new java.util.HashSet<>(Set.of(electrico))).build());
    }

    private EjecucionRequest visita(LocalDate fecha, String resultado, List<Long> conjuntos, List<ElementoMarcadoRequest> marcas,
            List<RepuestoVisitaRequest> repuestos, List<LecturaHorasRequest> horas) {
        return new EjecucionRequest(fecha, fecha.getMonthValue(), 1, ayalas.getId(), "ELECTRICO",
                "CORRECTIVO", "MANTENIMIENTO", inspeccion.getId(), null, null, resultado,
                "Se cambia terminal y se reaprietan conexiones", null, UUID.randomUUID(), null,
                conjuntos, null, null, null, marcas, null, repuestos, horas);
    }

    private ConjuntoElementoEntity ce(ConjuntoEntity c, ElementoEntity e) {
        return conjuntoElementoRepository.findByConjunto_IdAndElemento_Id(c.getId(), e.getId()).orElseThrow();
    }

    /** Guarda en Configuración los repuestos de Borneras de potencia (Motores) y devuelve el de 6 meses. */
    private RepuestoResponse terminalCadaSeisMeses() {
        catalogAdminUseCase.guardarElementosConjunto(motores.getId(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(borneras.getId(), null, false, List.of(
                        new ConjuntoElementosRequest.RepuestoItem(null, "terminal de ojo 4/0", null, 6, null),
                        new ConjuntoElementosRequest.RepuestoItem(null, "Ventilador del motor", null, null, 2000))),
                new ConjuntoElementosRequest.Item(cableado.getId(), null, false))), usuario);
        return catalogAdminUseCase.listarConjuntos("ELECTRICO", false).stream()
                .filter(c -> c.id().equals(motores.getId())).findFirst().orElseThrow()
                .elementos().get(0).repuestos().get(0);
    }

    // ---------------------------------------------------------------------
    // Catálogo
    // ---------------------------------------------------------------------

    @Test
    void losRepuestosSeGuardanPorElementoYElMovilLosRecibeConElConjunto() {
        RepuestoResponse terminal = terminalCadaSeisMeses();
        assertEquals("Terminal de ojo 4/0", terminal.nombre(), "el nombre se normaliza (mayúscula inicial)");
        assertEquals(6, terminal.vidaUtilMeses());
        assertEquals("unidad", terminal.unidad());

        ItemCatalogoResponse conjunto = catalogAdminUseCase.listarConjuntos("ELECTRICO", false).stream()
                .filter(c -> c.id().equals(motores.getId())).findFirst().orElseThrow();
        assertTrue(conjunto.variosEquipos());
        assertTrue(conjunto.llevaHoras());
        ElementoDeConjuntoResponse b = conjunto.elementos().get(0);
        assertEquals(List.of("Terminal de ojo 4/0", "Ventilador del motor"), b.repuestos().stream().map(RepuestoResponse::nombre).toList());

        // Una web anterior (sin repuestos en la lista) no los borra.
        catalogAdminUseCase.guardarElementosConjunto(motores.getId(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(borneras.getId(), null, false),
                new ConjuntoElementosRequest.Item(cableado.getId(), null, false))), usuario);
        assertEquals(2, catalogAdminUseCase.listarConjuntos("ELECTRICO", false).stream()
                .filter(c -> c.id().equals(motores.getId())).findFirst().orElseThrow()
                .elementos().get(0).repuestos().size());
    }

    @Test
    void laVidaUtilVaEnMesesOEnHorasNoEnLasDos() {
        assertThrows(ResponseStatusException.class, () -> catalogAdminUseCase.guardarElementosConjunto(motores.getId(),
                new ConjuntoElementosRequest(List.of(new ConjuntoElementosRequest.Item(borneras.getId(), null, false, List.of(
                        new ConjuntoElementosRequest.RepuestoItem(null, "Terminal", null, 6, 2000))))), usuario));
    }

    @Test
    void elMovilRecibeLosEquiposDeSuDisciplinaConLaUltimaLecturaDeHoras() {
        ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 3, 22), "CONFORME", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())), null,
                List.of(new LecturaHorasRequest(motor3.getId(), 1240))), usuario);

        List<EquipoResponse> equipos = equiposUseCase.equiposDeDisciplina("ELECTRICO");
        assertEquals(2, equipos.size());
        EquipoResponse m3 = equipos.stream().filter(e -> e.id().equals(motor3.getId())).findFirst().orElseThrow();
        assertEquals(1240, m3.ultimaLecturaHoras());
        assertTrue(m3.llevaHoras());
    }

    @Test
    void configuracionCreaEquiposUnicosPorEstacion() {
        EquipoResponse creado = equiposUseCase.crearEquipo(new EquipoRequest(ayalas.getId(), motores.getId(), "motor eléctrico 4",
                List.of("ELECTRICO"), null, "Siemens", "235A-1785 RPM", "200 HP", "711512", null, true, null, null, null), usuario);
        assertEquals("Motor eléctrico 4", creado.nombre());
        assertEquals("ADMIN", creado.origen());
        assertThrows(ResponseStatusException.class, () -> equiposUseCase.crearEquipo(new EquipoRequest(ayalas.getId(),
                motores.getId(), "MOTOR ELÉCTRICO 4", null, null, null, null, null, null, null, null, null, null, null), usuario));
    }

    @Test
    void noSeDejaDesmarcarVariosPorEstacionSiAlgunaEstacionTieneVariosEquipos() {
        ItemCatalogoRequest unoPorEstacion = new ItemCatalogoRequest("Motores", "ELECTRICO", "MOTOR", false, true);
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> catalogAdminUseCase.actualizarConjunto(motores.getId(), unoPorEstacion, usuario));
        assertEquals(409, e.getStatusCode().value());
        assertTrue(e.getReason().contains("Ayalas tiene 2 equipos activos"), e.getReason());
        assertTrue(conjuntoRepository.findById(motores.getId()).orElseThrow().getVariosEquipos(), "no cambió");

        // Con uno solo por estación ya se puede.
        equiposUseCase.cambiarEstadoEquipo(motor3.getId(), false, usuario);
        assertFalse(catalogAdminUseCase.actualizarConjunto(motores.getId(), unoPorEstacion, usuario).variosEquipos());
    }

    @Test
    void unConjuntoDeUnoPorEstacionNoAdmiteUnSegundoEquipoEnLaMismaEstacion() {
        EquipoResponse primero = equiposUseCase.crearEquipo(new EquipoRequest(ayalas.getId(), transformador.getId(), "Transformador",
                null, null, null, null, null, null, null, null, null, null, null), usuario);
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> equiposUseCase.crearEquipo(
                new EquipoRequest(ayalas.getId(), transformador.getId(), "Transformador 2",
                        null, null, null, null, null, null, null, null, null, null, null), usuario));
        assertEquals(409, e.getStatusCode().value());
        assertTrue(e.getReason().contains("es de uno por estación y Ayalas ya tiene «Transformador»"), e.getReason());

        // Editar el mismo equipo no choca consigo mismo.
        equiposUseCase.actualizarEquipo(primero.id(), new EquipoRequest(ayalas.getId(), transformador.getId(), "Transformador",
                null, null, "ABB", null, null, null, null, null, null, null, null), usuario);
    }

    @Test
    void siOtraPersonaGuardoElConjuntoSeAvisaEnVezDeBorrarLoSuyo() {
        int vista = conjuntoRepository.findById(motores.getId()).orElseThrow().getVersion();
        // Otra persona guarda los elementos: la versión sube.
        ItemCatalogoResponse otra = catalogAdminUseCase.guardarElementosConjunto(motores.getId(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(borneras.getId(), null, false)), vista), usuario);
        assertEquals(vista + 1, otra.version());

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> catalogAdminUseCase.guardarElementosConjunto(
                motores.getId(), new ConjuntoElementosRequest(List.of(new ConjuntoElementosRequest.Item(cableado.getId(), null, false)), vista),
                usuario));
        assertEquals(409, e.getStatusCode().value());
        assertTrue(e.getReason().startsWith("Otra persona guardó cambios en «Motores»"), e.getReason());
        assertThrows(ResponseStatusException.class, () -> catalogAdminUseCase.actualizarConjunto(motores.getId(),
                new ItemCatalogoRequest("Motores", "ELECTRICO", "MOTOR", true, true, vista), usuario));

        // Con la versión nueva, y sin versión (clientes anteriores), sí guarda.
        assertEquals(vista + 2, catalogAdminUseCase.actualizarConjunto(motores.getId(),
                new ItemCatalogoRequest("Motores", "ELECTRICO", "MOTOR", true, true, otra.version()), usuario).version());
        catalogAdminUseCase.actualizarConjunto(motores.getId(), new ItemCatalogoRequest("Motores", "ELECTRICO", "MOTOR"), usuario);
    }

    @Test
    void unRepuestoRepetidoEnLaListaNoCambiaElNombreDelQueYaExistiaYRenombrarAOtroQueExisteSeRechaza() {
        RepuestoResponse terminal = terminalCadaSeisMeses();
        ConjuntoElementosRequest.Item conRepetido = new ConjuntoElementosRequest.Item(borneras.getId(), null, false, List.of(
                new ConjuntoElementosRequest.RepuestoItem(terminal.id(), "Terminal de ojo 4/0", null, 6, null),
                new ConjuntoElementosRequest.RepuestoItem(null, "TERMINAL DE OJO 4/0", null, 12, null)));
        catalogAdminUseCase.guardarElementosConjunto(motores.getId(), new ConjuntoElementosRequest(List.of(conRepetido)), usuario);
        entityManager.flush();
        entityManager.clear();
        var reps = catalogAdminUseCase.listarConjuntos("ELECTRICO", false).stream()
                .filter(c -> c.id().equals(motores.getId())).findFirst().orElseThrow().elementos().get(0).repuestos();
        assertEquals(List.of("Terminal de ojo 4/0"), reps.stream().map(RepuestoResponse::nombre).toList());
        assertEquals(6, reps.get(0).vidaUtilMeses());

        // Dos repuestos y uno se renombra como el otro: 409 con explicación, no un error de base de datos.
        catalogAdminUseCase.guardarElementosConjunto(motores.getId(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(borneras.getId(), null, false, List.of(
                        new ConjuntoElementosRequest.RepuestoItem(terminal.id(), "Terminal de ojo 4/0", null, 6, null),
                        new ConjuntoElementosRequest.RepuestoItem(null, "Bornera de 3 polos", null, 12, null))))), usuario);
        Long bornera = catalogAdminUseCase.listarConjuntos("ELECTRICO", false).stream()
                .filter(c -> c.id().equals(motores.getId())).findFirst().orElseThrow().elementos().get(0).repuestos().stream()
                .filter(r -> r.nombre().equals("Bornera de 3 polos")).findFirst().orElseThrow().id();
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> catalogAdminUseCase.guardarElementosConjunto(
                motores.getId(), new ConjuntoElementosRequest(List.of(new ConjuntoElementosRequest.Item(borneras.getId(), null, false, List.of(
                        new ConjuntoElementosRequest.RepuestoItem(terminal.id(), "Terminal de ojo 4/0", null, 6, null),
                        new ConjuntoElementosRequest.RepuestoItem(bornera, "terminal de ojo 4/0", null, 12, null))))), usuario));
        assertEquals(409, e.getStatusCode().value());
        assertTrue(e.getReason().contains("Ya hay un repuesto «Terminal de ojo 4/0»"), e.getReason());
    }

    @Test
    void unEquipoConVisitasNoSeMueveDeEstacionNiDeConjunto() {
        ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 3, 15), "CONFORME", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())), null, null), usuario);
        EstacionEntity otra = estacionRepository.save(EstacionEntity.builder()
                .nombre("Cuche").tipo("BOMBEO").frecuenciaBase("TRIMESTRAL").status(true).build());
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> equiposUseCase.actualizarEquipo(motor3.getId(),
                new EquipoRequest(otra.getId(), motores.getId(), "Motor eléctrico 3", null, null, null, null, null, null, null, null, null, null, null), usuario));
        assertEquals(409, e.getStatusCode().value());
        assertTrue(e.getReason().contains("ya tiene visitas en Ayalas"), e.getReason());
        assertThrows(ResponseStatusException.class, () -> equiposUseCase.actualizarEquipo(motor3.getId(),
                new EquipoRequest(ayalas.getId(), transformador.getId(), "Motor eléctrico 3", null, null, null, null, null, null, null, null, null, null, null), usuario));

        // Sin visitas sí se puede corregir dónde está, y editar la ficha del que tiene visitas también.
        assertEquals(otra.getId(), equiposUseCase.actualizarEquipo(motor1.getId(), new EquipoRequest(otra.getId(), motores.getId(),
                "Motor eléctrico 1", null, null, null, null, null, null, null, null, null, null, null), usuario).estacionId());
        assertEquals("Siemens", equiposUseCase.actualizarEquipo(motor3.getId(), new EquipoRequest(ayalas.getId(), motores.getId(),
                "Motor eléctrico 3", null, null, "Siemens", null, null, null, null, null, null, null, null), usuario).marca());
    }

    @Test
    void noSeCreanEquiposEnUnaEstacionInactivaNiConjuntosEnUnaDisciplinaSinConjuntos() {
        EstacionEntity cerrada = estacionRepository.save(EstacionEntity.builder()
                .nombre("Vieja").tipo("BOMBEO").frecuenciaBase("TRIMESTRAL").status(false).build());
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> equiposUseCase.crearEquipo(
                new EquipoRequest(cerrada.getId(), motores.getId(), "Motor 1", null, null, null, null, null, null, null, null, null, null, null), usuario));
        assertTrue(e.getReason().contains("está inactiva"), e.getReason());

        DisciplinaEntity civil = disciplinaRepository.save(DisciplinaEntity.builder().codigo("CIVIL").nombre("Civil")
                .conjuntos(DisciplinaEntity.CONJUNTOS_NO).build());
        ResponseStatusException c = assertThrows(ResponseStatusException.class,
                () -> catalogAdminUseCase.crearConjunto(new ItemCatalogoRequest("Muros", civil.getCodigo()), usuario));
        assertTrue(c.getReason().contains("no usa conjuntos"), c.getReason());
    }

    @Test
    void lasHorasDeUnEquipoSinHorometroNoSeGuardan() {
        EquipoResponse trafo = equiposUseCase.crearEquipo(new EquipoRequest(ayalas.getId(), transformador.getId(), "Transformador",
                null, null, null, null, null, null, null, null, null, null, null), usuario);
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 3, 15), "CONFORME", List.of(transformador.getId()),
                List.of(new ElementoMarcadoRequest(transformador.getId(), silica.getId(), null)), null,
                List.of(new LecturaHorasRequest(trafo.id(), 77), new LecturaHorasRequest(motor3.getId(), 1240))), usuario);
        assertEquals(List.of(motor3.getId()), v.lecturasHoras().stream().map(l -> l.equipoId()).toList());
    }

    // ---------------------------------------------------------------------
    // Visita
    // ---------------------------------------------------------------------

    @Test
    void cadaElementoMarcadoQuedaEnSuEquipoYElTransformadorSeCreaConLaPrimeraVisita() {
        EjecucionResponse v1 = ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 3, 15), "CONFORME",
                List.of(motores.getId(), transformador.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId()),
                        new ElementoMarcadoRequest(transformador.getId(), silica.getId(), "Sílica rosada")), null, null), usuario);

        assertEquals("Motor eléctrico 3", v1.elementos().stream().filter(m -> m.id().equals(borneras.getId()))
                .findFirst().orElseThrow().equipoNombre());
        var trafo = v1.elementos().stream().filter(m -> m.id().equals(silica.getId())).findFirst().orElseThrow();
        assertEquals("Transformador", trafo.equipoNombre(), "uno por instalación: se crea con la primera visita");
        EquipoEntity creado = equipoRepository.findById(trafo.equipoId()).orElseThrow();
        assertEquals(EquipoEntity.ORIGEN_PRIMERA_VISITA, creado.getOrigen());

        EjecucionResponse v2 = ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 4, 15), "CONFORME",
                List.of(transformador.getId()),
                List.of(new ElementoMarcadoRequest(transformador.getId(), silica.getId(), null)), null, null), usuario);
        assertEquals(trafo.equipoId(), v2.elementos().get(0).equipoId(), "la segunda visita reutiliza el mismo equipo");
    }

    @Test
    void sinDecirCualMotorLaMarcaQuedaEnElConjuntoYUnEquipoAjenoSeIgnora() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 3, 15), "CONFORME",
                List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null),
                        new ElementoMarcadoRequest(motores.getId(), cableado.getId(), null, 999_999L)), null, null), usuario);
        assertTrue(v.elementos().stream().allMatch(m -> m.equipoId() == null), "con dos motores hay que saber cuál");
    }

    @Test
    void losRepuestosGuardanElProximoCambioYOtroQuedaPorRevisar() {
        RepuestoResponse terminal = terminalCadaSeisMeses();
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 3, 22), "CONFORME",
                List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())),
                List.of(new RepuestoVisitaRequest(motor3.getId(), motores.getId(), borneras.getId(), terminal.id(), null, null, BigDecimal.ONE),
                        new RepuestoVisitaRequest(motor3.getId(), motores.getId(), cableado.getId(), null, true, null, new BigDecimal("2")),
                        new RepuestoVisitaRequest(motor3.getId(), motores.getId(), borneras.getId(), null, null, "terminal 4/0 grande", null)),
                List.of(new LecturaHorasRequest(motor3.getId(), 1240))), usuario);

        assertEquals(3, v.repuestos().size());
        var t = v.repuestos().get(0);
        assertEquals("Terminal de ojo 4/0", t.repuestoNombre());
        assertEquals(LocalDate.of(2026, 9, 22), t.proximoCambioFecha(), "fecha de la visita + 6 meses");
        var completo = v.repuestos().get(1);
        assertTrue(completo.elementoCompleto());
        assertEquals("Cableado y conexión", completo.repuestoNombre(), "«Se cambió completo» = el elemento mismo");
        var otro = v.repuestos().get(2);
        assertEquals("Terminal 4/0 grande", otro.repuestoNombre());
        assertTrue(otro.porRevisar(), "«Otro» queda por revisar en Configuración");
        assertEquals(0, BigDecimal.ONE.compareTo(otro.cantidad()), "sin cantidad desde el móvil: 1");
        assertEquals(1, v.lecturasHoras().size());
    }

    @Test
    void elProximoCambioPorHorasParteDeLaLecturaDeLaVisita() {
        terminalCadaSeisMeses();
        Long ventilador = catalogAdminUseCase.listarConjuntos("ELECTRICO", false).stream()
                .filter(c -> c.id().equals(motores.getId())).findFirst().orElseThrow()
                .elementos().get(0).repuestos().get(1).id();
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 3, 22), "CONFORME",
                List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())),
                List.of(new RepuestoVisitaRequest(motor3.getId(), motores.getId(), borneras.getId(), ventilador, null, null, BigDecimal.ONE)),
                List.of(new LecturaHorasRequest(motor3.getId(), 1240))), usuario);
        assertEquals(3240, v.repuestos().get(0).proximoCambioHoras());
        assertNull(v.repuestos().get(0).proximoCambioFecha());
    }

    @Test
    void unaLecturaMenorQueLaAnteriorSeGuardaMarcada() {
        ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 1, 31), "CONFORME", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())), null,
                List.of(new LecturaHorasRequest(motor3.getId(), 1200))), usuario);
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 3, 22), "CONFORME",
                List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())), null,
                List.of(new LecturaHorasRequest(motor3.getId(), 120))), usuario);
        assertTrue(v.lecturasHoras().get(0).sospechosa());
    }

    @Test
    void editarCambiaLosRepuestosYSinTocarlosLosConserva() {
        RepuestoResponse terminal = terminalCadaSeisMeses();
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 3, 22), "CONFORME",
                List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())),
                List.of(new RepuestoVisitaRequest(motor3.getId(), motores.getId(), borneras.getId(), terminal.id(), null, null, BigDecimal.ONE)),
                null), usuario);

        EjecucionResponse editada = ejecucionUseCase.editarEjecucion(v.id(), new EjecucionEditRequest(v.fecha(), v.mesEjecucion(),
                v.semanaEjecucion(), v.tipoMantenimiento(), v.tipoActividad(), v.actividadId(), v.motivoNoCatalogado(),
                v.resultado(), v.observaciones(), v.descripcionLibre(), "Fueron dos terminales, no uno",
                null, null, null, null, null, null,
                List.of(new RepuestoVisitaRequest(motor3.getId(), motores.getId(), borneras.getId(), terminal.id(), null, null, new BigDecimal("2"))),
                null), usuario);
        assertEquals(0, new BigDecimal("2").compareTo(editada.repuestos().get(0).cantidad()));
        assertTrue(editada.ediciones().get(0).cambios().stream().anyMatch(c -> "repuestos".equals(c.campo())));

        // Un móvil anterior edita sin mandar repuestos: se quedan.
        EjecucionResponse sinTocar = ejecucionUseCase.editarEjecucion(v.id(), new EjecucionEditRequest(v.fecha(), v.mesEjecucion(),
                v.semanaEjecucion(), v.tipoMantenimiento(), v.tipoActividad(), v.actividadId(), v.motivoNoCatalogado(),
                v.resultado(), "Observación corregida en la edición", v.descripcionLibre(), "Se corrige la observación escrita"),
                usuario);
        assertEquals(1, sinTocar.repuestos().size());

        // Al editar, un repuesto sin cantidad es un error (desde el móvil sería 1).
        assertThrows(BadRequestException.class, () -> ejecucionUseCase.editarEjecucion(v.id(), new EjecucionEditRequest(v.fecha(),
                v.mesEjecucion(), v.semanaEjecucion(), v.tipoMantenimiento(), v.tipoActividad(), v.actividadId(),
                v.motivoNoCatalogado(), v.resultado(), v.observaciones(), v.descripcionLibre(), "Cantidad borrada por error",
                null, null, null, null, null, null,
                List.of(new RepuestoVisitaRequest(motor3.getId(), motores.getId(), borneras.getId(), terminal.id(), null, null, null)),
                null), usuario));
    }

    @Test
    void unirUnRepuestoPorRevisarPasaLasVisitasAlQueQueda() {
        RepuestoResponse terminal = terminalCadaSeisMeses();
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 3, 22), "CONFORME",
                List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())),
                List.of(new RepuestoVisitaRequest(motor3.getId(), motores.getId(), borneras.getId(), null, null, "terminal grande", BigDecimal.ONE)),
                null), usuario);
        Long porRevisar = v.repuestos().get(0).repuestoId();

        equiposUseCase.unirRepuesto(porRevisar, terminal.id(), usuario);
        entityManager.flush();
        entityManager.clear();

        var despues = ejecucionUseCase.obtenerEjecucion(v.id()).repuestos().get(0);
        assertEquals(terminal.id(), despues.repuestoId());
        assertEquals("Terminal de ojo 4/0", despues.repuestoNombre(), "la hoja de vida no muestra dos nombres para lo mismo");
    }

    // ---------------------------------------------------------------------
    // Hoja de vida
    // ---------------------------------------------------------------------

    @Test
    void laTablaPoneLoQueNecesitaAtencionPrimero() {
        RepuestoResponse terminal = terminalCadaSeisMeses();
        int año = calendario.anioActual();
        LocalDate hoy = calendario.hoy();
        // Motor 3: terminal cambiado hace 8 meses con vida de 6 → vencido.
        ejecucionUseCase.registrarEjecucion(visita(hoy.minusMonths(8), "CONFORME", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())),
                List.of(new RepuestoVisitaRequest(motor3.getId(), motores.getId(), borneras.getId(), terminal.id(), null, null, BigDecimal.ONE)),
                null), usuario);
        // Transformador: hallazgo abierto.
        ejecucionUseCase.registrarEjecucion(visita(hoy, "CON_HALLAZGOS", List.of(transformador.getId()),
                List.of(new ElementoMarcadoRequest(transformador.getId(), silica.getId(), "Sílica rosada")), null, null), usuario);

        HojaVidaEstacionResponse hv = hojaVidaUseCase.hojaVidaEstacion(ayalas.getId(), "ELECTRICO", año);
        List<String> orden = hv.equipos().stream().map(f -> f.nombre() + ":" + f.estado()).toList();
        assertEquals("Transformador:" + HojaVidaEquipoFila.HALLAZGO_ABIERTO, orden.get(0));
        assertEquals("Motor eléctrico 3:" + HojaVidaEquipoFila.REPUESTO_POR_CAMBIAR, orden.get(1));
        assertEquals("Motor eléctrico 1:" + HojaVidaEquipoFila.SIN_VISITAS, orden.get(2));
        assertEquals(1, hv.cifras().hallazgosAbiertos());
        assertEquals(1, hv.cifras().repuestosVencidos());
        assertTrue(hv.equipos().get(1).proximoCambio().vencido());
    }

    @Test
    void elResumenDeTodasLasEstacionesCuadraConLaHojaDeVidaDeCadaUna() {
        RepuestoResponse terminal = terminalCadaSeisMeses();
        int año = calendario.anioActual();
        LocalDate hoy = calendario.hoy();
        ejecucionUseCase.registrarEjecucion(visita(hoy.minusMonths(8), "CONFORME", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())),
                List.of(new RepuestoVisitaRequest(motor3.getId(), motores.getId(), borneras.getId(), terminal.id(), null, null, BigDecimal.ONE)),
                null), usuario);
        ejecucionUseCase.registrarEjecucion(visita(hoy, "CON_HALLAZGOS", List.of(transformador.getId()),
                List.of(new ElementoMarcadoRequest(transformador.getId(), silica.getId(), "Sílica rosada")), null, null), usuario);
        // Otra estación con un motor que nadie ha visitado; un equipo dado de baja no cuenta.
        EstacionEntity duitama = estacionRepository.save(EstacionEntity.builder()
                .nombre("Duitama").tipo("BOMBEO").frecuenciaBase("TRIMESTRAL").status(true).build());
        equipoRepository.save(EquipoEntity.builder().estacion(duitama).conjunto(motores).nombre("Motor eléctrico 1")
                .origen(EquipoEntity.ORIGEN_SCRIPT).disciplinas(new java.util.HashSet<>(Set.of(electrico))).build());
        equipoRepository.save(EquipoEntity.builder().estacion(duitama).conjunto(motores).nombre("Motor eléctrico 9")
                .origen(EquipoEntity.ORIGEN_SCRIPT).status(false).disciplinas(new java.util.HashSet<>(Set.of(electrico))).build());

        List<HojaVidaResumenEstacion> resumen = hojaVidaUseCase.resumenEstaciones("ELECTRICO", año);

        assertEquals(List.of("Ayalas", "Duitama"), resumen.stream().map(HojaVidaResumenEstacion::estacionNombre).toList());
        HojaVidaResumenEstacion a = resumen.get(0);
        HojaVidaEstacionResponse hv = hojaVidaUseCase.hojaVidaEstacion(ayalas.getId(), "ELECTRICO", año);
        assertEquals(hv.cifras(), a.cifras(), "las mismas cifras que la hoja de vida de la estación");
        assertEquals(2, a.necesitanAtencion(), "hallazgo abierto (Transformador) + repuesto vencido (Motor 3)");
        assertEquals(hv.equipos().stream().filter(f -> f.visitasAnio() == 0).count(), (long) a.sinVisitas(),
                "los equipos sin visitas en el año (Motor 1 siempre; Motor 3 si su visita cayó el año anterior)");
        HojaVidaResumenEstacion d = resumen.get(1);
        assertEquals(1, d.cifras().equipos());
        assertEquals(0, d.necesitanAtencion());
        assertEquals(1, d.sinVisitas());
        assertTrue(hojaVidaUseCase.resumenEstaciones("CIVIL", año).isEmpty(), "una disciplina sin equipos no trae estaciones");
    }

    @Test
    void laHojaDeVidaDeUnEquipoExplicaLoQueNecesitaAtencionYTraeLaHistoriaDeCadaElemento() {
        RepuestoResponse terminal = terminalCadaSeisMeses();
        LocalDate hoy = calendario.hoy();
        ejecucionUseCase.registrarEjecucion(visita(hoy.minusMonths(8), "REQUIERE_INTERVENCION", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), "Borne T2 recalentado", motor3.getId())),
                List.of(new RepuestoVisitaRequest(motor3.getId(), motores.getId(), borneras.getId(), terminal.id(), null, null, BigDecimal.ONE)),
                List.of(new LecturaHorasRequest(motor3.getId(), 1240))), usuario);

        HojaVidaEquipoResponse hv = hojaVidaUseCase.hojaVidaEquipo(motor3.getId(), "ELECTRICO", hoy.minusMonths(8).getYear());
        assertEquals(HojaVidaEquipoFila.HALLAZGO_ABIERTO, hv.estado());
        assertEquals(2, hv.atencion().size(), "el hallazgo y el repuesto vencido");
        assertTrue(hv.atencion().get(0).startsWith("Hallazgo abierto desde el"));
        assertTrue(hv.atencion().get(1).contains("tocaba cambiarlo"), hv.atencion().get(1));
        var b = hv.elementos().stream().filter(e -> e.elementoId().equals(borneras.getId())).findFirst().orElseThrow();
        assertEquals("Borne T2 recalentado", b.ultimaNota());
        assertEquals("Terminal de ojo 4/0 · 1 unidad", b.historia().get(0).repuesto());
        assertEquals(1240, hv.equipo().ultimaLecturaHoras());

        var visitas = hojaVidaUseCase.visitasDeEquipo(motor3.getId(), "ELECTRICO", null, false, false, PageRequest.of(0, 20));
        assertEquals(1, visitas.getTotalElements());
        HojaVidaVisitaResponse v = visitas.getContent().get(0);
        assertEquals("Imprevisto", v.origen());
        assertEquals(1240, v.horas());
        assertTrue(v.elementos().contains("Borne T2 recalentado"));
        assertEquals("Andrés Vargas", v.responsable());
    }

    // ---------------------------------------------------------------------
    // Excel
    // ---------------------------------------------------------------------

    @Test
    void losDosExcelSalenConLaMismaInformacion() throws Exception {
        RepuestoResponse terminal = terminalCadaSeisMeses();
        LocalDate fecha = LocalDate.of(calendario.anioActual(), 1, 15);
        ejecucionUseCase.registrarEjecucion(visita(fecha, "CONFORME", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())),
                List.of(new RepuestoVisitaRequest(motor3.getId(), motores.getId(), borneras.getId(), terminal.id(), null, null, BigDecimal.ONE)),
                List.of(new LecturaHorasRequest(motor3.getId(), 1240))), usuario);
        PeticionReporte p = new PeticionReporte(null, Map.of("estacionId", ayalas.getId().toString(),
                "disciplina", "ELECTRICO", "anio", String.valueOf(fecha.getYear())), null, "supervisor");

        byte[] sistema;
        try (LibroExcel libro = new LibroExcel("Hoja de vida", "supervisor", Periodo.todo())) {
            exportacion.llenarSistema(libro, p);
            sistema = libro.bytes();
        }
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(sistema))) {
            List<String> hojas = new ArrayList<>();
            wb.forEach(s -> hojas.add(s.getSheetName()));
            assertEquals(List.of("Resumen", "Equipos", "Motor eléctrico 3", "Motor eléctrico 1"), hojas);
            assertTrue(texto(wb.getSheet("Motor eléctrico 3")).contains("Terminal de ojo 4/0"));
        }

        byte[] f18;
        try (LibroExcel libro = new LibroExcel("Hoja de vida F18", "supervisor", Periodo.todo())) {
            exportacion.llenarF18(libro, p);
            f18 = libro.bytes();
        }
        // Para revisarla a ojo: queda en target/ (no se versiona).
        java.nio.file.Files.write(java.nio.file.Path.of("target", "muestra-hoja-vida-f18.xlsx"), f18);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(f18))) {
            Sheet hoja = wb.getSheet("AYALAS");
            assertNotNull(hoja, "una hoja por estación, como el original");
            String t = texto(hoja);
            assertTrue(t.contains("HOJA DE VIDA - MAQUINARIA"));
            assertTrue(t.contains("Nombre Máquina:  MOTOR ELÉCTRICO 3"));
            assertTrue(t.contains("Cambio de Terminal de ojo 4/0 · Borneras de potencia"));
            assertTrue(t.contains("Código: "), "código del formato en blanco");
            assertFalse(t.contains("F18-P01-M"), "el código del formato no se inventa");
            assertFalse(hoja.getMergedRegions().isEmpty());
        }
        assertEquals("hoja_vida_ayalas_electrico_f18", exportacion.nombreArchivo(p, true));
    }

    private static String texto(Sheet hoja) {
        StringBuilder sb = new StringBuilder();
        hoja.forEach(r -> r.forEach(c -> sb.append(c.toString()).append('\n')));
        return sb.toString();
    }
}
