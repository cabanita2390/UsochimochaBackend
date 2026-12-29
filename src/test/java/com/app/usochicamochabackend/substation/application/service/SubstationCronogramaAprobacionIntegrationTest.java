package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.common.excel.reporte.MotorReportes;
import com.app.usochicamochabackend.common.excel.reporte.PeticionReporte;
import com.app.usochicamochabackend.substation.application.dto.*;
import com.app.usochicamochabackend.substation.application.port.SubstationCronogramaUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationEjecucionUseCase;
import com.app.usochicamochabackend.substation.application.port.SubstationEventosPort;
import com.app.usochicamochabackend.substation.infrastructure.entity.ActividadEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ProgramacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ActividadRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.DisciplinaRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EstacionRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ProgramacionRepository;
import jakarta.persistence.EntityManager;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** V76: el supervisor arma el cronograma, pide aprobación para modificarlo y las citas se acomodan por semana. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SubstationCronogramaAprobacionIntegrationTest {

    @MockitoBean private SubstationEventosPort eventos;
    @Autowired private SubstationCronogramaUseCase cronograma;
    @Autowired private SubstationEjecucionUseCase ejecuciones;
    @Autowired private MotorReportes motor;
    @Autowired private CalendarioMantenimiento calendario;
    @Autowired private UserRepositoryJpa usuarios;
    @Autowired private DisciplinaRepository disciplinas;
    @Autowired private EstacionRepository estaciones;
    @Autowired private ActividadRepository actividades;
    @Autowired private ProgramacionRepository programacion;
    @Autowired private EntityManager em;

    private int anio;
    private UserPrincipal admin;
    private UserPrincipal supervisor;
    private UserPrincipal otroSupervisor;
    private EstacionEntity ayalas;
    private EstacionEntity surba;
    private ActividadEntity pintura;

    @BeforeEach
    void setUp() {
        anio = calendario.anioActual() + 1; // todos los meses abiertos
        admin = usuario("jefe", "ADMIN");
        supervisor = usuario("supervisa", "SUPERVISOR_OPERATIVO");
        otroSupervisor = usuario("otra", "SUPERVISOR_OPERATIVO");
        DisciplinaEntity civil = disciplinas.save(DisciplinaEntity.builder().capturaMovil(true).codigo("CIVIL").nombre("Civil").orden(1).build());
        ayalas = estacion("Ayalas");
        surba = estacion("Surba");
        pintura = actividades.save(ActividadEntity.builder().capturaMovilHabilitada(true).nombre("Pintura muros")
                .disciplina(civil).status(true).build());
    }

    private UserPrincipal usuario(String nombre, String rol) {
        UserEntity u = usuarios.save(UserEntity.builder().username(nombre).fullName("Nombre " + nombre)
                .email(nombre + "@example.com").role(rol).password("x").status(true).build());
        return new UserPrincipal(u.getId(), u.getUsername());
    }

    private EstacionEntity estacion(String nombre) {
        return estaciones.save(EstacionEntity.builder().nombre(nombre).tipo("BOMBEO").frecuenciaBase("MENSUAL").status(true).build());
    }

    private void asignar(EstacionEntity e, Integer semana, UserPrincipal quien, Integer... meses) {
        cronograma.asignar(new AsignarCitasRequest(anio, pintura.getId(), List.of(e.getId()), List.of(meses), null, semana), quien);
        em.flush();
        em.clear();
    }

    private ProgramacionEntity cita(EstacionEntity e, int mes) {
        return programacion.findFirstByAnioAndMesAndEstacion_IdAndActividad_IdAndStatusTrueAndEstadoNot(
                anio, mes, e.getId(), pintura.getId(), ProgramacionEntity.RETIRADA).orElseThrow();
    }

    private static void responde(int codigo, org.junit.jupiter.api.function.Executable accion) {
        assertEquals(codigo, assertThrows(ResponseStatusException.class, accion).getStatusCode().value());
    }

    private CronogramaResponse ver(UserPrincipal quien) {
        em.flush();
        em.clear();
        return cronograma.obtenerCronograma(anio, null, quien);
    }

    /** El supervisor publica la primera vez y deja una cita nueva en borrador con su solicitud. */
    private Long publicadoYSolicitado() {
        asignar(ayalas, 2, supervisor, 3);
        cronograma.publicar(anio, null, supervisor);
        asignar(surba, null, supervisor, 4);
        return cronograma.solicitar(new SolicitudPublicacionRequest(anio, " Surba quedó por fuera "), supervisor).id();
    }

    @Test
    void laPrimeraPublicacionDelSupervisorNoNecesitaAprobacion_laModificacionSi() {
        asignar(ayalas, 2, supervisor, 3);
        assertFalse(ver(supervisor).necesitaAprobacion());
        responde(409, () -> cronograma.solicitar(new SolicitudPublicacionRequest(anio, "algo"), supervisor));
        assertEquals(1, cronograma.publicar(anio, null, supervisor).altas());

        asignar(surba, null, supervisor, 4);
        assertTrue(ver(supervisor).necesitaAprobacion());
        assertFalse(ver(admin).necesitaAprobacion());
        responde(409, () -> cronograma.publicar(anio, "sin permiso", supervisor));
        assertEquals(ProgramacionEntity.BORRADOR, cita(surba, 4).getEstado());
    }

    @Test
    void solicitar_exigeElPorque_yCongelaElBorradorDelSupervisor() {
        asignar(ayalas, null, supervisor, 3);
        cronograma.publicar(anio, null, supervisor);
        responde(409, () -> cronograma.solicitar(new SolicitudPublicacionRequest(anio, "sin cambios"), supervisor));
        asignar(surba, null, supervisor, 4);
        responde(400, () -> cronograma.solicitar(new SolicitudPublicacionRequest(anio, "  "), supervisor));

        Long id = cronograma.solicitar(new SolicitudPublicacionRequest(anio, " Surba quedó por fuera "), supervisor).id();
        SolicitudPublicacionResponse pendiente = ver(admin).solicitudPendiente();
        assertEquals("Surba quedó por fuera", pendiente.comentario());
        assertEquals(1, pendiente.altas());
        assertEquals(1, cronograma.solicitudesPendientes().size());

        Long citaSurba = cita(surba, 4).getId();
        responde(409, () -> cronograma.solicitar(new SolicitudPublicacionRequest(anio, "otra"), otroSupervisor));
        responde(409, () -> cronograma.quitar(citaSurba, supervisor));
        responde(409, () -> cronograma.descartarBorrador(anio, supervisor));
        responde(409, () -> cronograma.cambiarSemana(new CambiarSemanaRequest(List.of(citaSurba), 1), otroSupervisor));
        cronograma.cambiarSemana(new CambiarSemanaRequest(List.of(citaSurba), 1), admin); // el administrador sí

        responde(403, () -> cronograma.retirarSolicitud(id, otroSupervisor));
        cronograma.retirarSolicitud(id, supervisor);
        cronograma.quitar(citaSurba, supervisor);
        assertNull(ver(supervisor).solicitudPendiente());
    }

    @Test
    void aprobar_publicaConElPorqueDelSupervisor() {
        Long id = publicadoYSolicitado();
        responde(403, () -> cronograma.aprobarSolicitud(id, null, supervisor));
        assertEquals(1, cronograma.aprobarSolicitud(id, "De acuerdo", admin).altas());

        assertEquals(ProgramacionEntity.PUBLICADA, cita(surba, 4).getEstado());
        PublicacionResponse ultima = cronograma.historialPublicaciones(anio).get(0);
        assertEquals("Surba quedó por fuera", ultima.comentario());
        SolicitudPublicacionResponse s = cronograma.historialSolicitudes(anio).get(0);
        // El historial de la web une la publicación con la solicitud para decir quién la pidió y quién la aprobó.
        assertEquals(cronograma.historialPublicaciones(anio).get(0).id(), s.publicacionId());
        assertEquals("APROBADA", s.estado());
        assertEquals("De acuerdo", s.respuesta());
        assertEquals("Nombre jefe", s.respondidaPor());
        responde(409, () -> cronograma.aprobarSolicitud(id, null, admin));
        responde(409, () -> cronograma.rechazarSolicitud(id, "tarde", admin));
    }

    @Test
    void rechazar_pideMotivo_yDejaElBorradorParaCorregirlo() {
        Long id = publicadoYSolicitado();
        responde(400, () -> cronograma.rechazarSolicitud(id, " ", admin));
        responde(403, () -> cronograma.rechazarSolicitud(id, "no", supervisor));
        cronograma.rechazarSolicitud(id, "Mejor en mayo", admin);

        CronogramaResponse c = ver(supervisor);
        assertNull(c.solicitudPendiente());
        assertEquals("Mejor en mayo", c.ultimaRechazada().respuesta());
        assertEquals(1, c.borrador().altas());
        cronograma.quitar(cita(surba, 4).getId(), supervisor);
        assertNull(ver(supervisor).ultimaRechazada(), "sin borrador ya no hay nada que corregir");
    }

    @Test
    void siElAdministradorPublicaODescarta_laSolicitudQuedaRespondida() {
        publicadoYSolicitado();
        cronograma.publicar(anio, null, admin);
        assertEquals("APROBADA", cronograma.historialSolicitudes(anio).get(0).estado());

        asignar(surba, null, supervisor, 6);
        cronograma.solicitar(new SolicitudPublicacionRequest(anio, "una más"), supervisor);
        cronograma.descartarBorrador(anio, admin);
        assertEquals("RECHAZADA", cronograma.historialSolicitudes(anio).get(0).estado());
        assertTrue(cronograma.solicitudesPendientes().isEmpty());
    }

    private List<String> cambios(boolean deSolicitudes) {
        em.flush();
        em.clear();
        return cronograma.historialCambios(anio).stream().filter(c -> (c.solicitudId() != null) == deSolicitudes)
                .map(c -> c.tipo() + " " + c.estacionNombre() + " " + c.mes() + " " + c.semanaAntes() + ">" + c.semana()).toList();
    }

    @Test
    void historialCambios_guardaDeDondeADonde_yNoSePierdeAlRechazarDescartarNiDeshacer() {
        asignar(ayalas, 2, supervisor, 3, 5);
        cronograma.publicar(anio, null, supervisor);
        assertEquals(List.of("ALTA Ayalas 3 null>2", "ALTA Ayalas 5 null>2"), cambios(false));

        // De marzo semana 2 a abril semana 1, y mayo de la semana 2 a la 4.
        cronograma.quitar(cita(ayalas, 3).getId(), supervisor);
        asignar(ayalas, 1, supervisor, 4);
        cronograma.cambiarSemana(new CambiarSemanaRequest(List.of(cita(ayalas, 5).getId()), 4), supervisor);
        Long id = cronograma.solicitar(new SolicitudPublicacionRequest(anio, "Se corre la pintura"), supervisor).id();
        List<String> pedidos = List.of("BAJA Ayalas 3 2>null", "ALTA Ayalas 4 null>1", "SEMANA Ayalas 5 2>4");
        assertEquals(pedidos, cambios(true));
        cronograma.rechazarSolicitud(id, "Todavía no", admin);
        assertEquals(pedidos, cambios(true));
        assertEquals(2, cambios(false).size(), "lo rechazado no se publicó");

        cronograma.publicar(anio, "Ahora sí", admin);
        List<String> publicados = cambios(false);
        assertEquals(5, publicados.size());
        assertTrue(publicados.containsAll(pedidos));
        cronograma.deshacerUltimaPublicacion(anio, admin);
        cronograma.descartarBorrador(anio, admin);
        assertEquals(publicados, cambios(false));
    }

    @Test
    void semana_deUnaPublicada_pasaPorElBorrador_ySePuedeDeshacer() {
        asignar(ayalas, 2, admin, 3);
        assertEquals(2, cita(ayalas, 3).getSemana());
        cronograma.publicar(anio, null, admin);
        Long id = cita(ayalas, 3).getId();

        cronograma.cambiarSemana(new CambiarSemanaRequest(List.of(id), 4), admin);
        CronogramaResponse c = ver(admin);
        assertEquals(1, c.borrador().semanas());
        assertFalse(c.puedeDeshacer());
        assertEquals(4, c.citas().get(0).semana());
        assertEquals(2, c.citas().get(0).semanaPublicada());
        assertEquals(2, cita(ayalas, 3).getSemana(), "el móvil sigue viendo la publicada");
        ResumenBorradorResponse r = cronograma.resumenBorrador(anio);
        assertEquals(List.of(0, 0, 1), List.of(r.altas(), r.bajas(), r.semanas()));
        assertEquals("SEMANA", r.porEstacion().get(0).cambios().get(0).tipo());

        // Volver a la publicada no deja cambio.
        cronograma.cambiarSemana(new CambiarSemanaRequest(List.of(id), 2), admin);
        assertEquals(0, ver(admin).borrador().semanas());

        cronograma.cambiarSemana(new CambiarSemanaRequest(List.of(id), null), admin);
        assertEquals(1, cronograma.publicar(anio, "Se libera", admin).semanas());
        assertNull(cita(ayalas, 3).getSemana());
        assertTrue(ver(admin).puedeDeshacer());

        assertEquals(1, cronograma.deshacerUltimaPublicacion(anio, admin).semanas());
        assertEquals(2, cita(ayalas, 3).getSemana());
        assertTrue(cita(ayalas, 3).getCambioSemana());
        cronograma.descartarBorrador(anio, admin);
        assertEquals(0, ver(admin).borrador().semanas());
        assertEquals(2, cita(ayalas, 3).getSemana());
    }

    @Test
    void semana_noSeCambiaSiSeEjecutoSeQuitaONoTieneMes() {
        asignar(ayalas, 1, admin, 3, 5);
        cronograma.asignar(new AsignarCitasRequest(anio, pintura.getId(), List.of(surba.getId()), List.of(), true, null), admin);
        cronograma.publicar(anio, null, admin);
        Long sinMes = programacion.findByAnioAndStatusTrueAndEstado(anio, ProgramacionEntity.PUBLICADA).stream()
                .filter(p -> p.getMes() == null).findFirst().orElseThrow().getId();
        responde(400, () -> cronograma.cambiarSemana(new CambiarSemanaRequest(List.of(sinMes), 1), admin));
        responde(400, () -> cronograma.asignar(new AsignarCitasRequest(anio, pintura.getId(), List.of(ayalas.getId()), List.of(), true, 1), admin));

        Long marzo = cita(ayalas, 3).getId();
        cronograma.cambiarSemana(new CambiarSemanaRequest(List.of(marzo), 3), admin);
        visitar(marzo);
        assertEquals(0, ver(admin).borrador().semanas(), "al ejecutarse, el cambio de semana ya no espera publicación");
        responde(409, () -> cronograma.cambiarSemana(new CambiarSemanaRequest(List.of(marzo), 2), admin));

        Long mayo = cita(ayalas, 5).getId();
        cronograma.cambiarSemana(new CambiarSemanaRequest(List.of(mayo), 3), admin);
        cronograma.quitar(mayo, admin);
        assertEquals(0, ver(admin).borrador().semanas());
        responde(409, () -> cronograma.cambiarSemana(new CambiarSemanaRequest(List.of(mayo), 2), admin));
    }

    private void visitar(Long citaId) {
        ejecuciones.registrarEjecucion(new EjecucionRequest(LocalDate.of(anio, 3, 9), 3, 2, ayalas.getId(), "CIVIL",
                "PREVENTIVO", "MANTENIMIENTO", pintura.getId(), citaId, null, "CONFORME", "Hecho", null, UUID.randomUUID(),
                null, null, null, null, null, null, null), admin);
    }

    @Test
    void excel_traeLaGrillaConSemanasYUnaFilaPorCita_soloLoPublicado() throws Exception {
        asignar(ayalas, 2, admin, 3, 6);
        cronograma.publicar(anio, null, admin);
        visitar(cita(ayalas, 3).getId());
        asignar(surba, null, admin, 4); // borrador: no sale
        em.flush();
        em.clear();

        byte[] xlsx = motor.generar("estaciones-cronograma", PeticionReporte.de(null, null,
                Map.of("anio", String.valueOf(anio)), "jefe"), List.of("ROLE_SUPERVISOR_OPERATIVO")).contenido();
        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            String grilla = texto(libro, "Cronograma");
            assertTrue(grilla.contains("✓ S2"), grilla);
            assertTrue(grilla.contains("● S2"), grilla);
            assertFalse(grilla.contains("Surba"), grilla);
            String citas = texto(libro, "Citas");
            assertTrue(citas.contains("Ayalas|Civil|Pintura muros|Junio|Semana 2|Programada"), citas);
        }
    }

    private static String texto(XSSFWorkbook libro, String hoja) {
        StringBuilder sb = new StringBuilder();
        for (Row r : libro.getSheet(hoja)) {
            for (Cell c : r) {
                sb.append(c).append('|');
            }
            sb.append('\n');
        }
        return sb.toString();
    }
}
