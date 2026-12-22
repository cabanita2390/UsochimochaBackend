package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.exception.BadRequestException;
import com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionEditRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionRequest;
import com.app.usochicamochabackend.substation.application.dto.EjecucionResponse;
import com.app.usochicamochabackend.substation.application.dto.ElementoDeConjuntoResponse;
import com.app.usochicamochabackend.substation.application.dto.ElementoMarcadoRequest;
import com.app.usochicamochabackend.substation.application.dto.ElementoMarcadoResponse;
import com.app.usochicamochabackend.substation.application.dto.ElementoOtroRequest;
import com.app.usochicamochabackend.substation.application.dto.RepuestoVisitaRequest;
import com.app.usochicamochabackend.substation.application.dto.RepuestoVisitaResponse;
import com.app.usochicamochabackend.substation.application.dto.EquipoRequest;
import com.app.usochicamochabackend.substation.application.dto.EquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaEquipoFila;
import com.app.usochicamochabackend.substation.application.dto.HojaVidaEquipoResponse;
import com.app.usochicamochabackend.substation.application.dto.MedidaResponse;
import com.app.usochicamochabackend.substation.application.dto.MedidaValorRequest;
import com.app.usochicamochabackend.substation.application.dto.MedidaValorResponse;
import com.app.usochicamochabackend.substation.application.dto.SubsistemaRequest;
import com.app.usochicamochabackend.substation.application.dto.SubsistemaResponse;
import com.app.usochicamochabackend.substation.application.port.SubstationCatalogAdminUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationEjecucionUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationEquiposUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationHojaVidaUseCase;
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
import com.app.usochicamochabackend.substation.infrastructure.repository.EquipoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import jakarta.persistence.EntityManager;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Electromecánico (V59): el motor compartido entre especialidades (D10), los subsistemas (D12), las medidas de
 * los elementos (D13) y los componentes críticos (pregunta 21).
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SubstationElectromecanicoIntegrationTest {

    @MockitoBean
    private com.app.usochicamochabackend.substation.application.port.SubstationEventosPort eventos;

    @Autowired private SubstationEjecucionUseCase ejecucionUseCase;
    @Autowired private SubstationCatalogAdminUseCase catalogAdminUseCase;
    @Autowired private SubstationEquiposUseCase equiposUseCase;
    @Autowired private SubstationHojaVidaUseCase hojaVidaUseCase;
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
    private EstacionEntity ayalas;
    private ActividadEntity inspeccionElectrica;
    private ActividadEntity inspeccionMecanica;
    private ConjuntoEntity motores;     // Eléctrico
    private ConjuntoEntity motor;       // Electromecánico
    private ConjuntoEntity valvulas;    // Electromecánico, uno por estación
    private ElementoEntity borneras;    // Eléctrico
    private ElementoEntity alineacion;  // Electromecánico
    private ElementoEntity rodamientos; // Electromecánico
    private ElementoEntity mariposa;    // Electromecánico

    @BeforeEach
    void setUp() {
        UserEntity user = userRepositoryJpa.save(UserEntity.builder()
                .username("mecanico.em").fullName("Orlando Rodríguez").email("em@example.com")
                .role("OPERARIO").password("x").status(true).build());
        usuario = new UserPrincipal(user.getId(), user.getUsername());

        DisciplinaEntity electrico = disciplinaRepository.save(DisciplinaEntity.builder().capturaMovil(true).codigo("ELECTRICO").nombre("Eléctrico")
                .conjuntos(DisciplinaEntity.CONJUNTOS_OPCIONAL).usaElementos(true).usaEquipos(true).usaRepuestos(true).build());
        DisciplinaEntity electromecanico = disciplinaRepository.save(DisciplinaEntity.builder().capturaMovil(true).codigo("ELECTROMECANICO")
                .nombre("Electromecánico").conjuntos(DisciplinaEntity.CONJUNTOS_OBLIGATORIO).usaElementos(true)
                .usaEquipos(true).usaRepuestos(true).usaCriticos(true).build());
        ayalas = estacionRepository.save(EstacionEntity.builder()
                .nombre("Ayalas").tipo("BOMBEO").frecuenciaBase("TRIMESTRAL").status(true).build());
        inspeccionElectrica = actividadRepository.save(ActividadEntity.builder().capturaMovilHabilitada(true).nombre("Inspección eléctrica")
                .disciplina(electrico).capturaMovilHabilitada(true).status(true).build());
        inspeccionMecanica = actividadRepository.save(ActividadEntity.builder().capturaMovilHabilitada(true).nombre("Inspección equipos electromecánicos")
                .disciplina(electromecanico).capturaMovilHabilitada(true).status(true).build());

        motores = conjuntoRepository.save(ConjuntoEntity.builder().nombre("Motores").disciplina(electrico)
                .variosEquipos(true).llevaHoras(true).build());
        motor = conjuntoRepository.save(ConjuntoEntity.builder().nombre("Motor").disciplina(electromecanico)
                .variosEquipos(true).build());
        valvulas = conjuntoRepository.save(ConjuntoEntity.builder().nombre("Válvulas").disciplina(electromecanico).build());
        borneras = elementoRepository.save(ElementoEntity.builder().nombre("Borneras de potencia").disciplina(electrico).build());
        alineacion = elementoRepository.save(ElementoEntity.builder().nombre("Alineación láser").disciplina(electromecanico).build());
        rodamientos = elementoRepository.save(ElementoEntity.builder().nombre("Rodamientos").disciplina(electromecanico).build());
        mariposa = elementoRepository.save(ElementoEntity.builder().nombre("Válvulas mariposa").disciplina(electromecanico).build());
        meter(motores, borneras);
        meter(motor, alineacion);
        meter(motor, rodamientos);
        meter(valvulas, mariposa);
    }

    private void meter(ConjuntoEntity conjunto, ElementoEntity elemento) {
        conjuntoElementoRepository.save(ConjuntoElementoEntity.builder().conjunto(conjunto).elemento(elemento).build());
    }

    /** El Motor 1, creado en «Motores» de Eléctrico y compartido con «Motor» de Electromecánico. */
    private EquipoResponse motorCompartido(Long subsistemaId) {
        return equiposUseCase.crearEquipo(new EquipoRequest(ayalas.getId(), motores.getId(), "Motor eléctrico 1", null,
                null, "Siemens", null, "200 HP", null, null, null, null, null, null, List.of(motor.getId()), subsistemaId), usuario);
    }

    private EjecucionRequest visitaMecanica(String resultado, List<Long> conjuntos, List<ElementoMarcadoRequest> marcas) {
        LocalDate fecha = LocalDate.of(2026, 3, 22);
        return new EjecucionRequest(fecha, fecha.getMonthValue(), 1, ayalas.getId(), "ELECTROMECANICO",
                "PREVENTIVO", "INSPECCION", inspeccionMecanica.getId(), null, null, resultado,
                "Se alinea el motor con la bomba", null, UUID.randomUUID(), null,
                conjuntos, null, null, null, marcas, null, null, null);
    }

    private EjecucionEditRequest edicion(EjecucionResponse v, List<ElementoMarcadoRequest> marcas) {
        return new EjecucionEditRequest(v.fecha(), v.mesEjecucion(), v.semanaEjecucion(), v.tipoMantenimiento(),
                v.tipoActividad(), v.actividadId(), v.motivoNoCatalogado(), v.resultado(), v.observaciones(),
                v.descripcionLibre(), "Corrección de las medidas de la alineación", null, null, null, null, marcas, null, null, null);
    }

    /** Guarda en Configuración las medidas de «Alineación láser» y devuelve las tres, en su orden. */
    private List<MedidaResponse> medidasDeAlineacion() {
        catalogAdminUseCase.guardarElementosConjunto(motor.getId(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(alineacion.getId(), null, false, List.of(), null, null, List.of(
                        new ConjuntoElementosRequest.MedidaItem(null, "desalineación horizontal inicial", "NUMERO", "mm",
                                new BigDecimal("-10"), new BigDecimal("10"), false, null),
                        new ConjuntoElementosRequest.MedidaItem(null, "Pata coja", "SI_NO", null, null, null, null, null),
                        new ConjuntoElementosRequest.MedidaItem(null, "Resultado", "OPCION", null, null, null, null,
                                List.of("Dentro de tolerancia", "Aceptable con observación", "Fuera de tolerancia")))),
                new ConjuntoElementosRequest.Item(rodamientos.getId(), null, false))), usuario);
        return elementoDe(motor, alineacion).medidas();
    }

    private ElementoDeConjuntoResponse elementoDe(ConjuntoEntity conjunto, ElementoEntity elemento) {
        return catalogAdminUseCase.listarConjuntos("ELECTROMECANICO", false).stream()
                .filter(c -> c.id().equals(conjunto.getId())).findFirst().orElseThrow()
                .elementos().stream().filter(e -> e.id().equals(elemento.getId())).findFirst().orElseThrow();
    }

    private static ElementoMarcadoResponse marca(EjecucionResponse v, ElementoEntity elemento) {
        return v.elementos().stream().filter(m -> m.id().equals(elemento.getId())).findFirst().orElseThrow();
    }

    // ---------------------------------------------------------------------
    // D10: el mismo equipo visto desde cada especialidad
    // ---------------------------------------------------------------------

    @Test
    void elMotorCompartidoApareceEnElConjuntoDeCadaDisciplinaYLlevaSusHoras() {
        EquipoResponse m1 = motorCompartido(null);
        assertEquals(List.of(motores.getId(), motor.getId()).stream().sorted().toList(), m1.conjuntoIds());
        assertEquals(List.of("ELECTRICO", "ELECTROMECANICO"), m1.disciplinas());
        assertEquals(motores.getId(), m1.conjuntoId(), "El de origen sigue siendo el de Eléctrico");
        assertTrue(m1.llevaHoras(), "El horómetro es del equipo: lo pide Motores");

        // El móvil de Electromecánico lo recibe y lo puede elegir en «Motor».
        assertTrue(equiposUseCase.equiposDeDisciplina("ELECTROMECANICO").stream().anyMatch(e -> e.id().equals(m1.id())));
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visitaMecanica("CONFORME", List.of(motor.getId()),
                List.of(new ElementoMarcadoRequest(motor.getId(), rodamientos.getId(), null, m1.id()))), usuario);
        assertEquals(m1.id(), marca(v, rodamientos).equipoId());

        // La hoja de vida de Electromecánico lo muestra en «Motor», con los elementos de esa especialidad.
        HojaVidaEquipoFila fila = hojaVidaUseCase.hojaVidaEstacion(ayalas.getId(), "ELECTROMECANICO", 2026).equipos().stream()
                .filter(f -> f.equipoId().equals(m1.id())).findFirst().orElseThrow();
        assertEquals("Motor", fila.conjuntoNombre());
        assertTrue(fila.compartido());
        HojaVidaEquipoResponse hvMecanica = hojaVidaUseCase.hojaVidaEquipo(m1.id(), "ELECTROMECANICO", 2026);
        List<String> elementosMecanicos = hvMecanica.elementos().stream().map(HojaVidaEquipoResponse.Elemento::nombre).toList();
        assertTrue(elementosMecanicos.containsAll(List.of("Alineación láser", "Rodamientos")));
        assertFalse(elementosMecanicos.contains("Borneras de potencia"), "Las borneras son del electricista");
        HojaVidaEquipoResponse hvElectrica = hojaVidaUseCase.hojaVidaEquipo(m1.id(), "ELECTRICO", 2026);
        assertEquals(List.of("Borneras de potencia"), hvElectrica.elementos().stream().map(HojaVidaEquipoResponse.Elemento::nombre).toList());
        // QA 2026-12-17: la ficha (y su hoja del Excel) dice el conjunto de cada disciplina, no el de origen.
        assertEquals("Motor", hvMecanica.equipo().conjuntoNombre());
        assertEquals(motor.getId(), hvMecanica.equipo().conjuntoId());
        assertEquals("Motores", hvElectrica.equipo().conjuntoNombre());
    }

    @Test
    void unaWebAnteriorQueEditaElEquipoSinMandarLosConjuntosNoLosQuita() {
        EquipoResponse m1 = motorCompartido(null);
        EquipoResponse editado = equiposUseCase.actualizarEquipo(m1.id(), new EquipoRequest(ayalas.getId(), motores.getId(),
                "Motor eléctrico 1", null, "M-01", "Siemens", null, "200 HP", null, null, null, null, null, null), usuario);
        assertEquals(m1.conjuntoIds(), editado.conjuntoIds());

        // Con la lista vacía queda solo en el de origen (Electromecánico lo sigue viendo por la disciplina, sin conjunto).
        EquipoResponse soloOrigen = equiposUseCase.actualizarEquipo(m1.id(), new EquipoRequest(ayalas.getId(), motores.getId(),
                "Motor eléctrico 1", List.of("ELECTROMECANICO"), null, null, null, null, null, null, null, null, null, null,
                List.of(), null), usuario);
        assertEquals(List.of(motores.getId()), soloOrigen.conjuntoIds());
        assertEquals(List.of("ELECTRICO", "ELECTROMECANICO"), soloOrigen.disciplinas());
    }

    @Test
    void elEquipoQueCreaLaPrimeraVisitaLoEncuentraLaSiguienteYNoSeDuplica() {
        for (int i = 0; i < 2; i++) {
            ejecucionUseCase.registrarEjecucion(visitaMecanica("CONFORME", List.of(valvulas.getId()),
                    List.of(new ElementoMarcadoRequest(valvulas.getId(), mariposa.getId(), null))), usuario);
            entityManager.flush();
            entityManager.clear();
        }
        assertEquals(1, equipoRepository.activosEnConjunto(ayalas.getId(), valvulas.getId()).size());
    }

    // ---------------------------------------------------------------------
    // D13: medidas de los elementos
    // ---------------------------------------------------------------------

    @Test
    void configuracionDefineLasMedidasYElMovilLasRecibeConElElemento() {
        List<MedidaResponse> medidas = medidasDeAlineacion();
        assertEquals(List.of("Desalineación horizontal inicial", "Pata coja", "Resultado"),
                medidas.stream().map(MedidaResponse::nombre).toList());
        assertEquals("mm", medidas.get(0).unidad());
        assertEquals(List.of("Dentro de tolerancia", "Aceptable con observación", "Fuera de tolerancia"), medidas.get(2).opciones());
        assertTrue(elementoDe(motor, rodamientos).medidas().isEmpty());

        // Una web anterior que no manda medidas no las borra.
        catalogAdminUseCase.guardarElementosConjunto(motor.getId(), new ConjuntoElementosRequest(List.of(
                new ConjuntoElementosRequest.Item(alineacion.getId(), null, false),
                new ConjuntoElementosRequest.Item(rodamientos.getId(), null, false))), usuario);
        assertEquals(3, elementoDe(motor, alineacion).medidas().size());
    }

    @Test
    void configuracionRechazaUnaMedidaMalDefinida() {
        ResponseStatusException unaOpcion = assertThrows(ResponseStatusException.class, () ->
                catalogAdminUseCase.guardarElementosConjunto(motor.getId(), new ConjuntoElementosRequest(List.of(
                        new ConjuntoElementosRequest.Item(alineacion.getId(), null, false, List.of(), null, null, List.of(
                                new ConjuntoElementosRequest.MedidaItem(null, "Resultado", "OPCION", null, null, null, null,
                                        List.of("Dentro de tolerancia", "dentro de tolerancia")))))), usuario));
        assertEquals(HttpStatus.BAD_REQUEST, unaOpcion.getStatusCode(), "Dos opciones iguales cuentan como una");
        assertThrows(ResponseStatusException.class, () ->
                catalogAdminUseCase.guardarElementosConjunto(motor.getId(), new ConjuntoElementosRequest(List.of(
                        new ConjuntoElementosRequest.Item(alineacion.getId(), null, false, List.of(), null, null, List.of(
                                new ConjuntoElementosRequest.MedidaItem(null, "Desalineación", "NUMERO", "mm",
                                        new BigDecimal("10"), new BigDecimal("-10"), false, null))))), usuario));
        assertThrows(ResponseStatusException.class, () ->
                catalogAdminUseCase.guardarElementosConjunto(motor.getId(), new ConjuntoElementosRequest(List.of(
                        new ConjuntoElementosRequest.Item(alineacion.getId(), null, false, List.of(), null, null, List.of(
                                new ConjuntoElementosRequest.MedidaItem(null, "Desalineación", "TEXTO", null, null, null, null, null))))),
                        usuario));
    }

    @Test
    void desdeElMovilLasMedidasSeNormalizanYLoQueNoCuadraSeDescarta() {
        EquipoResponse m1 = motorCompartido(null);
        List<MedidaResponse> medidas = medidasDeAlineacion();
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visitaMecanica("CONFORME", List.of(motor.getId()), List.of(
                new ElementoMarcadoRequest(motor.getId(), alineacion.getId(), null, m1.id(), null, null, null, List.of(
                        new MedidaValorRequest(medidas.get(0).id(), "0,12"),
                        new MedidaValorRequest(medidas.get(1).id(), "sí"),
                        new MedidaValorRequest(medidas.get(2).id(), "dentro de tolerancia"))),
                new ElementoMarcadoRequest(motor.getId(), rodamientos.getId(), null, m1.id(), null, null, null, List.of(
                        // De otro elemento: no vale aquí.
                        new MedidaValorRequest(medidas.get(0).id(), "1"))))), usuario);

        assertEquals(List.of("0.12", "SI", "Dentro de tolerancia"),
                marca(v, alineacion).medidas().stream().map(MedidaValorResponse::valor).toList());
        assertEquals("mm", marca(v, alineacion).medidas().get(0).unidad());
        assertTrue(marca(v, rodamientos).medidas().isEmpty());

        // La hoja de vida del equipo las muestra, legibles, en la visita y en la historia del elemento.
        String elementos = hojaVidaUseCase.visitasDeEquipo(m1.id(), "ELECTROMECANICO", 2026, false, false,
                org.springframework.data.domain.PageRequest.of(0, 10)).getContent().get(0).elementos();
        assertTrue(elementos.contains("Alineación láser [Desalineación horizontal inicial 0.12 mm; Pata coja Sí; Resultado Dentro de tolerancia]"), elementos);
        HojaVidaEquipoResponse.Elemento enHoja = hojaVidaUseCase.hojaVidaEquipo(m1.id(), "ELECTROMECANICO", 2026).elementos().stream()
                .filter(e -> e.nombre().equals("Alineación láser")).findFirst().orElseThrow();
        assertTrue(enHoja.historia().get(0).nota().contains("Pata coja Sí"), enHoja.historia().get(0).nota());

        // Fuera de rango: se guarda igual y queda marcada para avisar (el rango avisa, no bloquea).
        EjecucionResponse fuera = ejecucionUseCase.registrarEjecucion(visitaMecanica("CONFORME", List.of(motor.getId()), List.of(
                new ElementoMarcadoRequest(motor.getId(), alineacion.getId(), null, m1.id(), null, null, null, List.of(
                        new MedidaValorRequest(medidas.get(0).id(), "25"),
                        new MedidaValorRequest(medidas.get(2).id(), "Fuera de tolerancia"))))), usuario);
        List<MedidaValorResponse> medidasFuera = marca(fuera, alineacion).medidas();
        assertEquals(List.of("25", "Fuera de tolerancia"), medidasFuera.stream().map(MedidaValorResponse::valor).toList());
        assertTrue(medidasFuera.get(0).fueraDeRango());
        assertFalse(medidasFuera.get(1).fueraDeRango());
        assertFalse(marca(v, alineacion).medidas().get(0).fueraDeRango());
        String notaFuera = hojaVidaUseCase.visitasDeEquipo(m1.id(), "ELECTROMECANICO", 2026, false, false,
                org.springframework.data.domain.PageRequest.of(0, 10)).getContent().stream()
                .map(x -> x.elementos()).filter(e -> e.contains("25 mm")).findFirst().orElseThrow();
        assertTrue(notaFuera.contains("Desalineación horizontal inicial 25 mm (fuera de rango: " + medidasFuera.get(0).rango() + ")"), notaFuera);
    }

    @Test
    void alEditarUnaMedidaQueNoCuadraEsUnErrorYQuitarElElementoSeLlevaSusMedidas() {
        EquipoResponse m1 = motorCompartido(null);
        List<MedidaResponse> medidas = medidasDeAlineacion();
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visitaMecanica("CONFORME", List.of(motor.getId()), List.of(
                new ElementoMarcadoRequest(motor.getId(), alineacion.getId(), null, m1.id(), null, null, null, List.of(
                        new MedidaValorRequest(medidas.get(0).id(), "0.5"))),
                new ElementoMarcadoRequest(motor.getId(), rodamientos.getId(), null, m1.id()))), usuario);

        assertThrows(BadRequestException.class, () -> ejecucionUseCase.editarEjecucion(v.id(), edicion(v, List.of(
                new ElementoMarcadoRequest(motor.getId(), alineacion.getId(), null, m1.id(), null, null, null, List.of(
                        new MedidaValorRequest(medidas.get(0).id(), "once"))))), usuario));

        EjecucionResponse corregida = ejecucionUseCase.editarEjecucion(v.id(), edicion(v, List.of(
                new ElementoMarcadoRequest(motor.getId(), alineacion.getId(), null, m1.id(), null, null, null, List.of(
                        new MedidaValorRequest(medidas.get(0).id(), "-0.250"),
                        new MedidaValorRequest(medidas.get(1).id(), "No"))),
                new ElementoMarcadoRequest(motor.getId(), rodamientos.getId(), null, m1.id()))), usuario);
        assertEquals(List.of("-0.25", "NO"), marca(corregida, alineacion).medidas().stream().map(MedidaValorResponse::valor).toList());
        assertTrue(corregida.ediciones().get(0).cambios().stream().anyMatch(c -> c.despues() != null
                && String.valueOf(c.despues()).contains("Desalineación horizontal inicial -0.25 mm")), "La edición queda en el historial");

        EjecucionResponse sinAlineacion = ejecucionUseCase.editarEjecucion(v.id(), edicion(corregida, List.of(
                new ElementoMarcadoRequest(motor.getId(), rodamientos.getId(), null, m1.id()))), usuario);
        assertEquals(List.of(rodamientos.getId()), sinAlineacion.elementos().stream().map(ElementoMarcadoResponse::id).toList());
        entityManager.flush();
        assertEquals(0L, entityManager.createQuery("SELECT COUNT(m) FROM EjecucionMedidaEntity m", Long.class).getSingleResult());
    }

    // ---------------------------------------------------------------------
    // Pregunta 21: componentes críticos
    // ---------------------------------------------------------------------

    @Test
    void elComponenteCriticoSeGuardaConCualquierResultadoYSoloDondeLaDisciplinaLoPregunta() {
        EquipoResponse m1 = motorCompartido(null);
        EjecucionResponse conforme = ejecucionUseCase.registrarEjecucion(visitaMecanica("CONFORME", List.of(motor.getId()), List.of(
                new ElementoMarcadoRequest(motor.getId(), rodamientos.getId(), null, m1.id(), null, null, true, null))), usuario);
        assertTrue(marca(conforme, rodamientos).critico(), "Intervenir un componente crítico no es un hallazgo");

        LocalDate fecha = LocalDate.of(2026, 3, 23);
        EjecucionResponse electrica = ejecucionUseCase.registrarEjecucion(new EjecucionRequest(fecha, 3, 1, ayalas.getId(), "ELECTRICO",
                "PREVENTIVO", "INSPECCION", inspeccionElectrica.getId(), null, null, "CONFORME", "Revisión de borneras",
                null, UUID.randomUUID(), null, List.of(motores.getId()), null, null, null, List.of(
                        new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, m1.id(), null, null, true, null)),
                null, null, null), usuario);
        assertFalse(marca(electrica, borneras).critico(), "Eléctrico no hace la pregunta 21");
    }

    // ---------------------------------------------------------------------
    // D12: subsistemas
    // ---------------------------------------------------------------------

    @Test
    void losSubsistemasSonUnicosPorEstacionYNoSeQuitanConEquipos() {
        SubsistemaResponse s1 = equiposUseCase.crearSubsistema(new SubsistemaRequest(ayalas.getId(), "subsistema 1", null), usuario);
        assertEquals("Subsistema 1", s1.nombre());
        ResponseStatusException repetido = assertThrows(ResponseStatusException.class, () ->
                equiposUseCase.crearSubsistema(new SubsistemaRequest(ayalas.getId(), "SUBSISTEMA 1", null), usuario));
        assertEquals(HttpStatus.CONFLICT, repetido.getStatusCode());

        EquipoResponse m1 = motorCompartido(s1.id());
        assertEquals("Subsistema 1", m1.subsistemaNombre());
        assertEquals("Subsistema 1", hojaVidaUseCase.hojaVidaEstacion(ayalas.getId(), "ELECTROMECANICO", 2026).equipos().stream()
                .filter(f -> f.equipoId().equals(m1.id())).findFirst().orElseThrow().subsistemaNombre());
        assertEquals(1L, equiposUseCase.subsistemas(ayalas.getId()).get(0).equipos());

        ResponseStatusException conEquipos = assertThrows(ResponseStatusException.class, () ->
                equiposUseCase.cambiarEstadoSubsistema(s1.id(), false, usuario));
        assertEquals(HttpStatus.CONFLICT, conEquipos.getStatusCode());

        // Sin subsistema (lista de conjuntos presente = cliente nuevo): se puede quitar.
        equiposUseCase.actualizarEquipo(m1.id(), new EquipoRequest(ayalas.getId(), motores.getId(), "Motor eléctrico 1", null,
                null, null, null, null, null, null, null, null, null, null, List.of(motor.getId()), null), usuario);
        assertFalse(equiposUseCase.cambiarEstadoSubsistema(s1.id(), false, usuario).activo());
    }

    // ---------------------------------------------------------------------
    // Prueba de QA de usuario nuevo (2026-12-21)
    // ---------------------------------------------------------------------

    /** Un equipo cargado solo en Electromecánico («Motor»), como el Motor A1 de Ayalas. */
    private EquipoResponse motorSoloDeElectromecanico(String nombre) {
        return equiposUseCase.crearEquipo(new EquipoRequest(ayalas.getId(), motor.getId(), nombre, null,
                null, null, null, null, null, null, null, null, null, null, List.of(), null), usuario);
    }

    private EjecucionRequest visitaElectrica(List<Long> conjuntos, List<ElementoMarcadoRequest> marcas,
            List<ElementoOtroRequest> otros, List<RepuestoVisitaRequest> repuestos) {
        LocalDate fecha = LocalDate.of(2026, 3, 25);
        return new EjecucionRequest(fecha, fecha.getMonthValue(), 1, ayalas.getId(), "ELECTRICO",
                "PREVENTIVO", "INSPECCION", inspeccionElectrica.getId(), null, null, "CONFORME",
                "Revisión de motores", null, UUID.randomUUID(), null,
                conjuntos, null, null, null, marcas, otros, repuestos, null, null, null);
    }

    @Test
    void elegirEnEletricoUnMotorQueSoloEstabaEnElectromecanicoLoVinculaSinCrearOtro() {
        EquipoResponse a1 = motorSoloDeElectromecanico("Motor A1");
        long antes = equipoRepository.count();

        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visitaElectrica(List.of(motores.getId()),
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, a1.id())), null, null), usuario);

        assertEquals(a1.id(), marca(v, borneras).equipoId(), "La marca va al motor que ya existía");
        assertEquals(antes, equipoRepository.count(), "No se crea un segundo equipo para la misma máquina");
        EquipoResponse vinculado = equiposUseCase.equiposDeDisciplina("ELECTRICO").stream()
                .filter(e -> e.id().equals(a1.id())).findFirst().orElseThrow();
        assertTrue(vinculado.conjuntoIds().contains(motores.getId()), "Ahora aparece también en «Motores» de Eléctrico");
        assertEquals(motor.getId(), vinculado.conjuntoId(), "Su conjunto de origen no cambia");
    }

    @Test
    void enUnConjuntoDeUnoPorEstacionSeVinculaSoloSiTodaviaNoTieneElSuyo() {
        ConjuntoEntity tablero = conjuntoRepository.save(ConjuntoEntity.builder().nombre("Tablero").disciplina(motores.getDisciplina()).build());
        ElementoEntity breaker = elementoRepository.save(ElementoEntity.builder().nombre("Breaker").disciplina(motores.getDisciplina()).build());
        meter(tablero, breaker);
        EquipoResponse a1 = motorSoloDeElectromecanico("Motor A1");
        EquipoResponse a2 = motorSoloDeElectromecanico("Motor A2");

        EjecucionResponse v1 = ejecucionUseCase.registrarEjecucion(visitaElectrica(List.of(tablero.getId()),
                List.of(new ElementoMarcadoRequest(tablero.getId(), breaker.getId(), null, a1.id())), null, null), usuario);
        assertEquals(a1.id(), marca(v1, breaker).equipoId());

        // Ya tiene el suyo: otro de Electromecánico no entra, la marca va al que tiene.
        EjecucionResponse v2 = ejecucionUseCase.registrarEjecucion(visitaElectrica(List.of(tablero.getId()),
                List.of(new ElementoMarcadoRequest(tablero.getId(), breaker.getId(), null, a2.id())), null, null), usuario);
        assertEquals(a1.id(), marca(v2, breaker).equipoId());
        assertFalse(equipoRepository.findById(a2.id()).orElseThrow().estaEn(tablero.getId()));
    }

    @Test
    void unEquipoQueYaEstaEnOtroConjuntoDeLaDisciplinaNoSeVincula() {
        EquipoResponse m1 = motorCompartido(null); // ya está en «Motores» de Eléctrico
        ConjuntoEntity tablero = conjuntoRepository.save(ConjuntoEntity.builder().nombre("Tablero").disciplina(motores.getDisciplina()).build());
        ElementoEntity breaker = elementoRepository.save(ElementoEntity.builder().nombre("Breaker").disciplina(motores.getDisciplina()).build());
        meter(tablero, breaker);

        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visitaElectrica(List.of(tablero.getId()),
                List.of(new ElementoMarcadoRequest(tablero.getId(), breaker.getId(), null, m1.id())), null, null), usuario);

        assertNotEquals(m1.id(), marca(v, breaker).equipoId(), "Se crea el del tablero como antes");
        assertFalse(equipoRepository.findById(m1.id()).orElseThrow().estaEn(tablero.getId()));
    }

    @Test
    void unRepuestoSePuedeCambiarEnUnElementoEscritoConOtro() {
        EquipoResponse m1 = motorCompartido(null);
        EjecucionResponse v = ejecucionUseCase.registrarEjecucion(visitaElectrica(List.of(motores.getId()), null,
                List.of(new ElementoOtroRequest(motores.getId(), "contactor  principal", m1.id())),
                List.of(new RepuestoVisitaRequest(m1.id(), motores.getId(), null, null, null, "Contactor 3P 40 A",
                        BigDecimal.ONE, null, "Contactor principal"))), usuario);

        assertEquals(1, v.repuestos().size(), "El repuesto no se pierde");
        RepuestoVisitaResponse r = v.repuestos().get(0);
        assertEquals("Contactor principal", r.elementoNombre());
        assertEquals("Contactor 3P 40 A", r.repuestoNombre());
        assertEquals(m1.id(), r.equipoId());
        Long elementoDeLaMarca = v.elementos().stream().filter(m -> "Contactor principal".equals(m.nombre()))
                .findFirst().orElseThrow().id();
        assertEquals(elementoDeLaMarca, r.elementoId(), "Es el mismo elemento que dejó la marca «Otro»");
        assertTrue(conjuntoElementoRepository.findByConjunto_IdAndElemento_Id(motores.getId(), elementoDeLaMarca)
                .orElseThrow().getProvisional(), "Queda por revisar en Configuración");
    }

    @Test
    void elHallazgoAbiertoDeOtraDisciplinaSeAvisaEnLaHojaDeVidaDeEsta() {
        EquipoResponse m1 = motorCompartido(null);
        LocalDate fecha = LocalDate.of(2026, 3, 25);
        ejecucionUseCase.registrarEjecucion(new EjecucionRequest(fecha, 3, 1, ayalas.getId(), "ELECTRICO",
                "PREVENTIVO", "INSPECCION", inspeccionElectrica.getId(), null, null, "CON_HALLAZGOS",
                "Borne recalentado", null, UUID.randomUUID(), null, List.of(motores.getId()), null, null, null,
                List.of(new ElementoMarcadoRequest(motores.getId(), borneras.getId(), null, m1.id(), true, "Borne T2")),
                null, null, null, null, null, null), usuario);

        HojaVidaEquipoFila fila = hojaVidaUseCase.hojaVidaEstacion(ayalas.getId(), "ELECTROMECANICO", 2026).equipos().stream()
                .filter(f -> f.equipoId().equals(m1.id())).findFirst().orElseThrow();
        assertNotEquals(HojaVidaEquipoFila.HALLAZGO_ABIERTO, fila.estado(), "El estado sigue siendo de Electromecánico");
        assertEquals(java.util.Map.of("Eléctrico", 1), fila.hallazgosEnOtras());
        assertEquals(java.util.Map.of("Eléctrico", 1),
                hojaVidaUseCase.hojaVidaEquipo(m1.id(), "ELECTROMECANICO", 2026).hallazgosEnOtras());
        // En Eléctrico es suyo: no se repite como «de otra».
        assertEquals(java.util.Map.of(), hojaVidaUseCase.hojaVidaEstacion(ayalas.getId(), "ELECTRICO", 2026).equipos().stream()
                .filter(f -> f.equipoId().equals(m1.id())).findFirst().orElseThrow().hallazgosEnOtras());
    }
}
