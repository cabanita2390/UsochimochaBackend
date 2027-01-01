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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
    @Autowired private com.app.usochicamochabackend.substation.application.port.SubstationTiposEquipoUseCase tiposEquipoUseCase;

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

        electrico = disciplinaRepository.save(DisciplinaEntity.builder().capturaMovil(true).codigo("ELECTRICO").nombre("Eléctrico")
                .conjuntos(DisciplinaEntity.CONJUNTOS_OBLIGATORIO).usaElementos(true).usaEquipos(true).usaRepuestos(true)
                .build());
        ayalas = estacionRepository.save(EstacionEntity.builder()
                .nombre("Ayalas").tipo("BOMBEO").frecuenciaBase("TRIMESTRAL").status(true).build());
        inspeccion = actividadRepository.save(ActividadEntity.builder().capturaMovilHabilitada(true)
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
        return conjuntoElementoRepository.propio(c.getId(), e.getId()).orElseThrow();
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

        DisciplinaEntity civil = disciplinaRepository.save(DisciplinaEntity.builder().capturaMovil(true).codigo("CIVIL").nombre("Civil")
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
        assertEquals("Cableado y conexión", completo.repuestoNombre(), "«Cambio total» = el elemento mismo");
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
        // En la hoja de vida cada repuesto dice su propio próximo cambio, con separador de miles.
        String repuestos = hojaVidaUseCase.visitasDeEquipo(motor3.getId(), "ELECTRICO", null, false, false, PageRequest.of(0, 20))
                .getContent().get(0).repuestos();
        assertTrue(repuestos.contains("(próximo a las 3.240 h)"), repuestos);
    }

    @Test
    void sinLecturaEnLaVisitaElProximoCambioParteDeLaLecturaAnteriorANoDeUnaPosterior() {
        terminalCadaSeisMeses();
        Long ventilador = catalogAdminUseCase.listarConjuntos("ELECTRICO", false).stream()
                .filter(c -> c.id().equals(motores.getId())).findFirst().orElseThrow()
                .elementos().get(0).repuestos().get(1).id();
        ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 2, 10), "CONFORME", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())),
                List.of(), List.of(new LecturaHorasRequest(motor3.getId(), 1000))), usuario);
        ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 5, 10), "CONFORME", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())),
                List.of(), List.of(new LecturaHorasRequest(motor3.getId(), 1500))), usuario);
        entityManager.flush();

        // Una visita de marzo que llega después (sin señal) y no leyó horas: cuenta desde la de febrero.
        EjecucionResponse marzo = ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 3, 22), "CONFORME",
                List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())),
                List.of(new RepuestoVisitaRequest(motor3.getId(), motores.getId(), borneras.getId(), ventilador, null, null, BigDecimal.ONE)),
                List.of()), usuario);
        assertEquals(3000, marzo.repuestos().get(0).proximoCambioHoras(), "1.000 h de febrero + 2.000, no las 1.500 de mayo");
    }

    @Test
    void unCambioTotalReemplazaLasPiezasQueSeLeHabianCambiadoAntes() {
        // Prueba de punta a punta 15/12/2026: el terminal de Borneras se cambió hace 8 meses (vida de 6:
        // vencido); hace un mes se cambiaron las Borneras enteras. El terminal viejo ya no está en el equipo.
        RepuestoResponse terminal = terminalCadaSeisMeses();
        LocalDate hoy = calendario.hoy();
        ejecucionUseCase.registrarEjecucion(visita(hoy.minusMonths(8), "CONFORME", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())),
                List.of(new RepuestoVisitaRequest(motor3.getId(), motores.getId(), borneras.getId(), terminal.id(), null, null, BigDecimal.ONE)),
                null), usuario);
        ejecucionUseCase.registrarEjecucion(visita(hoy.minusMonths(1), "CONFORME", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId()),
                        new ElementoMarcadoRequest(motores.getId(), cableado.getId(), null, motor3.getId())),
                List.of(new RepuestoVisitaRequest(motor3.getId(), motores.getId(), borneras.getId(), null, true, null, BigDecimal.ONE),
                        new RepuestoVisitaRequest(motor3.getId(), motores.getId(), cableado.getId(), null, true, null, BigDecimal.ONE)),
                null), usuario);
        entityManager.flush();
        entityManager.clear();

        HojaVidaEquipoResponse hv = hojaVidaUseCase.hojaVidaEquipo(motor3.getId(), "ELECTRICO", hoy.getYear());
        assertNotEquals(HojaVidaEquipoFila.REPUESTO_POR_CAMBIAR, hv.estado(), "el terminal vencido se fue con las borneras viejas");
        assertTrue(hv.atencion().isEmpty(), String.valueOf(hv.atencion()));
        var viejo = hv.repuestos().stream()
                .filter(r -> r.fecha().equals(hoy.minusMonths(8))).findFirst().orElseThrow();
        assertEquals("REEMPLAZADO", viejo.estado());
        var deOtroElemento = hv.repuestos().stream()
                .filter(r -> r.fecha().equals(hoy.minusMonths(1)) && "Cableado y conexión".equals(r.elemento())).findFirst().orElseThrow();
        assertNotEquals("REEMPLAZADO", deOtroElemento.estado(), "el cambio total de Borneras no toca el Cableado");
    }

    @Test
    void seCambioCompletoTomaLaVidaUtilDelElementoYAlPonerlaSeRecalculaLoYaRegistrado() {
        terminalCadaSeisMeses();
        // Visita de marzo con «Cambio total» en Cableado, cuando el elemento todavía no tenía vida útil.
        EjecucionResponse marzo = ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 3, 22), "CONFORME",
                List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), cableado.getId(), null, motor3.getId())),
                List.of(new RepuestoVisitaRequest(motor3.getId(), motores.getId(), cableado.getId(), null, true, null, BigDecimal.ONE)),
                List.of(new LecturaHorasRequest(motor3.getId(), 1240))), usuario);
        assertNull(marzo.repuestos().get(0).proximoCambioFecha(), "sin vida útil: sin fecha");

        // Configuración le pone 24 meses al completo de Cableado (en Motores): la visita de marzo se recalcula.
        catalogAdminUseCase.guardarElementosConjunto(motores.getId(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(borneras.getId(), null, false, List.of()),
                new ConjuntoElementosRequest.Item(cableado.getId(), null, false, List.of(), 24, null))), usuario);
        entityManager.flush();
        entityManager.clear();
        ElementoDeConjuntoResponse enCatalogo = catalogAdminUseCase.listarConjuntos("ELECTRICO", false).stream()
                .filter(c -> c.id().equals(motores.getId())).findFirst().orElseThrow()
                .elementos().get(1);
        assertEquals(24, enCatalogo.vidaUtilMeses(), "el móvil recibe la vida útil del elemento");
        assertEquals(LocalDate.of(2028, 3, 22), ejecucionUseCase.obtenerEjecucion(marzo.id()).repuestos().get(0).proximoCambioFecha(),
                "fecha de la visita + 24 meses");

        // Una visita nueva ya sale con su próximo cambio, y la hoja de vida dice cada cuánto.
        EjecucionResponse junio = ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 6, 10), "CONFORME",
                List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), cableado.getId(), null, motor3.getId())),
                List.of(new RepuestoVisitaRequest(motor3.getId(), motores.getId(), cableado.getId(), null, true, null, BigDecimal.ONE)),
                List.of()), usuario);
        assertEquals(LocalDate.of(2028, 6, 10), junio.repuestos().get(0).proximoCambioFecha());

        // Cambiarla a horas: lo ya registrado pasa a contar desde las horas de cada visita (o la última lectura hasta ese día).
        catalogAdminUseCase.guardarElementosConjunto(motores.getId(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(borneras.getId(), null, false, List.of()),
                new ConjuntoElementosRequest.Item(cableado.getId(), null, false, List.of(), null, 5000))), usuario);
        entityManager.flush();
        entityManager.clear();
        var m = ejecucionUseCase.obtenerEjecucion(marzo.id()).repuestos().get(0);
        assertNull(m.proximoCambioFecha());
        assertEquals(6240, m.proximoCambioHoras());
        assertEquals(6240, ejecucionUseCase.obtenerEjecucion(junio.id()).repuestos().get(0).proximoCambioHoras(),
                "junio no leyó horas: cuenta desde la de marzo");

        // Una web anterior (sin repuestos) no la borra.
        catalogAdminUseCase.guardarElementosConjunto(motores.getId(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(borneras.getId(), null, false),
                new ConjuntoElementosRequest.Item(cableado.getId(), null, false))), usuario);
        assertEquals(5000, catalogAdminUseCase.listarConjuntos("ELECTRICO", false).stream()
                .filter(c -> c.id().equals(motores.getId())).findFirst().orElseThrow()
                .elementos().get(1).vidaUtilHoras());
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
        // La hoja de vida la muestra, pero avisa: en la visita y en la última lectura del equipo.
        var visitas = hojaVidaUseCase.visitasDeEquipo(motor3.getId(), "ELECTRICO", null, false, false, PageRequest.of(0, 20)).getContent();
        assertTrue(visitas.get(0).horasSospechosas(), "la visita de 120 h");
        assertFalse(visitas.get(1).horasSospechosas(), "la de 1200 h estaba bien");
        EquipoResponse m3 = equiposUseCase.equiposDeDisciplina("ELECTRICO").stream()
                .filter(e -> e.id().equals(motor3.getId())).findFirst().orElseThrow();
        assertEquals(120, m3.ultimaLecturaHoras());
        assertTrue(m3.ultimaLecturaSospechosa());
    }

    @Test
    void unaLecturaQueSubeMasDe24HorasPorDiaQuedaMarcada() {
        // Prueba de punta a punta 15/12/2026: 1.240 h y el mismo día 1.300 h; el celular pidió «¿Seguro?» y el
        // operario confirmó. Se guarda, pero la hoja de vida y el F18 avisan que no cuadra.
        LocalDate hoy = LocalDate.of(2026, 12, 15);
        ejecucionUseCase.registrarEjecucion(visita(hoy, "CONFORME", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())), null,
                List.of(new LecturaHorasRequest(motor3.getId(), 1240))), usuario);
        EjecucionResponse salto = ejecucionUseCase.registrarEjecucion(visita(hoy, "CONFORME", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())), null,
                List.of(new LecturaHorasRequest(motor3.getId(), 1300))), usuario);
        assertTrue(salto.lecturasHoras().get(0).sospechosa(), "60 h en el mismo día");
        EjecucionResponse normal = ejecucionUseCase.registrarEjecucion(visita(hoy.plusDays(10), "CONFORME",
                List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())), null,
                List.of(new LecturaHorasRequest(motor3.getId(), 1540))), usuario);
        assertFalse(normal.lecturasHoras().get(0).sospechosa(), "240 h en 10 días sí caben");
    }

    @Test
    void editarUnaVisitaViejaNoVuelveSospechosaSuLecturaPorUnaPosteriorDelMismoDia() {
        // Prueba de punta a punta 01/12/2026: visita 1 con 1.200 h y, el mismo día, visita 2 con 1.220 h.
        LocalDate hoy = LocalDate.of(2026, 12, 1);
        EjecucionResponse v1 = ejecucionUseCase.registrarEjecucion(visita(hoy, "CONFORME", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())), null,
                List.of(new LecturaHorasRequest(motor3.getId(), 1200))), usuario);
        EjecucionResponse v2 = ejecucionUseCase.registrarEjecucion(visita(hoy, "CONFORME", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())), null,
                List.of(new LecturaHorasRequest(motor3.getId(), 1220))), usuario);
        assertFalse(v2.lecturasHoras().get(0).sospechosa());

        // Se edita la visita 1 (otra observación, las mismas horas): sus 1.200 h siguen bien.
        EjecucionResponse editada = ejecucionUseCase.editarEjecucion(v1.id(), new EjecucionEditRequest(v1.fecha(), v1.mesEjecucion(),
                v1.semanaEjecucion(), v1.tipoMantenimiento(), v1.tipoActividad(), v1.actividadId(), v1.motivoNoCatalogado(),
                v1.resultado(), "Observación corregida", v1.descripcionLibre(), "Se corrige la observación escrita",
                null, null, null, null, null, null, null, List.of(new LecturaHorasRequest(motor3.getId(), 1200))), usuario);
        assertFalse(editada.lecturasHoras().get(0).sospechosa(), "la lectura posterior del mismo día no es «anterior»");

        // Una tercera visita ese día con menos horas que la 2 sí queda marcada.
        EjecucionResponse v3 = ejecucionUseCase.registrarEjecucion(visita(hoy, "CONFORME", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())), null,
                List.of(new LecturaHorasRequest(motor3.getId(), 1210))), usuario);
        assertTrue(v3.lecturasHoras().get(0).sospechosa());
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
        assertNull(v.repuestos().get(0).proximoCambioFecha(), "«Otro» no tiene vida útil");

        equiposUseCase.unirRepuesto(porRevisar, terminal.id(), usuario);
        entityManager.flush();
        entityManager.clear();

        var despues = ejecucionUseCase.obtenerEjecucion(v.id()).repuestos().get(0);
        assertEquals(terminal.id(), despues.repuestoId());
        assertEquals("Terminal de ojo 4/0", despues.repuestoNombre(), "la hoja de vida no muestra dos nombres para lo mismo");
        assertEquals(LocalDate.of(2026, 9, 22), despues.proximoCambioFecha(),
                "toma la vida útil del que queda (6 meses): ya no queda «Sin fecha»");
    }

    /**
     * QA 2026-12-17: aceptar en Configuración un repuesto «Por revisar» poniéndole cada cuánto se cambia, o cambiar
     * la vida útil de una pieza propia del elemento, recalcula el próximo cambio de las visitas que ya lo usaron.
     */
    @Test
    void aceptarUnPorRevisarOCambiarLaVidaDeUnaPiezaPropiaRecalculaLasVisitasQueYaLaUsaron() {
        RepuestoResponse terminal = terminalCadaSeisMeses();
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(LocalDate.of(2026, 3, 22), "CONFORME",
                List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId())),
                List.of(new RepuestoVisitaRequest(motor3.getId(), motores.getId(), borneras.getId(), terminal.id(), null, null, BigDecimal.ONE),
                        new RepuestoVisitaRequest(motor3.getId(), motores.getId(), borneras.getId(), null, null, "terminal grande", BigDecimal.ONE)),
                null), usuario);
        Long porRevisar = v.repuestos().get(1).repuestoId();
        assertNull(v.repuestos().get(1).proximoCambioFecha(), "«Otro» todavía no tiene vida útil");

        // Configuración acepta «Terminal grande» con 12 meses y le cambia el terminal de ojo de 6 a 3 meses.
        catalogAdminUseCase.guardarElementosConjunto(motores.getId(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(borneras.getId(), null, false, List.of(
                        new ConjuntoElementosRequest.RepuestoItem(terminal.id(), null, null, 3, null),
                        new ConjuntoElementosRequest.RepuestoItem(porRevisar, null, null, 12, null))),
                new ConjuntoElementosRequest.Item(cableado.getId(), null, false))), usuario);
        entityManager.flush();
        entityManager.clear();

        var despues = ejecucionUseCase.obtenerEjecucion(v.id()).repuestos();
        assertEquals(LocalDate.of(2026, 6, 22), despues.get(0).proximoCambioFecha(), "la pieza propia pasa a 3 meses");
        assertEquals(LocalDate.of(2027, 3, 22), despues.get(1).proximoCambioFecha(), "el aceptado toma sus 12 meses");
        // Revisión 2026-12-22: guardar no lo confirma; sigue «Por revisar» hasta que el administrador lo confirme.
        assertTrue(despues.get(1).porRevisar());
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
    void elHallazgoQuedaSoloEnElEquipoDondeSeSenaloElProblema() {
        int año = calendario.anioActual();
        LocalDate hoy = calendario.hoy();
        // Visita con hallazgo que tocó los dos motores; el problema solo en las borneras del Motor 3.
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(hoy, "CON_HALLAZGOS", List.of(motores.getId()), List.of(
                new ElementoMarcadoRequest(motores.getId(), cableado.getId(), null, motor1.getId(), false, null),
                new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId(), true, "  Borne T2   recalentado ")),
                null, null), usuario);
        var marcas = v.elementos();
        assertTrue(marcas.stream().anyMatch(m -> m.equipoId().equals(motor3.getId()) && m.conHallazgo()
                && "Borne T2 recalentado".equals(m.hallazgoDetalle())), "se guarda dónde y qué, con el texto limpio");
        assertTrue(marcas.stream().noneMatch(m -> m.equipoId().equals(motor1.getId()) && m.conHallazgo()));

        HojaVidaEstacionResponse hv = hojaVidaUseCase.hojaVidaEstacion(ayalas.getId(), "ELECTRICO", año);
        assertEquals(HojaVidaEquipoFila.HALLAZGO_ABIERTO, estadoDe(hv, "Motor eléctrico 3"));
        assertEquals(HojaVidaEquipoFila.SIN_NOVEDAD, estadoDe(hv, "Motor eléctrico 1"), "el Motor 1 se revisó y estaba bien");
        assertEquals(1, hv.cifras().hallazgosAbiertos());

        HojaVidaEquipoResponse m3 = hojaVidaUseCase.hojaVidaEquipo(motor3.getId(), "ELECTRICO", año);
        assertTrue(m3.atencion().get(0).contains("en «Borneras de potencia»: Borne T2 recalentado"), m3.atencion().get(0));
        assertTrue(m3.elementos().stream().filter(e -> e.elementoId().equals(borneras.getId())).findFirst().orElseThrow().hallazgoAbierto());
        var historia = m3.elementos().stream().filter(e -> e.elementoId().equals(borneras.getId())).findFirst().orElseThrow().historia();
        assertTrue(historia.get(0).conHallazgo());
        assertEquals("Borne T2 recalentado", historia.get(0).hallazgoDetalle());

        // En las visitas del Motor 1 (revisado, sin problema) no dice «Hallazgo abierto», sino dónde fue.
        var visitasM1 = hojaVidaUseCase.visitasDeEquipo(motor1.getId(), "ELECTRICO", año, false, false, PageRequest.of(0, 20)).getContent();
        assertEquals("Hallazgo en otro equipo: Motor eléctrico 3", visitasM1.get(0).seguimiento());
        assertTrue(visitasM1.get(0).hallazgoEnOtroEquipo());
        assertTrue(hojaVidaUseCase.visitasDeEquipo(motor1.getId(), "ELECTRICO", año, true, false, PageRequest.of(0, 20)).isEmpty(),
                "«Solo con hallazgo» no muestra la visita en el Motor 1");
        assertEquals("Hallazgo abierto", hojaVidaUseCase.visitasDeEquipo(motor3.getId(), "ELECTRICO", año, true, false, PageRequest.of(0, 20))
                .getContent().get(0).seguimiento());

        // Sin decir dónde (móvil anterior): el hallazgo queda en todos los equipos de la visita, como antes.
        ejecucionUseCase.registrarEjecucion(visita(hoy, "CON_HALLAZGOS", List.of(motores.getId()), List.of(
                new ElementoMarcadoRequest(motores.getId(), cableado.getId(), null, motor1.getId())), null, null), usuario);
        assertEquals(HojaVidaEquipoFila.HALLAZGO_ABIERTO,
                estadoDe(hojaVidaUseCase.hojaVidaEstacion(ayalas.getId(), "ELECTRICO", año), "Motor eléctrico 1"));

        // En Conforme no queda nada señalado aunque el cliente lo mande.
        EjecucionResponse conforme = ejecucionUseCase.registrarEjecucion(visita(hoy, "CONFORME", List.of(motores.getId()), List.of(
                new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, motor3.getId(), true, "no debería quedar")),
                null, null), usuario);
        assertTrue(conforme.elementos().stream().noneMatch(m -> Boolean.TRUE.equals(m.conHallazgo()) || m.hallazgoDetalle() != null));
    }

    private static String estadoDe(HojaVidaEstacionResponse hv, String nombre) {
        return hv.equipos().stream().filter(f -> f.nombre().equals(nombre)).findFirst().orElseThrow().estado();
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
        // Componentes y preventivo del F18 salen del tipo del equipo (V61); la fila enlazada al terminal lleva su vida útil.
        var tipo = tiposEquipoUseCase.crear(new com.app.usochicamochabackend.substation.application.dto.TipoEquipoRequest(
                "Motor eléctrico", List.of(new com.app.usochicamochabackend.substation.application.dto.TipoEquipoRequest.Componente(
                        null, "M-01", "Bornera de potencia", "1")),
                List.of(new com.app.usochicamochabackend.substation.application.dto.TipoEquipoRequest.Preventivo(
                        null, "Cambio de terminales de la bornera", null, "Terminal de ojo 4/0", terminal.id()))), usuario);
        motor3.setTipoEquipo(entityManager.find(com.app.usochicamochabackend.substation.infrastructure.entity.TipoEquipoEntity.class, tipo.id()));
        motor3.setUbicacionManual("Copia magnética (Mantenimiento)");
        equipoRepository.saveAndFlush(motor3);
        // Hace 8 meses: el terminal (vida de 6) ya está por cambiar y el Motor 3 sale de primero, sea el mes que sea.
        LocalDate fecha = LocalDate.now().minusMonths(8);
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
            assertTrue(t.contains("Cambio de terminales de la bornera"), "preventivo del tipo");
            assertTrue(t.contains("Cada 6 meses"), "periodicidad: la vida útil del terminal");
            assertTrue(t.contains("Bornera de potencia"), "componentes del tipo");
            assertTrue(t.contains("Ubicación del manual: Copia magnética (Mantenimiento)"));
            assertTrue(t.contains("Código: F18-P01-M"), "código del formato como el original (decisión F1)");
            assertTrue(t.contains("Fecha:18-02-2015"));
            assertFalse(hoja.getMergedRegions().isEmpty());
            // Historial (plan 5.5): lo marcado con cualquier resultado (fue Conforme), las observaciones y el repuesto sin «próximo».
            assertTrue(t.contains("Borneras de potencia"), "elementos de la visita en la descripción, aunque fue Conforme");
            assertTrue(t.contains("Se cambia terminal y se reaprietan conexiones"));
            assertTrue(t.contains("Terminal de ojo 4/0 · 1 unidad"));
            assertFalse(t.contains("próximo"), "el próximo cambio va en el preventivo, no en el historial");
            // Observaciones sobre el estado: las horas leídas.
            assertTrue(t.contains("Horas: 1.240"));
            assertFalse(t.contains("OBSERVACIONES SOBRE EL ESTADO"), "la tabla de observaciones va sin título, como el original");
            // Eléctrico no tiene conjuntos por par: una sola columna, sin «SUBSISTEMA».
            assertFalse(t.contains("SUBSISTEMA"));
        }
        assertEquals("hoja_vida_ayalas_electrico_f18", exportacion.nombreArchivo(p, true));
        // Desde la ventana de un equipo: el archivo dice de cuál.
        PeticionReporte uno = new PeticionReporte(null, Map.of("estacionId", ayalas.getId().toString(), "disciplina", "ELECTRICO",
                "equipoId", motor3.getId().toString()), null, "admin");
        assertEquals("hoja_vida_ayalas_motor_electrico_3_electrico", exportacion.nombreArchivo(uno, false));

        // La portada del archivo de un equipo trae sus cifras, no las de la estación: el Motor 1 no tiene visitas.
        ejecucionUseCase.registrarEjecucion(visita(fecha, "CON_HALLAZGOS", List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), cableado.getId(), null, motor3.getId())), null, null), usuario);
        PeticionReporte motor1Solo = new PeticionReporte(null, Map.of("estacionId", ayalas.getId().toString(), "disciplina", "ELECTRICO",
                "anio", String.valueOf(fecha.getYear()), "equipoId", motor1.getId().toString()), null, "supervisor");
        try (LibroExcel libro = new LibroExcel("Hoja de vida", "supervisor", Periodo.todo())) {
            exportacion.llenarSistema(libro, motor1Solo);
            try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(libro.bytes()))) {
                Sheet resumen = wb.getSheet("Resumen");
                assertEquals(0, cifra(resumen, "Visitas " + fecha.getYear()), "el Motor 1 no tiene visitas (la estación sí, 2)");
                assertEquals(0, cifra(resumen, "Hallazgos abiertos"), "el hallazgo es del Motor 3");
                assertEquals(1, cifra(resumen, "Equipos"));
            }
        }
    }

    @Test
    void elF18CargaLaEstacionUnaSolaVezSinImportarCuantosEquiposTenga() throws Exception {
        RepuestoResponse terminal = terminalCadaSeisMeses();
        LocalDate fecha = LocalDate.of(calendario.anioActual(), 1, 15);
        java.util.function.IntConsumer conVisita = n -> {
            for (int i = 0; i < n; i++) {
                EquipoEntity m = equipo("Motor extra " + UUID.randomUUID());
                ejecucionUseCase.registrarEjecucion(visita(fecha, i % 2 == 0 ? "CONFORME" : "CON_HALLAZGOS", List.of(motores.getId()),
                        List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, m.getId())),
                        List.of(new RepuestoVisitaRequest(m.getId(), motores.getId(), borneras.getId(), terminal.id(), null, null, BigDecimal.ONE)),
                        List.of(new LecturaHorasRequest(m.getId(), 100 + i))), usuario);
            }
        };
        PeticionReporte p = new PeticionReporte(null, Map.of("estacionId", ayalas.getId().toString(),
                "disciplina", "ELECTRICO", "anio", String.valueOf(fecha.getYear())), null, "supervisor");

        conVisita.accept(3);
        long conPocos = consultasDelF18(p);
        conVisita.accept(10);
        long conMuchos = consultasDelF18(p);
        assertTrue(conMuchos <= conPocos + 3,
                "con 10 equipos más el F18 no debe hacer una consulta por equipo: " + conPocos + " → " + conMuchos);
    }

    /** Consultas a la base que hace el F18 de la estación, con la sesión vacía (como una descarga real). */
    private long consultasDelF18(PeticionReporte p) throws Exception {
        entityManager.flush();
        entityManager.clear();
        var estadisticas = entityManager.getEntityManagerFactory()
                .unwrap(org.hibernate.SessionFactory.class).getStatistics();
        estadisticas.setStatisticsEnabled(true);
        estadisticas.clear();
        try (LibroExcel libro = new LibroExcel("Hoja de vida F18", "supervisor", Periodo.todo())) {
            exportacion.llenarF18(libro, p);
        }
        long consultas = estadisticas.getPrepareStatementCount();
        estadisticas.setStatisticsEnabled(false);
        return consultas;
    }

    /** El número al lado de una cifra de la portada. */
    private static int cifra(Sheet hoja, String etiqueta) {
        for (var fila : hoja) {
            for (var celda : fila) {
                var valor = fila.getCell(celda.getColumnIndex() + 1);
                // «Equipos» también es un filtro («Equipos | Motor eléctrico 1»): vale la fila con número.
                String v = valor == null ? "" : valor.toString().trim().replace(".0", "");
                if (etiqueta.equals(celda.toString().trim()) && v.matches("\\d+")) {
                    return Integer.parseInt(v);
                }
            }
        }
        throw new AssertionError("No está la cifra «" + etiqueta + "»");
    }

    private static String texto(Sheet hoja) {
        StringBuilder sb = new StringBuilder();
        hoja.forEach(r -> r.forEach(c -> sb.append(c.toString()).append('\n')));
        return sb.toString();
    }
}
