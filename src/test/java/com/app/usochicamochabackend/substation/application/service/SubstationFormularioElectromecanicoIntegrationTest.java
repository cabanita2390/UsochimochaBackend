package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.exception.BadRequestException;
import com.app.usochicamochabackend.substation.application.dto.CambioCampo;
import com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionEditRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionResponse;
import com.app.usochicamochabackend.substation.application.dto.ElementoMarcadoRequest;
import com.app.usochicamochabackend.substation.application.dto.ElementoMarcadoResponse;
import com.app.usochicamochabackend.substation.application.dto.ElementoOtroRequest;
import com.app.usochicamochabackend.substation.application.dto.MedidaResponse;
import com.app.usochicamochabackend.substation.application.dto.MedidaValorRequest;
import com.app.usochicamochabackend.substation.application.port.SubstationCatalogAdminUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationEjecucionUseCase;
import com.app.usochicamochabackend.substation.infrastructure.entity.ActividadEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ActividadRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.DisciplinaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El formulario de Electromecánico (V61): el estado Bueno/Regular/Malo de cada elemento («todo o nada»), las medidas
 * con grupo antes/después y el componente crítico escrito.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SubstationFormularioElectromecanicoIntegrationTest {

    @MockitoBean
    private com.app.usochicamochabackend.substation.application.port.SubstationEventosPort eventos;

    @Autowired private SubstationEjecucionUseCase ejecucionUseCase;
    @Autowired private SubstationCatalogAdminUseCase catalogAdminUseCase;
    @Autowired private UserRepositoryJpa userRepositoryJpa;
    @Autowired private DisciplinaRepository disciplinaRepository;
    @Autowired private EstacionRepository estacionRepository;
    @Autowired private ActividadRepository actividadRepository;
    @Autowired private ConjuntoRepository conjuntoRepository;
    @Autowired private ElementoRepository elementoRepository;
    @Autowired private ConjuntoElementoRepository conjuntoElementoRepository;
    @Autowired private com.app.usochicamochabackend.common.excel.reporte.MotorReportes motor;
    @Autowired private jakarta.persistence.EntityManager entityManager;

    private UserPrincipal usuario;
    private EstacionEntity ayalas;
    private ActividadEntity inspeccionMecanica;
    private ActividadEntity inspeccionElectrica;
    private ConjuntoEntity valvulas;    // Electromecánico
    private ConjuntoEntity tableros;    // Eléctrico (sin estado ni críticos)
    private ElementoEntity mariposa;
    private ElementoEntity cheque;
    private ElementoEntity alineacion;
    private ElementoEntity breaker;

    @BeforeEach
    void setUp() {
        UserEntity user = userRepositoryJpa.save(UserEntity.builder()
                .username("mecanico.form").fullName("Orlando Rodríguez").email("form@example.com")
                .role("OPERARIO").password("x").status(true).build());
        usuario = new UserPrincipal(user.getId(), user.getUsername());

        DisciplinaEntity electrico = disciplinaRepository.save(DisciplinaEntity.builder().capturaMovil(true).codigo("ELECTRICO").nombre("Eléctrico")
                .conjuntos(DisciplinaEntity.CONJUNTOS_OPCIONAL).usaElementos(true).build());
        DisciplinaEntity electromecanico = disciplinaRepository.save(DisciplinaEntity.builder().capturaMovil(true).codigo("ELECTROMECANICO")
                .nombre("Electromecánico").conjuntos(DisciplinaEntity.CONJUNTOS_OBLIGATORIO).usaElementos(true)
                .usaCriticos(true).usaEstado(true).build());
        ayalas = estacionRepository.save(EstacionEntity.builder()
                .nombre("Ayalas").tipo("BOMBEO").frecuenciaBase("TRIMESTRAL").status(true).build());
        inspeccionMecanica = actividadRepository.save(ActividadEntity.builder().capturaMovilHabilitada(true).nombre("Inspección equipos electromecánicos")
                .disciplina(electromecanico).capturaMovilHabilitada(true).status(true).build());
        inspeccionElectrica = actividadRepository.save(ActividadEntity.builder().capturaMovilHabilitada(true).nombre("Inspección eléctrica")
                .disciplina(electrico).capturaMovilHabilitada(true).status(true).build());

        valvulas = conjuntoRepository.save(ConjuntoEntity.builder().nombre("Válvulas").disciplina(electromecanico).build());
        tableros = conjuntoRepository.save(ConjuntoEntity.builder().nombre("Tableros").disciplina(electrico).build());
        mariposa = elementoRepository.save(ElementoEntity.builder().nombre("Válvula mariposa").disciplina(electromecanico).build());
        cheque = elementoRepository.save(ElementoEntity.builder().nombre("Válvula cheque").disciplina(electromecanico).build());
        alineacion = elementoRepository.save(ElementoEntity.builder().nombre("Alineación").disciplina(electromecanico).build());
        breaker = elementoRepository.save(ElementoEntity.builder().nombre("Breaker").disciplina(electrico).build());
        meter(valvulas, mariposa);
        meter(valvulas, cheque);
        meter(valvulas, alineacion);
        meter(tableros, breaker);
    }

    private void meter(ConjuntoEntity conjunto, ElementoEntity elemento) {
        conjuntoElementoRepository.save(ConjuntoElementoEntity.builder().conjunto(conjunto).elemento(elemento).build());
    }

    private EjecucionRequest visita(List<ElementoMarcadoRequest> marcas, List<ElementoOtroRequest> otros, String criticoOtro) {
        LocalDate fecha = LocalDate.of(2026, 3, 22);
        return new EjecucionRequest(fecha, 3, 4, ayalas.getId(), "ELECTROMECANICO", "PREVENTIVO", "INSPECCION",
                inspeccionMecanica.getId(), null, null, "CONFORME", "Se revisan las válvulas", null, UUID.randomUUID(),
                null, List.of(valvulas.getId()), null, null, null, marcas, otros, null, null, null, null, criticoOtro);
    }

    private static ElementoMarcadoRequest con(ConjuntoEntity c, ElementoEntity e, String estado) {
        return new ElementoMarcadoRequest(c.getId(), e.getId(), null, null, null, null, null, null, estado);
    }

    private EjecucionEditRequest edicion(EjecucionResponse v, List<ElementoMarcadoRequest> marcas, String criticoOtro) {
        return new EjecucionEditRequest(v.fecha(), v.mesEjecucion(), v.semanaEjecucion(), v.tipoMantenimiento(),
                v.tipoActividad(), v.actividadId(), v.motivoNoCatalogado(), v.resultado(), v.observaciones(),
                v.descripcionLibre(), "Corrección del formulario de la visita", null, null, null, null, marcas, null,
                null, null, null, null, criticoOtro);
    }

    private static ElementoMarcadoResponse marca(EjecucionResponse v, ElementoEntity elemento) {
        return v.elementos().stream().filter(m -> m.id().equals(elemento.getId())).findFirst().orElseThrow();
    }

    private static CambioCampo cambio(EjecucionResponse v, String campo) {
        return v.ediciones().get(v.ediciones().size() - 1).cambios().stream()
                .filter(c -> c.campo().equals(campo)).findFirst().orElseThrow();
    }

    // ---------------------------------------------------------------------
    // Estado de cada elemento: todo o nada
    // ---------------------------------------------------------------------

    @Test
    void cadaElementoGuardaSuEstado() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(
                con(valvulas, mariposa, "bueno"), con(valvulas, cheque, " MALO ")), null, null), usuario);

        assertEquals("BUENO", marca(v, mariposa).estado());
        assertEquals("MALO", marca(v, cheque).estado());
    }

    @Test
    void siUnElementoTraeEstadoTodosDebenTraerlo() {
        BadRequestException e = assertThrows(BadRequestException.class, () -> ejecucionUseCase.registrarEjecucion(
                visita(List.of(con(valvulas, mariposa, "REGULAR"), con(valvulas, cheque, null)), null, null), usuario));
        assertTrue(e.getMessage().contains("Válvulas › Válvula cheque"), e.getMessage());

        // Un valor desconocido cuenta como no dicho.
        assertThrows(BadRequestException.class, () -> ejecucionUseCase.registrarEjecucion(
                visita(List.of(con(valvulas, mariposa, "REGULAR"), con(valvulas, cheque, "EXCELENTE")), null, null), usuario));

        // El «Otro elemento» también tiene que decirlo.
        assertThrows(BadRequestException.class, () -> ejecucionUseCase.registrarEjecucion(
                visita(List.of(con(valvulas, mariposa, "REGULAR")),
                        List.of(new ElementoOtroRequest(valvulas.getId(), "Válvula de pie", null)), null), usuario));
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(con(valvulas, mariposa, "REGULAR")),
                List.of(new ElementoOtroRequest(valvulas.getId(), "Válvula de pie", null, "MALO")), null), usuario);
        assertEquals("MALO", v.elementos().stream().filter(m -> m.nombre().equals("Válvula de pie"))
                .findFirst().orElseThrow().estado());
    }

    @Test
    void unaVisitaSinNingunEstadoEntraIgual() {
        // Móviles anteriores a V61 y «No reportar».
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(
                new ElementoMarcadoRequest(valvulas.getId(), mariposa.getId(), null),
                new ElementoMarcadoRequest(valvulas.getId(), cheque.getId(), null)), null, null), usuario);

        assertNull(marca(v, mariposa).estado());
        assertNull(marca(v, cheque).estado());
    }

    @Test
    void enUnaDisciplinaSinEstadoSeIgnora() {
        LocalDate fecha = LocalDate.of(2026, 3, 22);
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(new EjecucionRequest(fecha, 3, 4, ayalas.getId(),
                "ELECTRICO", "PREVENTIVO", "INSPECCION", inspeccionElectrica.getId(), null, null, "CONFORME", "ok",
                null, UUID.randomUUID(), null, List.of(tableros.getId()), null, null, null,
                List.of(con(tableros, breaker, "MALO")), null, null, null, null, null, "Seccionador"), usuario);

        assertNull(marca(v, breaker).estado());
        assertNull(v.criticoOtro(), "Eléctrico no pregunta por lo crítico");
    }

    @Test
    void alEditarUnClienteQueNoConoceElEstadoNoLoBorraYElCambioQuedaEnElHistorial() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(
                con(valvulas, mariposa, "BUENO"), con(valvulas, cheque, "REGULAR")), null, null), usuario);

        // La web de hoy no manda el estado: se conserva.
        EjecucionResponse sinEstado = ejecucionUseCase.editarEjecucion(v.id(), edicion(v, List.of(
                new ElementoMarcadoRequest(valvulas.getId(), mariposa.getId(), "Con fuga", null),
                new ElementoMarcadoRequest(valvulas.getId(), cheque.getId(), null, null)), null), usuario);
        assertEquals("BUENO", marca(sinEstado, mariposa).estado());
        assertEquals("REGULAR", marca(sinEstado, cheque).estado());

        EjecucionResponse cambiado = ejecucionUseCase.editarEjecucion(v.id(), edicion(sinEstado, List.of(
                con(valvulas, mariposa, "MALO"), con(valvulas, cheque, "REGULAR")), null), usuario);
        assertEquals("MALO", marca(cambiado, mariposa).estado());
        assertTrue(cambio(cambiado, "elementos").despues().contains("Válvula mariposa (Malo)"),
                cambio(cambiado, "elementos").despues());

        // Al editar también es todo o nada.
        assertThrows(BadRequestException.class, () -> ejecucionUseCase.editarEjecucion(v.id(), edicion(cambiado, List.of(
                con(valvulas, mariposa, "MALO"), con(valvulas, cheque, null),
                con(valvulas, alineacion, null)), null), usuario));
    }

    // ---------------------------------------------------------------------
    // Medidas con grupo antes/después
    // ---------------------------------------------------------------------

    private List<MedidaResponse> medidasConGrupo() {
        catalogAdminUseCase.guardarElementosConjunto(valvulas.getId(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(alineacion.getId(), null, false, List.of(), null, null, List.of(
                        new ConjuntoElementosRequest.MedidaItem(null, "Horizontal", "NUMERO", "mm", null, null, false, null,
                                "Antes de alinear"),
                        new ConjuntoElementosRequest.MedidaItem(null, "Vertical", "NUMERO", "mm", null, null, false, null,
                                "Antes de alinear"),
                        new ConjuntoElementosRequest.MedidaItem(null, "Horizontal", "NUMERO", "mm", null, null, false, null,
                                "Después de alinear"),
                        new ConjuntoElementosRequest.MedidaItem(null, "Pata coja", "SI_NO", null, null, null, null, null))),
                new ConjuntoElementosRequest.Item(mariposa.getId(), null, false),
                new ConjuntoElementosRequest.Item(cheque.getId(), null, false))), usuario);
        return catalogAdminUseCase.listarConjuntos("ELECTROMECANICO", false).stream()
                .filter(c -> c.id().equals(valvulas.getId())).findFirst().orElseThrow()
                .elementos().stream().filter(e -> e.id().equals(alineacion.getId())).findFirst().orElseThrow().medidas();
    }

    @Test
    void elMismoNombrePuedeIrEnDosGruposYLaVisitaGuardaElGrupo() {
        List<MedidaResponse> medidas = medidasConGrupo();
        assertEquals(4, medidas.size(), "«Horizontal» va antes y después");
        assertEquals(List.of("Antes de alinear", "Antes de alinear", "Después de alinear"),
                medidas.subList(0, 3).stream().map(MedidaResponse::grupo).toList());
        assertNull(medidas.get(3).grupo());

        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(new ElementoMarcadoRequest(
                valvulas.getId(), alineacion.getId(), null, null, null, null, null, List.of(
                        new MedidaValorRequest(medidas.get(0).id(), "0,42"),
                        new MedidaValorRequest(medidas.get(1).id(), "0.10"),
                        new MedidaValorRequest(medidas.get(2).id(), "0.03"),
                        new MedidaValorRequest(medidas.get(3).id(), "NO")), "BUENO")), null, null), usuario);

        ElementoMarcadoResponse m = marca(v, alineacion);
        assertEquals(List.of("Antes de alinear", "Antes de alinear", "Después de alinear"),
                m.medidas().subList(0, 3).stream().map(x -> x.grupo()).toList());
        assertEquals("Antes de alinear: Horizontal 0.42 mm; Vertical 0.1 mm · Después de alinear: Horizontal 0.03 mm"
                + " · Pata coja No", FormatoMedidas.deRespuesta(m.medidas()));
    }

    @Test
    void elMismoNombreRepetidoEnElMismoGrupoCuentaUnaVez() {
        catalogAdminUseCase.guardarElementosConjunto(valvulas.getId(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(alineacion.getId(), null, false, List.of(), null, null, List.of(
                        new ConjuntoElementosRequest.MedidaItem(null, "Horizontal", "NUMERO", "mm", null, null, false, null,
                                "Antes de alinear"),
                        new ConjuntoElementosRequest.MedidaItem(null, "horizontal", "NUMERO", "mm", null, null, false, null,
                                "antes de  alinear"))))), usuario);
        assertEquals(1, catalogAdminUseCase.listarConjuntos("ELECTROMECANICO", false).stream()
                .filter(c -> c.id().equals(valvulas.getId())).findFirst().orElseThrow()
                .elementos().stream().filter(e -> e.id().equals(alineacion.getId())).findFirst().orElseThrow()
                .medidas().size());
    }

    // ---------------------------------------------------------------------
    // Componente crítico escrito
    // ---------------------------------------------------------------------

    @Test
    void elCriticoEscritoSeGuardaLimpioYAlCambiarloSeVuelveARevisar() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(con(valvulas, mariposa, null)), null,
                "  Válvula   de pie  "), usuario);
        assertEquals("Válvula de pie", v.criticoOtro());
        assertFalse(v.criticoOtroVisto());

        // null = no se cambia.
        EjecucionResponse igual = ejecucionUseCase.editarEjecucion(v.id(), new EjecucionEditRequest(v.fecha(),
                v.mesEjecucion(), v.semanaEjecucion(), v.tipoMantenimiento(), v.tipoActividad(), v.actividadId(),
                v.motivoNoCatalogado(), v.resultado(), "Se revisan las válvulas y el cheque", v.descripcionLibre(),
                "Corrección de las observaciones", null, null, null, null, null, null, null, null, null, null, null), usuario);
        assertEquals("Válvula de pie", igual.criticoOtro());

        EjecucionResponse otro = ejecucionUseCase.editarEjecucion(v.id(), edicion(igual, null, "Junta de dilatación"), usuario);
        assertEquals("Junta de dilatación", otro.criticoOtro());
        assertEquals("Válvula de pie", cambio(otro, "criticoOtro").antes());

        // Vacío = se quita.
        EjecucionResponse sinCritico = ejecucionUseCase.editarEjecucion(v.id(), edicion(otro, null, ""), usuario);
        assertNull(sinCritico.criticoOtro());
        assertNull(sinCritico.criticoOtroVisto());
    }

    @Test
    void elCriticoEscritoSeRecortaA200() {
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visita(List.of(con(valvulas, mariposa, null)), null,
                "x".repeat(250)), usuario);
        assertEquals(200, v.criticoOtro().length());
    }

    // ---------------------------------------------------------------------
    // Excel de visitas
    // ---------------------------------------------------------------------

    @Test
    void elExcelDeVisitasTraeElEstadoElCriticoEscritoYLasMedidasPorGrupo() throws Exception {
        List<MedidaResponse> medidas = medidasConGrupo();
        ejecucionUseCase.registrarEjecucion(visita(List.of(
                new ElementoMarcadoRequest(valvulas.getId(), alineacion.getId(), null, null, null, null, true, List.of(
                        new MedidaValorRequest(medidas.get(0).id(), "0.42"),
                        new MedidaValorRequest(medidas.get(2).id(), "0.03")), "REGULAR"),
                con(valvulas, mariposa, "MALO")), null, "Sello mecánico goteando"), usuario);
        entityManager.flush();
        entityManager.clear();

        java.util.Map<String, String> filtros = new java.util.HashMap<>();
        filtros.put("disciplina", "ELECTROMECANICO");
        filtros.put("anio", "2026");
        var archivo = motor.generar(ReportesEstaciones.clave("EJECUCIONES"),
                new com.app.usochicamochabackend.common.excel.reporte.PeticionReporte(null, filtros,
                        List.of("estacion", "estados", "criticos", "medidas"), "admin"),
                List.of("ROLE_ADMIN"));

        try (var libro = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(archivo.contenido()))) {
            var hoja = libro.getSheetAt(1);
            List<String> encabezado = new java.util.ArrayList<>();
            hoja.getRow(3).forEach(c -> encabezado.add(c.toString()));
            assertEquals(List.of("Estación", "Estado de los elementos", "Componentes críticos", "Medidas"), encabezado);
            List<String> fila = new java.util.ArrayList<>();
            hoja.getRow(4).forEach(c -> fila.add(c.toString()));
            assertEquals("Ayalas", fila.get(0));
            assertTrue(fila.get(1).contains("Válvulas › Alineación: Regular"), fila.get(1));
            assertTrue(fila.get(1).contains("Válvulas › Válvula mariposa: Malo"), fila.get(1));
            assertEquals("Válvulas › Alineación, Escrito: Sello mecánico goteando", fila.get(2));
            assertEquals("Válvulas › Alineación: Antes de alinear: Horizontal 0.42 mm · Después de alinear: Horizontal 0.03 mm",
                    fila.get(3));
        }
    }
}
