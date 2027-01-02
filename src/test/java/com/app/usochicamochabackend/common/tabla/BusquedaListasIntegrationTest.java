package com.app.usochicamochabackend.common.tabla;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.catalog.infrastructure.entity.TipoVehiculoEntity;
import com.app.usochicamochabackend.exception.BadRequestException;
import com.app.usochicamochabackend.machine.infrastructure.entity.MachineEntity;
import com.app.usochicamochabackend.order.application.port.GetAllOrdersUseCase;
import com.app.usochicamochabackend.order.application.port.GetAllVehicleOrdersUseCase;
import com.app.usochicamochabackend.order.infrastructure.entity.OrderEntity;
import com.app.usochicamochabackend.review.application.port.GetAllInspectionsWithoutImagesUseCase;
import com.app.usochicamochabackend.review.infrastructure.entity.InspectionEntity;
import com.app.usochicamochabackend.vehicle.infrastructure.entity.VehicleEntity;
import com.app.usochicamochabackend.vehicleinspection.application.port.GetVehicleInspectionsUseCase;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspDetalleMecanicoEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspPreOperativaEntity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/** Revisión 2027-01-01: el buscador y el orden de las listas paginadas solo miraban la página visible. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class BusquedaListasIntegrationTest {

    @Autowired private GetAllOrdersUseCase ordenesMaquina;
    @Autowired private GetAllVehicleOrdersUseCase ordenesVehiculo;
    @Autowired private GetAllInspectionsWithoutImagesUseCase inspecciones;
    @Autowired private GetVehicleInspectionsUseCase inspeccionesMoto;
    @Autowired private EntityManager em;

    private MachineEntity retro;

    private <T> T guardar(T entidad) {
        em.persist(entidad);
        return entidad;
    }

    @BeforeEach
    void datos() {
        UserEntity admin = guardar(UserEntity.builder().username("admin-buscar").fullName("José Peña").status(true).build());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new UserPrincipal(admin.getId(), "admin-buscar"), null, List.of()));
        retro = guardar(MachineEntity.builder().name("Zzretro").model("JD").status(true).build());
        IntStream.rangeClosed(1, 30).forEach(n -> {
            InspectionEntity i = guardar(InspectionEntity.builder().machine(retro).user(n == 3 ? null : admin)
                    .dateStamp(LocalDateTime.of(2026, 12, n, 8, 0)).hourMeter(1000.5 + n).brakeStatus(n == 7 ? "Malo" : "Óptimo")
                    .observations(n == 2 ? "Fuga en la manguera 100%" : null).unexpected(false).build());
            guardar(OrderEntity.builder().inspection(i).consecutive("ZZ-%05d".formatted(n)).status(n > 25 ? "Done" : "Pending")
                    .description("Inspección|Área " + (n % 3) + "|Malo|Zztrabajo " + n + "|Taller").build());
        });
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private static ConsultaTabla buscar(String texto) {
        return new ConsultaTabla(texto, null);
    }

    private List<String> ordenes(int pagina, Boolean ejecutada, ConsultaTabla consulta) {
        em.flush();
        em.clear();
        return ordenesMaquina.buscarOrdenes(PageRequest.of(pagina, 10), ejecutada, consulta).stream()
                .map(o -> o.order().consecutive()).toList();
    }

    @Test
    void laBusquedaDeOrdenesMiraTodasLasPaginas_sinTildesNiMayusculas() {
        assertEquals(List.of("ZZ-00002"), ordenes(0, false, buscar("ZZ-00002")));
        assertEquals(List.of("ZZ-00013"), ordenes(0, null, buscar("TALLER zztrabajo 13")));
        assertEquals(10, ordenes(0, null, buscar("zzretro area 1")).size());
        assertEquals(List.of(), ordenes(0, true, buscar("ZZ-00002")), "sigue contando la vista elegida");
        assertEquals(5, ordenes(0, null, buscar("zzretro completada")).size());
        assertEquals(List.of(), ordenes(0, null, buscar("no existe")));
    }

    @Test
    void elOrdenDeOrdenesEsDeTodaLaLista_yCadaUnaSaleUnaVez() {
        ConsultaTabla asc = new ConsultaTabla("zzretro", "consecutive,asc");
        assertEquals("ZZ-00001", ordenes(0, null, asc).get(0));
        assertEquals("ZZ-00030", ordenes(2, null, asc).get(9));
        assertEquals("ZZ-00030", ordenes(0, null, new ConsultaTabla("zzretro", "fecha,desc")).get(0));
        ConsultaTabla empates = new ConsultaTabla("zzretro", "sector,asc");
        assertEquals(30, IntStream.range(0, 3).boxed().flatMap(p -> ordenes(p, null, empates).stream()).distinct().count());
        assertEquals(List.of(), ordenes(9, null, asc), "una página que ya no existe sale vacía");
        assertThrows(BadRequestException.class, () -> ordenes(0, null, new ConsultaTabla(null, "password,asc")));
    }

    @Test
    void inspeccionesDeMaquina() {
        em.flush();
        em.clear();
        var p = PageRequest.of(0, 10);
        assertEquals(1, inspecciones.buscarInspecciones(p, buscar("zzretro malo")).getTotalElements());
        assertEquals(1, inspecciones.buscarInspecciones(p, buscar("zzretro manguera 100%")).getTotalElements());
        assertEquals(1, inspecciones.buscarInspecciones(p, buscar("zzretro 05/12/2026")).getTotalElements());
        assertEquals(1, inspecciones.buscarInspecciones(p, buscar("zzretro 1.005,5")).getTotalElements());
        assertEquals(29, inspecciones.buscarInspecciones(p, buscar("zzretro jose pena")).getTotalElements());
        var porHoras = inspecciones.buscarInspecciones(p, new ConsultaTabla("zzretro", "hourMeter,asc"));
        assertEquals(1001.5, porHoras.getContent().get(0).hourMeter());
        assertEquals(30, porHoras.getTotalElements(), "también la que no tiene usuario");
        // Lo que no tiene dato va al final en los dos sentidos.
        for (String sentido : List.of("asc", "desc")) {
            assertEquals("Fuga en la manguera 100%", inspecciones.buscarInspecciones(p,
                    new ConsultaTabla("zzretro", "observations," + sentido)).getContent().get(0).observations());
        }
    }

    @Test
    void motosYVehiculosNoSeMezclan() {
        TipoVehiculoEntity moto = guardar(TipoVehiculoEntity.builder().nombreTipo("MOTOCICLETA").build());
        VehicleEntity m = guardar(VehicleEntity.builder().placa("ZZM01X").idTipoVehiculo(moto.getId()).activo(true).build());
        VehicleEntity sinTipo = guardar(VehicleEntity.builder().placa("ZZV001").build());
        for (int n = 1; n <= 12; n++) {
            InspPreOperativaEntity i = guardar(InspPreOperativaEntity.builder().idVehiculo(m.getIdVehiculo()).loginUser("op")
                    .kilometrajeReportado(1000 * n).fechaRegistro(LocalDateTime.of(2026, 11, n, 7, 0)).build());
            guardar(InspDetalleMecanicoEntity.builder().idInspeccion(i.getIdInspeccion()).nivelAceite(n == 4 ? "Malo" : "Óptimo").build());
            guardar(OrderEntity.builder().vehicleInspection(i).status("Pending").description("Texto libre " + n).build());
        }
        InspPreOperativaEntity carro = guardar(InspPreOperativaEntity.builder().idVehiculo(sinTipo.getIdVehiculo()).loginUser("op")
                .kilometrajeReportado(5).fechaRegistro(LocalDateTime.of(2026, 11, 1, 7, 0)).build());
        guardar(OrderEntity.builder().vehicleInspection(carro).status("Pending").description("Texto libre — Frenos").build());
        em.flush();
        em.clear();
        var p = PageRequest.of(0, 5);

        assertEquals(12, ordenesVehiculo.buscarOrdenesVehiculo(p, true, false, buscar("zzm01x")).getTotalElements());
        assertEquals(1, ordenesVehiculo.buscarOrdenesVehiculo(p, false, null, buscar("zzv001 frenos")).getTotalElements());
        assertEquals(0, ordenesVehiculo.buscarOrdenesVehiculo(p, false, null, buscar("zzm01x")).getTotalElements());

        assertEquals(1, inspeccionesMoto.getMotoInspectionsPaginated(p, buscar("zzm01x malo")).getTotalElements());
        var porKm = inspeccionesMoto.getMotoInspectionsPaginated(p, new ConsultaTabla("zzm01x", "km,asc"));
        assertEquals(List.of(1000, 2000, 3000, 4000, 5000), porKm.getContent().stream().map(i -> i.kilometraje()).toList());
        assertEquals("Malo", porKm.getContent().get(3).nivelAceite());
        Page<?> fuera = inspeccionesMoto.getMotoInspectionsPaginated(PageRequest.of(900, 5), buscar(null));
        assertTrue(fuera.isEmpty() && fuera.getTotalElements() >= 12);
    }
}
