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
    @Autowired private CatalogoElementos catalogoElementos;
    @Autowired private CatalogoEquipos catalogoEquipos;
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
        return catalogoElementos.paraEquipo(conjunto.id(), equipo);
    }

    private static List<String> nombres(List<ElementoDeConjuntoResponse> elementos) {
        return elementos.stream().map(ElementoDeConjuntoResponse::nombre).toList();
    }

    @Test
    void cadaDisciplinaVeSoloLosComponentesMarcadosParaElla() {
        TipoEquipoResponse t = motorWeg();
        EquipoResponse m1 = motor1(t.id());

        // Eléctrico: lo propio (Bornera) más lo del tipo marcado para Eléctrico; Rodamientos está en los dos y vale el del tipo.
        List<ElementoDeConjuntoResponse> electrico = paraEquipo(motores, m1.id());
        assertEquals(List.of("Bornera", "Rodamientos", "Devanado"), nombres(electrico));
        assertEquals(t.id(), electrico.get(1).tipoEquipoId(), "Rodamientos viene del tipo");
        assertTrue(electrico.get(2).pideDetalle());
        // Electromecánico: Rodamientos con su medida y Sello; nunca Devanado ni la Placa (sin casillas, solo F18).
        List<ElementoDeConjuntoResponse> em = paraEquipo(motor, m1.id());
        assertEquals(List.of("Rodamientos", "Sello mecánico"), nombres(em));
        assertEquals(List.of("Temperatura"), em.get(0).medidas().stream().map(x -> x.nombre()).toList());
        assertEquals(12, em.get(1).vidaUtilMeses());
        // Los repuestos del componente son una sola lista para las dos disciplinas.
        assertEquals(electrico.get(1).listaRepuestosId(), em.get(0).listaRepuestosId());
        assertEquals(List.of("6313-C3"), em.get(0).repuestos().stream().map(x -> x.nombre()).toList());
        assertEquals(20000, em.get(0).vidaUtilHoras());

        // Un equipo sin tipo (o la app anterior) ve solo lo propio del conjunto.
        assertEquals(List.of("Rodamientos", "Bornera"), nombres(paraEquipo(motores, null)));
        assertEquals(List.of("Rodamientos", "Bornera"), nombres(catalogAdminUseCase.listarConjuntos("ELECTRICO", false)
                .get(0).elementos()), "Sin conTipos la lista es la de siempre");
        assertEquals(4, catalogAdminUseCase.listarConjuntos("ELECTRICO", false, true).get(0).elementos().size(),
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
        assertEquals(List.of("Bornera", "Rodamientos"), nombres(paraEquipo(motores, m1.id())));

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
        // Se desmarca Eléctrico en Rodamientos: en Eléctrico vuelve a valer el propio del conjunto.
        var rod = t.componentes().get(0);
        TipoEquipoResponse editado = tiposUseCase.actualizar(t.id(), new TipoEquipoRequest("Motor WEG 150 HP", List.of(
                new TipoEquipoRequest.Componente(rod.id(), rod.codigo(), rod.descripcion(), rod.cantidad(),
                        List.of("ELECTROMECANICO"), null, null, null, null, null, null),
                new TipoEquipoRequest.Componente(t.componentes().get(1).id(), null, "Devanado", "1"),
                new TipoEquipoRequest.Componente(t.componentes().get(2).id(), null, "Sello mecánico", "1"),
                new TipoEquipoRequest.Componente(t.componentes().get(3).id(), null, "Placa", "1")),
                null, null, t.version()), usuario);
        List<ElementoDeConjuntoResponse> electrico = paraEquipo(motores, m1.id());
        assertEquals(List.of("Rodamientos", "Bornera", "Devanado"), nombres(electrico));
        assertNull(electrico.get(0).tipoEquipoId());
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
        assertEquals(List.of("Bornera", "Rodamientos", "Devanado"), nombres(paraEquipo(motores, m1.id())));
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
}
