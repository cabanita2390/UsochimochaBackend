package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest;
import com.app.usochicamochabackend.substation.application.dto.ElementoDeConjuntoResponse;
import com.app.usochicamochabackend.substation.application.dto.EquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.EquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoRequest;
import com.app.usochicamochabackend.substation.application.dto.ItemCatalogoResponse;
import com.app.usochicamochabackend.substation.application.dto.PasarATipoRequest;
import com.app.usochicamochabackend.substation.application.dto.PasarATipoResponse;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.TipoEquipoResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationCatalogAdminUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationEquiposUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationTiposEquipoUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.DisciplinaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EquipoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.MedidaRepository;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tipo de equipo como plantilla (V74): casillas por disciplina, proyección en los conjuntos, excepciones y asistente. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PlantillaTiposIntegrationTest {

    @MockitoBean
    private com.app.usochicamochabackend.substation.application.port.SubstationEventosPort eventos;

    @Autowired private SubstationTiposEquipoUseCase tiposUseCase;
    @Autowired private SubstationCatalogAdminUseCase catalogAdminUseCase;
    @Autowired private SubstationEquiposUseCase equiposUseCase;
    @Autowired private com.app.usochicamochabackend.substation.application.port.SubstationPiezasEquipoUseCase piezasUseCase;
    @Autowired private CatalogoElementos catalogoElementos;
    @Autowired private CatalogoEquipos catalogoEquipos;
    @Autowired private ExportacionHojaVidaService exportacion;
    @Autowired private com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoRepository conjuntoRepository;
    @Autowired private UserRepositoryJpa userRepositoryJpa;
    @Autowired private DisciplinaRepository disciplinaRepository;
    @Autowired private EstacionRepository estacionRepository;
    @Autowired private EquipoRepository equipoRepository;
    @Autowired private ConjuntoElementoRepository conjuntoElementoRepository;
    @Autowired private MedidaRepository medidaRepository;

    private UserPrincipal usuario;
    private EstacionEntity ayalas;
    private ItemCatalogoResponse motores;   // Eléctrico
    private ItemCatalogoResponse motor;     // Electromecánico
    private ItemCatalogoResponse linea;     // Electromecánico, por par

    @BeforeEach
    void setUp() {
        UserEntity user = userRepositoryJpa.save(UserEntity.builder()
                .username("admin.plantilla").fullName("Administrador").email("plantilla@example.com")
                .role("ADMIN").password("x").status(true).build());
        usuario = new UserPrincipal(user.getId(), user.getUsername());
        disciplinaRepository.save(DisciplinaEntity.builder().capturaMovil(true).codigo("ELECTRICO").nombre("Eléctrico")
                .conjuntos(DisciplinaEntity.CONJUNTOS_OBLIGATORIO).usaElementos(true).usaEquipos(true).usaRepuestos(true).build());
        disciplinaRepository.save(DisciplinaEntity.builder().capturaMovil(true).codigo("ELECTROMECANICO").nombre("Electromecánico")
                .conjuntos(DisciplinaEntity.CONJUNTOS_OBLIGATORIO).usaElementos(true).usaEquipos(true).usaRepuestos(true).build());
        ayalas = estacionRepository.save(EstacionEntity.builder()
                .nombre("Ayalas").tipo("BOMBEO").frecuenciaBase("TRIMESTRAL").status(true).build());
        motores = catalogAdminUseCase.crearConjunto(new ItemCatalogoRequest("Motores", "ELECTRICO", null, true, true), usuario);
        motor = catalogAdminUseCase.crearConjunto(new ItemCatalogoRequest("Motor", "ELECTROMECANICO", null), usuario);
        linea = catalogAdminUseCase.crearConjunto(new ItemCatalogoRequest("Conjunto Motor-Bomba", "ELECTROMECANICO", null,
                true, true, null, true), usuario);
        // Lo propio del conjunto eléctrico (lo de siempre): Rodamientos y Bornera.
        catalogAdminUseCase.guardarElementosConjunto(motores.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(null, "Rodamientos", false, List.of()),
                new ConjuntoElementosRequest.Item(null, "Bornera", false, List.of()))), usuario);
    }

    /** «Motor WEG 150 HP»: Rodamientos en las dos disciplinas, Devanado solo en Eléctrico, Sello solo en Electromecánico. */
    private TipoEquipoResponse motorWeg() {
        return tiposUseCase.crear(new TipoEquipoRequest("Motor WEG 150 HP", List.of(
                new TipoEquipoRequest.Componente(null, "M-01", "Rodamientos", "2", List.of("ELECTRICO", "ELECTROMECANICO"),
                        false, false, null, 20000, List.of(new ConjuntoElementosRequest.RepuestoItem(null, "6313-C3", null, null, 20000)),
                        List.of(new TipoEquipoRequest.Medida("ELECTROMECANICO", "Temperatura", "NUMERO", "°C", BigDecimal.ZERO,
                                new BigDecimal("90"), true, null, null))),
                new TipoEquipoRequest.Componente(null, null, "Devanado", "1", List.of("ELECTRICO"), true, false, null, null,
                        List.of(), List.of()),
                new TipoEquipoRequest.Componente(null, null, "Sello mecánico", "1", List.of("ELECTROMECANICO"), false, false,
                        12, null, List.of(), List.of()),
                new TipoEquipoRequest.Componente(null, null, "Placa", "1", List.of(), null, null, null, null, null, null)),
                List.of(), null, null), usuario);
    }

    private EquipoResponse motor1(Long tipoId) {
        return equiposUseCase.crearEquipo(new EquipoRequest(ayalas.getId(), motores.id(), "Motor 1", null, null, null, null,
                null, null, null, null, null, null, null, List.of(motor.id()), null, null, tipoId, null, null), usuario);
    }

    private List<ElementoDeConjuntoResponse> paraEquipo(ItemCatalogoResponse conjunto, Long equipoId) {
        EquipoEntity equipo = equipoId == null ? null : equipoRepository.findById(equipoId).orElseThrow();
        return catalogoElementos.paraEquipo(conjuntoRepository.findById(conjunto.id()).orElseThrow(), equipo);
    }

    private static List<String> nombres(List<ElementoDeConjuntoResponse> elementos) {
        return elementos.stream().map(ElementoDeConjuntoResponse::nombre).toList();
    }

    @Test
    void cadaDisciplinaVeSoloLosComponentesMarcadosParaElla() {
        TipoEquipoResponse t = motorWeg();
        EquipoResponse m1 = motor1(t.id());

        // Eléctrico: solo lo del tipo marcado para Eléctrico. Lo propio del conjunto (Bornera) es de los equipos sin tipo.
        List<ElementoDeConjuntoResponse> electrico = paraEquipo(motores, m1.id());
        assertEquals(List.of("Rodamientos", "Devanado"), nombres(electrico));
        assertEquals(t.id(), electrico.get(0).tipoEquipoId(), "Rodamientos viene del tipo");
        assertTrue(electrico.get(1).pideDetalle());
        // Electromecánico: Rodamientos con su medida y Sello; nunca Devanado ni la Placa (sin casillas, solo F18).
        List<ElementoDeConjuntoResponse> em = paraEquipo(motor, m1.id());
        assertEquals(List.of("Rodamientos", "Sello mecánico"), nombres(em));
        assertEquals(List.of("Temperatura"), em.get(0).medidas().stream().map(x -> x.nombre()).toList());
        assertEquals(12, em.get(1).vidaUtilMeses());
        // Los repuestos del componente son una sola lista para las dos disciplinas.
        assertEquals(electrico.get(0).listaRepuestosId(), em.get(0).listaRepuestosId());
        assertEquals(List.of("6313-C3"), em.get(0).repuestos().stream().map(x -> x.nombre()).toList());
        assertEquals(20000, em.get(0).vidaUtilHoras());

        // Un equipo sin tipo (o la app anterior) ve solo lo propio del conjunto.
        assertEquals(List.of("Rodamientos", "Bornera"), nombres(paraEquipo(motores, null)));
        assertEquals(List.of("Rodamientos", "Bornera"), nombres(catalogAdminUseCase.listarConjuntos("ELECTRICO", false)
                .get(0).elementos()), "Sin conTipos la lista es la de siempre");
        assertEquals(4, catalogAdminUseCase.listarConjuntos("ELECTRICO", false, true, true).get(0).elementos().size(),
                "Con conTipos van también las filas del tipo");
        // El tipo dice dónde se ve.
        TipoEquipoResponse leido = tiposUseCase.porIds(List.of(t.id())).get(t.id());
        assertEquals(List.of("Motor", "Motores"), leido.usadoEn().stream().map(TipoEquipoResponse.UsadoEn::conjuntoNombre).sorted().toList());
        assertTrue(leido.componentes().get(0).seCambia());
        assertFalse(leido.componentes().get(1).seCambia());
    }

    @Test
    void lasExcepcionesDelEquipoQuitanComponentes() {
        TipoEquipoResponse t = motorWeg();
        EquipoResponse m1 = motor1(t.id());
        Long devanado = t.componentes().get(1).id();
        EquipoResponse sinDevanado = equiposUseCase.actualizarEquipo(m1.id(), new EquipoRequest(ayalas.getId(), motores.id(),
                "Motor 1", null, null, null, null, null, null, null, null, null, null, null, List.of(motor.id()), null, null,
                null, null, List.of(devanado)), usuario);
        assertEquals(List.of(devanado), sinDevanado.componentesQuitados());
        assertEquals(List.of("Rodamientos"), nombres(paraEquipo(motores, m1.id())));

        // Un componente que no es de su tipo no vale.
        ResponseStatusException ajeno = assertThrows(ResponseStatusException.class, () -> equiposUseCase.actualizarEquipo(
                m1.id(), new EquipoRequest(ayalas.getId(), motores.id(), "Motor 1", null, null, null, null, null, null, null,
                        null, null, null, null, null, null, null, null, null, List.of(999_999L)), usuario));
        assertEquals(HttpStatus.BAD_REQUEST, ajeno.getStatusCode());
    }

    @Test
    void cambiarLaPlantillaSeVeEnTodosSusEquiposYSinEquiposSeRecoge() {
        TipoEquipoResponse t = motorWeg();
        EquipoResponse m1 = motor1(t.id());
        // Se desmarca Eléctrico en Rodamientos: en Eléctrico deja de preguntarse (no vuelve el propio del conjunto).
        var rod = t.componentes().get(0);
        TipoEquipoResponse editado = tiposUseCase.actualizar(t.id(), new TipoEquipoRequest("Motor WEG 150 HP", List.of(
                new TipoEquipoRequest.Componente(rod.id(), rod.codigo(), rod.descripcion(), rod.cantidad(),
                        List.of("ELECTROMECANICO"), null, null, null, null, null, null),
                new TipoEquipoRequest.Componente(t.componentes().get(1).id(), null, "Devanado", "1"),
                new TipoEquipoRequest.Componente(t.componentes().get(2).id(), null, "Sello mecánico", "1"),
                new TipoEquipoRequest.Componente(t.componentes().get(3).id(), null, "Placa", "1")),
                null, null, t.version()), usuario);
        List<ElementoDeConjuntoResponse> electrico = paraEquipo(motores, m1.id());
        assertEquals(List.of("Devanado"), nombres(electrico));
        assertEquals(List.of("6313-C3"), paraEquipo(motor, m1.id()).get(0).repuestos().stream().map(x -> x.nombre()).toList(),
                "Los repuestos no se tocan si no vienen");

        // Con la versión vieja, 409 en vez de pisar.
        ResponseStatusException vieja = assertThrows(ResponseStatusException.class, () -> tiposUseCase.actualizar(t.id(),
                new TipoEquipoRequest("Motor WEG 150 HP", null, null, null, t.version()), usuario));
        assertEquals(HttpStatus.CONFLICT, vieja.getStatusCode());

        // El equipo deja el tipo: sus filas se quitan de los conjuntos (no se borran).
        equiposUseCase.actualizarEquipo(m1.id(), new EquipoRequest(ayalas.getId(), motores.id(), "Motor 1", null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, 0L, null, null), usuario);
        assertTrue(conjuntoElementoRepository.findByTipoEquipo_Id(t.id()).stream().noneMatch(ConjuntoElementoEntity::getStatus));
        assertEquals(editado.version(), tiposUseCase.porIds(List.of(t.id())).get(t.id()).version());
    }

    @Test
    void guardarElConjuntoNoTocaLoQueVieneDelTipo() {
        TipoEquipoResponse t = motorWeg();
        EquipoResponse m1 = motor1(t.id());
        catalogAdminUseCase.guardarElementosConjunto(motores.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(null, "Bornera", false, List.of()))), usuario);
        assertEquals(List.of("Rodamientos", "Devanado"), nombres(paraEquipo(motores, m1.id())));
    }

    @Test
    void enUnParElTipoVaAlEquipoDeSuRolConSuNombre() {
        TipoEquipoResponse bomba = tiposUseCase.crear(new TipoEquipoRequest("Bomba Ruhrpumpen", List.of(
                new TipoEquipoRequest.Componente(null, null, "Rodamientos", "2", List.of("ELECTROMECANICO"), false, false,
                        null, null, List.of(), List.of())), List.of(), "BOMBA", null), usuario);
        catalogAdminUseCase.actualizarConjunto(linea.id(), new ItemCatalogoRequest("Conjunto Motor-Bomba", "ELECTROMECANICO",
                null, null, null, null, null, null, bomba.id()), usuario);
        ConjuntoElementoEntity fila = conjuntoElementoRepository.findByTipoEquipo_Id(bomba.id()).get(0);
        assertEquals("Rodamientos de la bomba", fila.getElemento().getNombre());
        assertEquals(ConjuntoElementoEntity.DESTINO_BOMBA, fila.getDestino());
    }

    @Test
    void laLineaNuevaDeUnParNaceConElTipoPorDefectoDeCadaPapel() {
        TipoEquipoResponse motorTipo = tiposUseCase.crear(new TipoEquipoRequest("Motor línea", List.of(
                new TipoEquipoRequest.Componente(null, null, "Rodamientos", "2", List.of("ELECTROMECANICO"), false, false,
                        null, null, List.of(), List.of())), List.of(), "MOTOR", null), usuario);
        TipoEquipoResponse bombaTipo = tiposUseCase.crear(new TipoEquipoRequest("Bomba línea", List.of(
                new TipoEquipoRequest.Componente(null, null, "Impulsor", "1", List.of("ELECTROMECANICO"), false, false,
                        null, null, List.of(), List.of())), List.of(), "BOMBA", null), usuario);
        ItemCatalogoResponse guardado = catalogAdminUseCase.actualizarConjunto(linea.id(), new ItemCatalogoRequest(
                "Conjunto Motor-Bomba", "ELECTROMECANICO", null, null, null, null, null, motorTipo.id(), bombaTipo.id()), usuario);
        assertEquals(motorTipo.id(), guardado.tipoEquipoId());
        assertEquals(bombaTipo.id(), guardado.tipoEquipoBombaId());

        var conjunto = conjuntoRepository.findById(linea.id()).orElseThrow();
        catalogoEquipos.paraPar(ayalas, conjunto, null, null, null, conjunto.getDisciplina(), false);
        List<EquipoEntity> nacidos = equipoRepository.activosEnConjunto(ayalas.getId(), linea.id());
        assertEquals(2, nacidos.size());
        for (EquipoEntity e : nacidos) {
            Long esperado = EquipoEntity.ROL_MOTOR.equals(e.getRolPar()) ? motorTipo.id() : bombaTipo.id();
            assertEquals(esperado, e.getTipoEquipo().getId(), e.getNombre());
        }
        // A cada uno se le pregunta lo de su tipo, con el nombre de su parte.
        EquipoEntity bombaNacida = nacidos.stream().filter(e -> EquipoEntity.ROL_BOMBA.equals(e.getRolPar())).findFirst().orElseThrow();
        assertTrue(nombres(paraEquipo(linea, bombaNacida.getId())).contains("Impulsor de la bomba"));
        assertFalse(nombres(paraEquipo(linea, bombaNacida.getId())).contains("Rodamientos del motor"));
    }

    @Test
    void aCadaValvulaSeLePreguntaSoloSuClaseYElF18QuedaComoElPapel() throws Exception {
        // Revisión contra los Excel 2026-12-24: calificar una válvula de control obligaba a calificar también las mariposas.
        ItemCatalogoResponse valvulas = catalogAdminUseCase.crearConjunto(new ItemCatalogoRequest("Válvulas", "ELECTROMECANICO",
                "VALVULA", true, false), usuario);
        catalogAdminUseCase.guardarElementosConjunto(valvulas.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(null, "Válvulas de control", false, List.of()),
                new ConjuntoElementosRequest.Item(null, "Válvulas mariposa", false, List.of()))), usuario);
        TipoEquipoResponse mariposa = tiposUseCase.crear(new TipoEquipoRequest("Válvula mariposa", List.of(
                new TipoEquipoRequest.Componente(null, null, "Junta inferior", "1"),
                soloVisita(null, "Válvulas mariposa", List.of("ELECTROMECANICO"))), List.of(), "VALVULA", null), usuario);
        assertEquals(List.of(true, false), mariposa.componentes().stream().map(TipoEquipoResponse.Componente::saleEnF18).toList());
        EquipoResponse m = valvula(valvulas, "Mariposa 1", mariposa.id());
        EquipoResponse control = valvula(valvulas, "Control 1", null);

        assertEquals(List.of("Válvulas mariposa"), nombres(paraEquipo(valvulas, m.id())));
        assertEquals(List.of("Válvulas de control", "Válvulas mariposa"), nombres(paraEquipo(valvulas, control.id())),
                "sin tipo, lo del conjunto");

        var p = new com.app.usochicamochabackend.common.excel.reporte.PeticionReporte(null, java.util.Map.of(
                "estacionId", ayalas.getId().toString(), "disciplina", "ELECTROMECANICO", "equipoId", m.id().toString()),
                null, "supervisor");
        String f18 = "";
        try (var libro = new com.app.usochicamochabackend.common.excel.LibroExcel("F18", "supervisor",
                com.app.usochicamochabackend.common.excel.Periodo.todo())) {
            exportacion.llenarF18(libro, p);
            try (var wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(libro.bytes()))) {
                StringBuilder t = new StringBuilder();
                wb.getSheet("AYALAS").forEach(fila -> fila.forEach(c -> t.append(c).append('\n')));
                f18 = t.toString();
            }
        }
        assertTrue(f18.contains("Junta inferior"), "la pieza del papel");
        assertFalse(f18.contains("Válvulas mariposa"), "la válvula entera no es una pieza suya");

        // Un cliente anterior (sin el dato) no lo cambia; la copia lo conserva.
        TipoEquipoResponse otra = tiposUseCase.actualizar(mariposa.id(), new TipoEquipoRequest("Válvula mariposa",
                mariposa.componentes().stream().map(c -> new TipoEquipoRequest.Componente(c.id(), c.codigo(), c.descripcion(),
                        c.cantidad())).toList(), null), usuario);
        assertEquals(List.of(true, false), otra.componentes().stream().map(TipoEquipoResponse.Componente::saleEnF18).toList());
        assertEquals(List.of(true, false), tiposUseCase.duplicar(mariposa.id(), usuario).componentes().stream()
                .map(TipoEquipoResponse.Componente::saleEnF18).toList());

        // Ni en el F18 ni en una visita: no se vería en ningún lado.
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> tiposUseCase.crear(new TipoEquipoRequest(
                "Válvula mal", List.of(soloVisita(null, "Nada", List.of())), List.of(), "VALVULA", null), usuario));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
    }

    private static TipoEquipoRequest.Componente soloVisita(Long id, String nombre, List<String> disciplinas) {
        return new TipoEquipoRequest.Componente(id, null, nombre, null, disciplinas, false, false, null, null, List.of(),
                List.of(), false);
    }

    private EquipoResponse valvula(ItemCatalogoResponse conjunto, String nombre, Long tipoId) {
        return equiposUseCase.crearEquipo(new EquipoRequest(ayalas.getId(), conjunto.id(), nombre, null, null, null, null,
                null, null, null, null, null, null, null, List.of(), null, null, tipoId, null, null), usuario);
    }

    @Test
    void alCrearUnConjuntoSeGuardaSuTipoPorDefecto() {
        // Prueba conjunta 2026-12-23: el tipo elegido al crear el conjunto se perdía; solo quedaba al editarlo.
        TipoEquipoResponse valvula = tiposUseCase.crear(new TipoEquipoRequest("Válvula de control", List.of(
                new TipoEquipoRequest.Componente(null, null, "Piloto", "1", List.of("ELECTROMECANICO"), false, false,
                        null, null, List.of(), List.of())), List.of(), "VALVULA", null), usuario);
        ItemCatalogoResponse creado = catalogAdminUseCase.crearConjunto(new ItemCatalogoRequest("Válvulas nuevas",
                "ELECTROMECANICO", "VALVULA", true, false, null, false, valvula.id(), null), usuario);
        assertEquals(valvula.id(), creado.tipoEquipoId());
        assertEquals(valvula.id(), conjuntoRepository.findById(creado.id()).orElseThrow().getTipoEquipo().getId());
        assertTrue(conjuntoElementoRepository.findByTipoEquipo_Id(valvula.id()).stream()
                .anyMatch(f -> f.getConjunto().getId().equals(creado.id())), "sus componentes ya se ven en el conjunto");

        TipoEquipoResponse motorTipo = tiposUseCase.crear(new TipoEquipoRequest("Motor nuevo par", List.of(), List.of(),
                "MOTOR", null), usuario);
        TipoEquipoResponse bombaTipo = tiposUseCase.crear(new TipoEquipoRequest("Bomba nuevo par", List.of(), List.of(),
                "BOMBA", null), usuario);
        ItemCatalogoResponse par = catalogAdminUseCase.crearConjunto(new ItemCatalogoRequest("Par nuevo", "ELECTROMECANICO",
                "BOMBA", null, false, null, true, motorTipo.id(), bombaTipo.id()), usuario);
        assertEquals(motorTipo.id(), par.tipoEquipoId());
        assertEquals(bombaTipo.id(), par.tipoEquipoBombaId());
        // En un par, el del motor debe tener rol Motor: no se crea.
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> catalogAdminUseCase.crearConjunto(
                new ItemCatalogoRequest("Par mal", "ELECTROMECANICO", "BOMBA", null, false, null, true, bombaTipo.id(), null),
                usuario));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        assertTrue(conjuntoRepository.findAll().stream().noneMatch(c -> "Par mal".equals(c.getNombre())));
    }

    @Test
    void enUnParElTipoPorDefectoDebeTenerElRolDeSuParte() {
        TipoEquipoResponse bombaTipo = tiposUseCase.crear(new TipoEquipoRequest("Bomba línea", List.of(), List.of(), "BOMBA",
                null), usuario);
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> catalogAdminUseCase.actualizarConjunto(
                linea.id(), new ItemCatalogoRequest("Conjunto Motor-Bomba", "ELECTROMECANICO", null, null, null, null, null,
                        bombaTipo.id(), null), usuario));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        catalogAdminUseCase.actualizarConjunto(linea.id(), new ItemCatalogoRequest("Conjunto Motor-Bomba", "ELECTROMECANICO",
                null, null, null, null, null, null, bombaTipo.id()), usuario);
        // Ya es el de la bomba: no puede pasar a otro rol.
        assertThrows(ResponseStatusException.class, () -> tiposUseCase.actualizar(bombaTipo.id(), new TipoEquipoRequest(
                "Bomba línea", null, null, "MOTOR", null), usuario));
        // Fuera del par no hay tipo de la bomba.
        ItemCatalogoResponse suelto = catalogAdminUseCase.actualizarConjunto(motor.id(), new ItemCatalogoRequest("Motor",
                "ELECTROMECANICO", null, null, null, null, null, null, bombaTipo.id()), usuario);
        assertNull(suelto.tipoEquipoBombaId());
    }

    @Test
    void elAsistentePasaLosElementosDelConjuntoATipoYLosDejaEnElConjunto() {
        catalogAdminUseCase.guardarElementosConjunto(motor.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(null, "Rodamientos", false, List.of(
                        new ConjuntoElementosRequest.RepuestoItem(null, "6316-C3", null, null, 15000))),
                new ConjuntoElementosRequest.Item(null, "Sello", false, List.of()))), usuario);
        EquipoResponse m1 = motor1(null);

        PasarATipoResponse vista = tiposUseCase.pasarATipo(new PasarATipoRequest(List.of(motores.id(), motor.id()),
                "Motor genérico", null, null, null, false, true), usuario);
        assertTrue(vista.simulado());
        assertTrue(tiposUseCase.listar(false).isEmpty(), "Simular no guarda nada");
        // Rodamientos está en las dos disciplinas: un componente con las dos casillas.
        var rod = vista.componentes().stream().filter(c -> c.nombre().equals("Rodamientos")).findFirst().orElseThrow();
        assertEquals(List.of("ELECTRICO", "ELECTROMECANICO"), rod.disciplinas());
        assertEquals(1, rod.repuestos());
        assertEquals(List.of("Motor 1 (Ayalas)"), vista.equipos());

        PasarATipoResponse hecho = tiposUseCase.pasarATipo(new PasarATipoRequest(List.of(motores.id(), motor.id()),
                "Motor genérico", null, null, null, true, false), usuario);
        assertFalse(hecho.simulado());
        assertEquals(hecho.tipo().id(), equipoRepository.findById(m1.id()).orElseThrow().getTipoEquipo().getId());
        // Para el equipo, lo de su tipo; para la app anterior, lo del conjunto sigue ahí (D5).
        assertEquals(List.of("Rodamientos", "Bornera"), nombres(paraEquipo(motores, m1.id())));
        assertTrue(paraEquipo(motores, m1.id()).stream().allMatch(e -> hecho.tipo().id().equals(e.tipoEquipoId())));
        assertEquals(List.of("Rodamientos", "Bornera"), nombres(catalogAdminUseCase.listarConjuntos("ELECTRICO", false)
                .get(0).elementos()));
        assertEquals(hecho.tipo().id(), catalogAdminUseCase.listarConjuntos("ELECTRICO", false).get(0).tipoEquipoId(),
                "porDefecto: los equipos que nazcan en la primera visita son de este tipo");

        ResponseStatusException repetido = assertThrows(ResponseStatusException.class, () -> tiposUseCase.pasarATipo(
                new PasarATipoRequest(List.of(motores.id()), "motor GENÉRICO", null, null, null, false, true), usuario));
        assertEquals(HttpStatus.CONFLICT, repetido.getStatusCode());
    }

    /** Prueba del tipo al límite (2026-12-23): el asistente dice qué equipos no toman el tipo y por qué. */
    @Test
    void elAsistenteDiceQueEquiposNoTomanElTipo() {
        catalogAdminUseCase.guardarElementosConjunto(motor.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(null, "Sello", false, List.of()))), usuario);
        TipoEquipoResponse weg = motorWeg();
        motor1(weg.id());
        PasarATipoResponse vista = tiposUseCase.pasarATipo(new PasarATipoRequest(List.of(motores.id(), motor.id()),
                "Motor genérico", null, null, null, false, true), usuario);
        assertEquals(List.of(), vista.equipos());
        assertEquals(List.of("Motor 1 (Ayalas): ya es «" + weg.nombre() + "»"), vista.equiposQueNoLoToman());
    }

    @Test
    void lasMedidasDelTipoSeCopianYSeQuitanSinBorrarse() {
        TipoEquipoResponse t = motorWeg();
        EquipoResponse m1 = motor1(t.id());
        var rod = t.componentes().get(0);
        Long fila = conjuntoElementoRepository.findByTipoEquipo_Id(t.id()).stream()
                .filter(x -> x.getConjunto().getId().equals(motor.id())).findFirst().orElseThrow().getId();
        assertEquals(1, medidaRepository.findByConjuntoElemento_IdOrderByOrdenAscIdAsc(fila).size());
        tiposUseCase.actualizar(t.id(), new TipoEquipoRequest("Motor WEG 150 HP", List.of(
                new TipoEquipoRequest.Componente(rod.id(), rod.codigo(), rod.descripcion(), rod.cantidad(), null, null, null,
                        null, null, null, List.of())), null, null, null), usuario);
        assertTrue(paraEquipo(motor, m1.id()).get(0).medidas().isEmpty());
        assertFalse(medidaRepository.findByConjuntoElemento_IdOrderByOrdenAscIdAsc(fila).get(0).getStatus(),
                "La medida quitada queda para el historial");

        // Una medida en una disciplina donde el componente no aparece no vale.
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> tiposUseCase.actualizar(t.id(),
                new TipoEquipoRequest("Motor WEG 150 HP", List.of(new TipoEquipoRequest.Componente(rod.id(), null, "Rodamientos",
                        "2", List.of("ELECTRICO"), null, null, null, null, null,
                        List.of(new TipoEquipoRequest.Medida("ELECTROMECANICO", "Vibración", "NUMERO", null, null, null, null,
                                null, null)))), null, null, null), usuario));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
    }

    // ---- Una sola fuente por equipo (2026-12-24) ----

    private TipoEquipoResponse tipo(String nombre, String rol, String... componentes) {
        return tiposUseCase.crear(new TipoEquipoRequest(nombre, java.util.Arrays.stream(componentes)
                .map(c -> new TipoEquipoRequest.Componente(null, null, c, "1", List.of("ELECTROMECANICO"), false, false, null,
                        null, List.of(), List.of())).toList(), List.of(), rol, null), usuario);
    }

    private ConjuntoElementosRequest.Item dePar(String nombre, String destino) {
        return new ConjuntoElementosRequest.Item(null, nombre, false, List.of(), null, null, List.of(), destino, false, null);
    }

    private EquipoEntity delPar(String rol) {
        return equipoRepository.activosEnConjunto(ayalas.getId(), linea.id()).stream()
                .filter(e -> rol.equals(e.getRolPar())).findFirst().orElseThrow();
    }

    @Test
    void quitarTodosLosComponentesNoHaceVolverLosDelConjunto() {
        TipoEquipoResponse t = motorWeg();
        EquipoResponse m1 = motor1(t.id());
        equiposUseCase.actualizarEquipo(m1.id(), new EquipoRequest(ayalas.getId(), motores.id(), "Motor 1", null, null, null,
                null, null, null, null, null, null, null, null, List.of(motor.id()), null, null, null, null,
                List.of(t.componentes().get(0).id(), t.componentes().get(1).id())), usuario);
        assertEquals(List.of(), nombres(paraEquipo(motores, m1.id())));
    }

    @Test
    void enUnParCadaEquipoTieneLoSuyoSinRepetirLoDeSuTipo() {
        catalogAdminUseCase.guardarElementosConjunto(linea.id(), new ConjuntoElementosRequest(List.of(
                dePar("Rodamientos", "AMBOS"), dePar("Empaque", "AMBOS"), dePar("Motor eléctrico", "MOTOR"),
                dePar("Sello mecánico", "BOMBA"))), usuario);
        TipoEquipoResponse deMotor = tipo("Motor línea", "MOTOR", "Rodamientos", "Tapa");
        catalogAdminUseCase.actualizarConjunto(linea.id(), new ItemCatalogoRequest("Conjunto Motor-Bomba", "ELECTROMECANICO",
                null, null, null, null, null, deMotor.id(), null), usuario);
        var conjunto = conjuntoRepository.findById(linea.id()).orElseThrow();
        List<EquipoEntity> par = catalogoEquipos.paraPar(ayalas, conjunto, null, null, null, conjunto.getDisciplina(), false);
        EquipoEntity m = delPar(EquipoEntity.ROL_MOTOR);
        EquipoEntity b = delPar(EquipoEntity.ROL_BOMBA);

        assertEquals(java.util.Set.of("Empaque", "Rodamientos del motor", "Tapa del motor"),
                java.util.Set.copyOf(nombres(paraEquipo(linea, m.getId()))));
        assertEquals(java.util.Set.of("Rodamientos", "Empaque", "Sello mecánico"),
                java.util.Set.copyOf(nombres(paraEquipo(linea, b.getId()))));

        // «Rodamientos» del conjunto con «Los dos» va solo a la bomba; «Empaque», a los dos.
        ElementoDeConjuntoResponse rod = paraEquipo(linea, b.getId()).stream()
                .filter(e -> e.nombre().equals("Rodamientos")).findFirst().orElseThrow();
        ElementoDeConjuntoResponse emp = paraEquipo(linea, b.getId()).stream()
                .filter(e -> e.nombre().equals("Empaque")).findFirst().orElseThrow();
        assertEquals(List.of(b.getId()), catalogoElementos.losQueLoLlevan(conjunto, elemento(rod.id()), par).stream()
                .map(EquipoEntity::getId).toList());
        assertEquals(2, catalogoElementos.losQueLoLlevan(conjunto, elemento(emp.id()), par).size());
    }

    private com.app.usochicamochabackend.substation.infrastructure.entity.ElementoEntity elemento(Long id) {
        return conjuntoElementoRepository.findAll().stream().map(ConjuntoElementoEntity::getElemento)
                .filter(e -> e.getId().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void loQueElTipoYaTraeSeReconoceAunqueSeEscribaConOtro() {
        TipoEquipoResponse t = motorWeg();
        EquipoEntity m1 = equipoRepository.findById(motor1(t.id()).id()).orElseThrow();
        var conjunto = conjuntoRepository.findById(motores.id()).orElseThrow();
        assertEquals("Devanado", catalogoElementos.componenteDelTipo(conjunto, m1, " devanado ").orElseThrow().getNombre());
        assertTrue(catalogoElementos.componenteDelTipo(conjunto, m1, "Sello mecánico").isEmpty(), "es de Electromecánico");
        assertTrue(catalogoElementos.componenteDelTipo(conjunto, m1, "Bornera").isEmpty(), "es del conjunto, no del tipo");
        assertTrue(catalogoElementos.componenteDelTipo(conjunto, null, "Devanado").isEmpty());
    }

    /** La Bomba 1 de Electromecánico no entra en «Motores» de Eléctrico aunque el celular mande su id. */
    @Test
    void unaBombaOUnEquipoDeOtroTipoNoSeVinculaAMotores() {
        TipoEquipoResponse t = motorWeg();
        catalogAdminUseCase.actualizarConjunto(motores.id(), new ItemCatalogoRequest("Motores", "ELECTRICO", null, true, true,
                null, null, t.id(), null), usuario);
        var par = conjuntoRepository.findById(linea.id()).orElseThrow();
        catalogoEquipos.paraPar(ayalas, par, null, null, null, par.getDisciplina(), false);
        EquipoEntity b = delPar(EquipoEntity.ROL_BOMBA);
        EquipoEntity m = delPar(EquipoEntity.ROL_MOTOR);
        var destino = conjuntoRepository.findById(motores.id()).orElseThrow();

        catalogoEquipos.paraMarca(ayalas, destino, b.getId(), destino.getDisciplina(), false);
        assertTrue(equipoRepository.activosEnConjunto(ayalas.getId(), motores.id()).stream()
                .noneMatch(e -> e.getId().equals(b.getId())));
        // El motor de la línea sí es de las dos especialidades.
        assertEquals(m.getId(), catalogoEquipos.paraMarca(ayalas, destino, m.getId(), destino.getDisciplina(), false).getId());

        // Con un solo motor vinculado, lo marcado en la bomba no se le pasa a él: queda sin equipo.
        assertNull(catalogoEquipos.paraMarca(ayalas, destino, b.getId(), destino.getDisciplina(), false));

        TipoEquipoResponse valvula = tipo("Válvula", null, "Asiento");
        EquipoResponse v = equiposUseCase.crearEquipo(new EquipoRequest(ayalas.getId(), motor.id(), "Válvula 1", null, null,
                null, null, null, null, null, null, null, null, null, List.of(), null, null, valvula.id(), null, null), usuario);
        catalogoEquipos.paraMarca(ayalas, destino, v.id(), destino.getDisciplina(), false);
        assertTrue(equipoRepository.activosEnConjunto(ayalas.getId(), motores.id()).stream()
                .noneMatch(e -> e.getId().equals(v.id())));
    }

    /** Un equipo sin tipo que no es de lo que lleva el conjunto no se vincula; un motor sí entra en «Motores». */
    @Test
    void unEquipoSinTipoDeOtraClaseNoSeVincula() {
        var destino = conjuntoRepository.findById(motores.id()).orElseThrow();
        EquipoResponse tablero = equiposUseCase.crearEquipo(new EquipoRequest(ayalas.getId(), motor.id(), "Tablero 1", null,
                null, null, null, null, null, null, null, null, null, null, List.of(), null), usuario);

        catalogoEquipos.paraMarca(ayalas, destino, tablero.id(), destino.getDisciplina(), false);
        assertTrue(equipoRepository.activosEnConjunto(ayalas.getId(), motores.id()).stream()
                .noneMatch(e -> e.getId().equals(tablero.id())));

        EquipoEntity m = equipoRepository.findById(tablero.id()).orElseThrow();
        m.setNombre("Motor A1");
        equipoRepository.save(m);
        assertEquals(m.getId(), catalogoEquipos.paraMarca(ayalas, destino, m.getId(), destino.getDisciplina(), false).getId());
    }

    // ---- Piezas solo de un equipo (V78) ----

    private static TipoEquipoRequest.Componente variador(String nombre, List<String> disciplinas) {
        return new TipoEquipoRequest.Componente(null, "X-9", nombre, "1", disciplinas, true, false, null, 5000,
                List.of(new ConjuntoElementosRequest.RepuestoItem(null, "Tarjeta ACS580", null, null, 8000)),
                List.of(new TipoEquipoRequest.Medida("ELECTRICO", "Corriente", "NUMERO", "A", null, null, false, null, null)));
    }

    private EquipoResponse otroMotor(String nombre, Long tipoId) {
        return equiposUseCase.crearEquipo(new EquipoRequest(ayalas.getId(), motores.id(), nombre, null, null, null, null,
                null, null, null, null, null, null, null, List.of(), null, null, tipoId, null, null), usuario);
    }

    @Test
    void laPiezaDeUnEquipoSoloLaVeElYSigueRecibiendoLoDeSuTipo() {
        TipoEquipoResponse t = motorWeg();
        EquipoResponse m1 = motor1(t.id());
        EquipoResponse m2 = otroMotor("Motor 2", t.id());
        EquipoResponse sinTipo = otroMotor("Motor 3", 0L);
        var pieza = piezasUseCase.crear(m1.id(), variador("Variador", List.of("ELECTRICO")), usuario);
        // Los otros dos también pueden tener la suya, con el mismo nombre y sus propios repuestos.
        piezasUseCase.crear(sinTipo.id(), variador("Variador", List.of("ELECTRICO")), usuario);

        List<ElementoDeConjuntoResponse> suyo = paraEquipo(motores, m1.id());
        assertEquals(List.of("Rodamientos", "Devanado", "Variador"), nombres(suyo));
        ElementoDeConjuntoResponse v = suyo.get(2);
        assertEquals(m1.id(), v.equipoId());
        assertNull(v.tipoEquipoId());
        assertTrue(v.pideDetalle());
        assertEquals(5000, v.vidaUtilHoras());
        assertEquals(List.of("Tarjeta ACS580"), v.repuestos().stream().map(x -> x.nombre()).toList());
        assertEquals(List.of("Corriente"), v.medidas().stream().map(x -> x.nombre()).toList());
        assertEquals(List.of("Rodamientos", "Devanado"), nombres(paraEquipo(motores, m2.id())), "el Motor 2 no la ve");
        assertEquals(List.of("Rodamientos", "Bornera", "Variador"), nombres(paraEquipo(motores, sinTipo.id())),
                "sin tipo: lo del conjunto más lo suyo");
        assertEquals(List.of("Rodamientos", "Sello mecánico"), nombres(paraEquipo(motor, m1.id())), "solo se marcó Eléctrico");
        assertEquals(List.of("Rodamientos", "Bornera"), nombres(paraEquipo(motores, null)));

        // El tipo cambia: el equipo lo recibe y conserva su pieza.
        tiposUseCase.actualizar(t.id(), new TipoEquipoRequest("Motor WEG 150 HP", java.util.stream.Stream.concat(
                t.componentes().stream().map(c -> new TipoEquipoRequest.Componente(c.id(), c.codigo(), c.descripcion(), c.cantidad())),
                java.util.stream.Stream.of(new TipoEquipoRequest.Componente(null, null, "Ventilador", "1", List.of("ELECTRICO"),
                        false, false, null, null, List.of(), List.of()))).toList(), null, null, t.version()), usuario);
        assertEquals(List.of("Rodamientos", "Devanado", "Ventilador", "Variador"), nombres(paraEquipo(motores, m1.id())));

        // Quien no la pide (celular anterior) no la recibe, ni con los tipos.
        assertTrue(catalogAdminUseCase.listarConjuntos("ELECTRICO", false, true, false).get(0).elementos().stream()
                .noneMatch(e -> e.nombre().equals("Variador")));
        assertEquals(2, catalogAdminUseCase.listarConjuntos("ELECTRICO", false, true, true).get(0).elementos().stream()
                .filter(e -> e.nombre().equals("Variador")).count());
        // Guardar los elementos del conjunto no la toca.
        catalogAdminUseCase.guardarElementosConjunto(motores.id(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(null, "Bornera", false, List.of()))), usuario);
        assertTrue(nombres(paraEquipo(motores, m1.id())).contains("Variador"));

        // Lo escrito en «Otro» la reconoce en su equipo, y solo en él; cada uno con su lista de repuestos.
        var conjunto = conjuntoRepository.findById(motores.id()).orElseThrow();
        assertTrue(catalogoElementos.componenteDelTipo(conjunto, equipoRepository.findById(m1.id()).orElseThrow(), "variador").isPresent());
        assertTrue(catalogoElementos.componenteDelTipo(conjunto, equipoRepository.findById(m2.id()).orElseThrow(), "variador").isEmpty());
        assertEquals(m1.id(), conjuntoElementoRepository.paraEquipo(motores.id(), v.id(),
                equipoRepository.findById(m1.id()).orElseThrow()).orElseThrow().getEquipo().getId());
        assertTrue(conjuntoElementoRepository.paraEquipo(motores.id(), v.id(),
                equipoRepository.findById(m2.id()).orElseThrow()).isEmpty(), "la de otro equipo nunca vale");

        piezasUseCase.quitar(m1.id(), pieza.id(), usuario);
        assertFalse(nombres(paraEquipo(motores, m1.id())).contains("Variador"));
        assertTrue(nombres(paraEquipo(motores, sinTipo.id())).contains("Variador"), "la del otro sigue");
        assertEquals(List.of(), piezasUseCase.deEquipo(m1.id()));
        // Al volver a ponerla es la misma, con sus repuestos.
        var otraVez = piezasUseCase.crear(m1.id(), new TipoEquipoRequest.Componente(null, null, "variador", "1"), usuario);
        assertEquals(pieza.id(), otraVez.id());
        assertEquals(1, otraVez.repuestos().size());
    }

    @Test
    void unaPiezaRepetidaOQueNoSeVeriaSeRechaza() {
        TipoEquipoResponse t = motorWeg();
        EquipoResponse m1 = motor1(t.id());
        for (String nombre : List.of("devanado", "Placa", "Rodamientos")) {
            ResponseStatusException e = assertThrows(ResponseStatusException.class,
                    () -> piezasUseCase.crear(m1.id(), variador(nombre, List.of("ELECTRICO")), usuario));
            assertEquals(HttpStatus.CONFLICT, e.getStatusCode(), nombre);
        }
        piezasUseCase.crear(m1.id(), variador("Variador", List.of("ELECTRICO")), usuario);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> piezasUseCase.crear(m1.id(), variador("VARIADOR", List.of("ELECTRICO")), usuario)).getStatusCode());
        EquipoResponse soloElectrico = otroMotor("Motor 2", t.id());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class, () -> piezasUseCase.crear(soloElectrico.id(),
                new TipoEquipoRequest.Componente(null, null, "Sensor", "1", List.of("ELECTROMECANICO"), false, false, null, null,
                        List.of(), List.of()), usuario)).getStatusCode(), "no está en ningún conjunto de Electromecánico");
        // La pieza de un equipo no se edita desde otro.
        Long pieza = piezasUseCase.deEquipo(m1.id()).get(0).id();
        assertThrows(com.app.usochicamochabackend.exception.ResourceNotFoundException.class,
                () -> piezasUseCase.quitar(soloElectrico.id(), pieza, usuario));
    }

    @Test
    void siElTipoTraeDespuesUnaIgualQuedaLaDelEquipoSinRepetirse() throws Exception {
        TipoEquipoResponse t = motorWeg();
        EquipoResponse m1 = motor1(t.id());
        EquipoResponse m2 = otroMotor("Motor 2", t.id());
        var pieza = piezasUseCase.crear(m1.id(), variador("Variador", List.of("ELECTRICO")), usuario);
        tiposUseCase.actualizar(t.id(), new TipoEquipoRequest("Motor WEG 150 HP", java.util.stream.Stream.concat(
                t.componentes().stream().map(c -> new TipoEquipoRequest.Componente(c.id(), c.codigo(), c.descripcion(), c.cantidad())),
                java.util.stream.Stream.of(new TipoEquipoRequest.Componente(null, "T-1", "Variador", "1", List.of("ELECTRICO"),
                        false, false, null, null, List.of(), List.of()))).toList(), null, null, t.version()), usuario);
        List<ElementoDeConjuntoResponse> suyo = paraEquipo(motores, m1.id()).stream().filter(e -> e.nombre().equals("Variador")).toList();
        assertEquals(1, suyo.size());
        assertEquals(m1.id(), suyo.get(0).equipoId());
        assertEquals(t.id(), paraEquipo(motores, m2.id()).stream().filter(e -> e.nombre().equals("Variador")).findFirst()
                .orElseThrow().tipoEquipoId());
        // Se sigue pudiendo editar sin que el nombre estorbe.
        assertEquals("3", piezasUseCase.actualizar(m1.id(), pieza.id(), new TipoEquipoRequest.Componente(null, "X-9", "Variador", "3"),
                usuario).cantidad());

        String f18 = f18(m1.id());
        assertTrue(f18.contains("X-9") && !f18.contains("T-1"), "en el F18 sale una vez, la del equipo");
        assertTrue(f18.contains("Placa"), "y lo de su tipo sigue saliendo");
        assertTrue(f18(m2.id()).contains("T-1"));
    }

    @Test
    void enUnParLaPiezaDelMotorVaAlMotorYSigueAlEquipoCuandoCambia() {
        TipoEquipoResponse deMotor = tipo("Motor línea", "MOTOR", "Rodamientos", "Tapa");
        catalogAdminUseCase.actualizarConjunto(linea.id(), new ItemCatalogoRequest("Conjunto Motor-Bomba", "ELECTROMECANICO",
                null, null, null, null, null, deMotor.id(), null), usuario);
        var conjunto = conjuntoRepository.findById(linea.id()).orElseThrow();
        catalogoEquipos.paraPar(ayalas, conjunto, null, null, null, conjunto.getDisciplina(), false);
        EquipoEntity m = delPar(EquipoEntity.ROL_MOTOR);
        EquipoEntity b = delPar(EquipoEntity.ROL_BOMBA);
        piezasUseCase.crear(m.getId(), new TipoEquipoRequest.Componente(null, null, "Encoder", "1", List.of("ELECTROMECANICO"),
                false, false, null, null, List.of(), List.of()), usuario);
        ConjuntoElementoEntity fila = conjuntoElementoRepository.findByEquipo_Id(m.getId()).get(0);
        assertEquals("Encoder del motor", fila.getElemento().getNombre());
        assertEquals(ConjuntoElementoEntity.DESTINO_MOTOR, fila.getDestino());
        assertTrue(nombres(paraEquipo(linea, m.getId())).contains("Encoder del motor"));
        assertFalse(nombres(paraEquipo(linea, b.getId())).contains("Encoder del motor"));

        // De baja deja de proyectarse; al reactivarlo vuelve.
        equiposUseCase.cambiarEstadoEquipo(m.getId(), false, usuario);
        assertFalse(conjuntoElementoRepository.findByEquipo_Id(m.getId()).get(0).getStatus());
        equiposUseCase.cambiarEstadoEquipo(m.getId(), true, usuario);
        assertTrue(conjuntoElementoRepository.findByEquipo_Id(m.getId()).get(0).getStatus());
    }

    private String f18(Long equipoId) throws Exception {
        var p = new com.app.usochicamochabackend.common.excel.reporte.PeticionReporte(null, java.util.Map.of(
                "estacionId", ayalas.getId().toString(), "disciplina", "ELECTRICO", "equipoId", equipoId.toString()),
                null, "supervisor");
        try (var libro = new com.app.usochicamochabackend.common.excel.LibroExcel("F18", "supervisor",
                com.app.usochicamochabackend.common.excel.Periodo.todo())) {
            exportacion.llenarF18(libro, p);
            try (var wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(libro.bytes()))) {
                StringBuilder t = new StringBuilder();
                wb.getSheet("AYALAS").forEach(fila -> fila.forEach(c -> t.append(c).append('\n')));
                return t.toString();
            }
        }
    }
}
