package com.app.usochicamochabackend.order.application.service;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.catalog.infrastructure.entity.TipoVehiculoEntity;
import com.app.usochicamochabackend.machine.infrastructure.entity.MachineEntity;
import com.app.usochicamochabackend.order.application.dto.AssignOrderRequest;
import com.app.usochicamochabackend.order.application.dto.AssignVehicleOrderRequest;
import com.app.usochicamochabackend.order.application.dto.PendienteOrdenResponse;
import com.app.usochicamochabackend.order.application.port.AssignOrderUseCase;
import com.app.usochicamochabackend.order.application.port.AssignVehicleOrderUseCase;
import com.app.usochicamochabackend.order.application.port.GetAllOrdersUseCase;
import com.app.usochicamochabackend.order.application.port.GetPendientesOrdenUseCase;
import com.app.usochicamochabackend.order.infrastructure.entity.OrderEntity;
import com.app.usochicamochabackend.order.infrastructure.repository.OrderRepository;
import com.app.usochicamochabackend.review.infrastructure.entity.InspectionEntity;
import com.app.usochicamochabackend.vehicle.infrastructure.entity.VehicleEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspDetalleDocumentosEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspDetalleMecanicoEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspPreOperativaEntity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PendientesOrdenServiceIntegrationTest {

    @Autowired private GetPendientesOrdenUseCase servicio;
    @Autowired private OrderRepository ordenes;
    @Autowired private GetAllOrdersUseCase listado;
    @Autowired private AssignOrderUseCase crear;
    @Autowired private AssignVehicleOrderUseCase crearVehiculo;
    @Autowired private EntityManager em;

    private <T> T guardar(T entidad) {
        em.persist(entidad);
        return entidad;
    }

    private List<String> areas() {
        em.flush();
        em.clear();
        return servicio.pendientes().stream().map(p -> p.activo() + ": " + p.area()).toList();
    }

    private InspectionEntity inspeccion(MachineEntity m, int dia, String frenos, String aceite) {
        return guardar(InspectionEntity.builder().machine(m).dateStamp(LocalDateTime.of(2026, 12, dia, 8, 0))
                .brakeStatus(frenos).oilStatus(aceite).leakStatus("Óptimo").unexpected(false).build());
    }

    private void orden(InspectionEntity i, InspPreOperativaEntity v, String area, String estado) {
        guardar(OrderEntity.builder().inspection(i).vehicleInspection(v).status(estado)
                .description("Origen|" + area + "|Malo|detalle|Asignado").build());
    }

    @Test
    void deUnaMaquinaSoloCuentaSuUltimaInspeccionYLoMaloVaPrimero() {
        MachineEntity m = guardar(MachineEntity.builder().name("Retro").status(true).build());
        MachineEntity retirada = guardar(MachineEntity.builder().name("Vieja").status(false).build());
        inspeccion(m, 1, "Malo", "Malo");
        inspeccion(m, 2, "Óptimo", "Regular");
        inspeccion(retirada, 2, "Malo", "Malo");

        assertEquals(List.of("Retro: Nivel Aceite"), areas());
        PendienteOrdenResponse p = servicio.pendientes().get(0);
        assertEquals("REGULAR", p.nivel());
        assertEquals("MAQUINARIA", p.modulo());

        inspeccion(m, 3, "Malo", "Regular");
        assertEquals(List.of("Retro: Sistema Frenos", "Retro: Nivel Aceite"), areas());
    }

    @Test
    void lasOrdenesSeFiltranPorEjecutadas_yCadaModuloTieneSuConteo() {
        var antes = listado.conteos();
        InspectionEntity i = inspeccion(guardar(MachineEntity.builder().name("Retro").status(true).build()), 1, "Malo", "Malo");
        orden(i, null, "Frenos", "Pending");
        orden(i, null, "Aceite", null);
        orden(i, null, "Luces", "Completada");
        orden(i, null, "Vieja", "Done");
        TipoVehiculoEntity moto = guardar(TipoVehiculoEntity.builder().nombreTipo("Motocicleta").build());
        VehicleEntity m = guardar(VehicleEntity.builder().placa("MOT01X").idTipoVehiculo(moto.getId()).build());
        VehicleEntity sinTipo = guardar(VehicleEntity.builder().placa("SIN001").build());
        orden(null, guardar(InspPreOperativaEntity.builder().idVehiculo(m.getIdVehiculo()).vehiculo(m).kilometrajeReportado(1).loginUser("operario").fechaRegistro(LocalDateTime.of(2026, 12, 5, 7, 0)).build()), "Frenos", "Pending");
        orden(null, guardar(InspPreOperativaEntity.builder().idVehiculo(sinTipo.getIdVehiculo()).vehiculo(sinTipo).kilometrajeReportado(1).loginUser("operario").fechaRegistro(LocalDateTime.of(2026, 12, 5, 7, 0)).build()), "Frenos", "Completada");
        em.flush();

        var ahora = listado.conteos();
        assertEquals(List.of("MAQUINARIA 2 2", "VEHICULO 0 1", "MOTO 1 0"), java.util.stream.IntStream.range(0, 3)
                .mapToObj(n -> ahora.get(n).modulo() + " " + (ahora.get(n).porEjecutar() - antes.get(n).porEjecutar())
                        + " " + (ahora.get(n).completadas() - antes.get(n).completadas())).toList());
        assertTrue(ordenes.deMaquinaria(true, org.springframework.data.domain.PageRequest.of(0, 50)).stream()
                .allMatch(o -> List.of("Completada", "Done").contains(o.getStatus())));
    }

    @Test
    void unAreaConOrdenNoEstaPendiente_yVuelveSiSeReportaDespuesDeEjecutarla() {
        MachineEntity m = guardar(MachineEntity.builder().name("Retro").status(true).build());
        InspectionEntity vieja = inspeccion(m, 1, "Malo", "Óptimo");
        orden(vieja, null, "Sistema Frenos", "Pendiente");
        inspeccion(m, 2, "Malo", "Malo");
        // La orden de la inspección anterior sigue sin ejecutar: frenos ya tiene quien lo atienda.
        assertEquals(List.of("Retro: Nivel Aceite"), areas());

        em.createQuery("UPDATE OrderEntity o SET o.status = 'Completada'").executeUpdate();
        assertEquals(2, areas().size());

        // Ejecutada pero de esta misma inspección: ya se atendió.
        InspectionEntity ultima = inspeccion(m, 3, "Malo", "Óptimo");
        orden(ultima, null, "Sistema Frenos", "Completada");
        assertEquals(List.of(), areas());
    }

    /** Revisión 2027-01-01: desde Inicio se podían crear dos órdenes para la misma falla. */
    @Test
    void unaSegundaOrdenDeLaMismaAreaPideConfirmar_yOtraAreaUOtroActivoNo() {
        UserEntity admin = guardar(UserEntity.builder().username("admin-ordenes").fullName("Admin").status(true).build());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new UserPrincipal(admin.getId(), "admin-ordenes"), null, List.of()));
        try {
            MachineEntity m = guardar(MachineEntity.builder().name("Retro").status(true).build());
            InspectionEntity i = inspeccion(m, 1, "Malo", "Malo");
            InspectionEntity siguiente = inspeccion(m, 2, "Malo", "Malo");
            InspectionEntity otra = inspeccion(guardar(MachineEntity.builder().name("Volqueta").status(true).build()), 1, "Malo", "Malo");
            String frenos = "Inspección|Sistema Frenos|Malo|cambiar|Pedro";
            var primera = crear.assignOrder(new AssignOrderRequest(i.getId(), frenos, null, null, null, null));

            var e = assertThrows(ResponseStatusException.class,
                    () -> crear.assignOrder(new AssignOrderRequest(siguiente.getId(), frenos, null, null, null, null)));
            assertEquals(409, e.getStatusCode().value());
            assertTrue(e.getReason().contains("Sistema Frenos") && e.getReason().contains(primera.consecutive()), e.getReason());

            crear.assignOrder(new AssignOrderRequest(i.getId(), "Inspección|Nivel Aceite|Malo|cambiar|Pedro", null, null, null, null));
            crear.assignOrder(new AssignOrderRequest(otra.getId(), frenos, null, null, null, null));
            crear.assignOrder(new AssignOrderRequest(siguiente.getId(), frenos, null, null, null, true));
            em.createQuery("UPDATE OrderEntity o SET o.status = 'Completada'").executeUpdate();
            crear.assignOrder(new AssignOrderRequest(siguiente.getId(), frenos, null, null, null, null));

            VehicleEntity v = guardar(VehicleEntity.builder().placa("DUP001").build());
            InspPreOperativaEntity iv = guardar(InspPreOperativaEntity.builder().idVehiculo(v.getIdVehiculo()).vehiculo(v)
                    .kilometrajeReportado(1).loginUser("operario").fechaRegistro(LocalDateTime.of(2026, 12, 5, 7, 0)).build());
            crearVehiculo.assignVehicleOrder(new AssignVehicleOrderRequest(iv.getIdInspeccion(), "Inspección|Luces|Malo||Pedro", null, null, null, null));
            assertThrows(ResponseStatusException.class, () -> crearVehiculo.assignVehicleOrder(
                    new AssignVehicleOrderRequest(iv.getIdInspeccion(), "Inspección|Luces|Malo||Ana", null, null, null, false)));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void unaOrdenAntiguaDoneCuentaComoEjecutada_yNoEscondeElArea() {
        MachineEntity m = guardar(MachineEntity.builder().name("Retro").status(true).build());
        orden(inspeccion(m, 1, "Malo", "Óptimo"), null, "Sistema Frenos", "Done");
        inspeccion(m, 2, "Malo", "Óptimo");
        assertEquals(List.of("Retro: Sistema Frenos"), areas());
    }

    @Test
    void vehiculosYMotosSalenCadaUnoEnSuModulo() {
        InspPreOperativaEntity carro = vehiculo("ABC123", "CAMIONETA");
        InspPreOperativaEntity moto = vehiculo("XYZ98", "MOTOCICLETA");
        guardar(InspDetalleMecanicoEntity.builder().idInspeccion(carro.getIdInspeccion())
                .nivelAceite("Óptimo").nivelFrenos("Malo").lucesGeneral("Regular").build());
        guardar(InspDetalleMecanicoEntity.builder().idInspeccion(moto.getIdInspeccion()).estadoVisual("Malo")
                .nivelAceite("Bueno").estadoLlantas("Regular").lucesGeneral("Malo").build());
        guardar(InspDetalleDocumentosEntity.builder().idInspeccion(moto.getIdInspeccion()).checkSoat("Vencido").build());
        orden(null, carro, "Líquido frenos", "Pendiente");

        assertEquals(java.util.Set.of("ABC123: Luces", "XYZ98: Estado ACTUAL", "XYZ98: Estado de Llantas", "XYZ98: Estado de Luces",
                        "XYZ98: DOCUMENTACIÓN  SOAT"),
                java.util.Set.copyOf(areas()));
        servicio.pendientes().forEach(p ->
                assertEquals(p.activo().equals("XYZ98") ? "MOTO" : "VEHICULO", p.modulo()));
    }

    private InspPreOperativaEntity vehiculo(String placa, String tipo) {
        TipoVehiculoEntity t = new TipoVehiculoEntity();
        t.setNombreTipo(tipo);
        em.persist(t);
        VehicleEntity v = new VehicleEntity();
        v.setPlaca(placa);
        v.setIdTipoVehiculo(t.getId());
        v.setActivo(true);
        em.persist(v);
        return guardar(InspPreOperativaEntity.builder().idVehiculo(v.getIdVehiculo()).loginUser("operario")
                .kilometrajeReportado(10).fechaRegistro(LocalDateTime.of(2026, 12, 5, 7, 0)).build());
    }

    @Test
    void elExtintorVenceAlFinalDeSuMes() {
        LocalDate hoy = LocalDate.of(2026, 12, 28);
        assertEquals("Regular", PendientesOrdenService.estadoExtintor("2026-12", hoy));
        assertEquals("Malo", PendientesOrdenService.estadoExtintor("2026-11", hoy));
        assertEquals("Óptimo", PendientesOrdenService.estadoExtintor("2027-06", hoy));
        assertNull(PendientesOrdenService.estadoExtintor("no tiene", hoy));
    }
}
