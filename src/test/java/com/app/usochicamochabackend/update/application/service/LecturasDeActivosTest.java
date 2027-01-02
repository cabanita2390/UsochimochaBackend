package com.app.usochicamochabackend.update.application.service;

import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.exception.BadRequestException;
import com.app.usochicamochabackend.fuel.application.dto.RefuelingRecordRequest;
import com.app.usochicamochabackend.fuel.application.service.RefuelingRecordService;
import com.app.usochicamochabackend.fuel.infrastructure.entity.AssetFuelConfigEntity;
import com.app.usochicamochabackend.fuel.infrastructure.repository.AssetFuelConfigRepository;
import com.app.usochicamochabackend.machine.infrastructure.entity.MachineEntity;
import com.app.usochicamochabackend.machine.infrastructure.repository.MachineRepository;
import com.app.usochicamochabackend.review.application.service.InspectionService;
import com.app.usochicamochabackend.review.infrastructure.entity.InspectionEntity;
import com.app.usochicamochabackend.review.infrastructure.repository.InspectionRepository;
import com.app.usochicamochabackend.update.application.dto.PerformChangeMotorOilRequest;
import com.app.usochicamochabackend.update.infrastructure.entity.OilChangeEntity;
import com.app.usochicamochabackend.update.infrastructure.entity.OilType;
import com.app.usochicamochabackend.update.infrastructure.repository.OilChangeRepository;
import com.app.usochicamochabackend.vehicle.infrastructure.entity.VehicleEntity;
import com.app.usochicamochabackend.vehicle.infrastructure.repository.VehicleRepository;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspPreOperativaEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.repository.InspPreOperativaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Horómetro y kilometraje actuales contra la base: qué lectura vale y qué pasa al corregir o eliminar. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class LecturasDeActivosTest {

    private static final LocalDateTime HOY = LocalDateTime.now();

    @Autowired private LecturaHorometroMaquina lecturas;
    @Autowired private OilChangeService aceites;
    @Autowired private InspectionService inspecciones;
    @Autowired private RefuelingRecordService tanqueos;
    @Autowired private MachineRepository machineRepository;
    @Autowired private InspectionRepository inspectionRepository;
    @Autowired private OilChangeRepository oilChangeRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private InspPreOperativaRepository inspPreOperativaRepository;
    @Autowired private AssetFuelConfigRepository assetFuelConfigRepository;

    private Long maquina;

    @BeforeEach
    void preparar() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new UserPrincipal(1L, "admin"), null, List.of()));
        maquina = machineRepository.save(MachineEntity.builder().name("Retro " + UUID.randomUUID()).status(true).build()).getId();
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void imprevistoSinHorometroOEnCero_NoTapaLaUltimaLectura() {
        aceite(1000, HOY.minusDays(60));
        inspeccion(1240.0, HOY.minusDays(3));
        inspeccion(null, HOY.minusDays(2));
        inspeccion(0.0, HOY.minusDays(1));

        var lectura = lecturas.ultima(maquina);
        assertThat(lectura.horometro()).isEqualTo(1240.0);
        assertThat(lectura.origen()).isEqualTo(LecturaHorometroMaquina.Origen.INSPECCION);
        assertThat(aceites.getConsolidateMotorOilByIdMachine(maquina).remainingHoursNextUpdateMouths()).isEqualTo(10.0);
    }

    @Test
    void elTanqueoCuentaYAlCorregirloOEliminarloElHorometroVuelve() {
        inspeccion(1240.0, HOY.minusDays(3));
        Long id = tanqueos.registrar(tanqueo(null, maquina, "12450", HOY.minusDays(1)), null, 1L).id();
        assertThat(horometro()).isEqualTo(12450);

        tanqueos.actualizar(id, tanqueo(null, maquina, "1245", HOY.minusDays(1)), null);
        assertThat(horometro()).isEqualTo(1245);
        assertThat(lecturas.ultima(maquina).horometro()).isEqualTo(1245.0);

        tanqueos.eliminar(id);
        assertThat(horometro()).isEqualTo(1240);
    }

    @Test
    void maquinaQueTanqueaPorKilometros_NoMezclaKilometrosConHoras() {
        assetFuelConfigRepository.save(AssetFuelConfigEntity.builder().machineId(maquina)
                .consumoEstandar(BigDecimal.TEN).unidadConsumo("KM_POR_GALON").fuelTypeDefaultId(1L).build());
        inspeccion(1240.0, HOY.minusDays(3));
        tanqueos.registrar(tanqueo(null, maquina, "80500", HOY), null, 1L);

        assertThat(lecturas.ultima(maquina).horometro()).isEqualTo(1240.0);
        assertThat(horometro()).isEqualTo(80500); // la que precarga el siguiente tanqueo
    }

    @Test
    void corregirOEliminarUnCambioDeAceite_DevuelveElHorometro() {
        inspeccion(1240.0, HOY.minusDays(3));
        Long id = aceites.performMotorOilChange(new PerformChangeMotorOilRequest(
                maquina, HOY.minusDays(1), null, 4.0, 12500.0, 250)).id();
        assertThat(horometro()).isEqualTo(12500);

        aceites.actualizarCambioAceite(id, new PerformChangeMotorOilRequest(maquina, null, null, 4.0, 1250.0, 250));
        assertThat(horometro()).isEqualTo(1250);

        aceites.eliminarCambioAceite(id);
        assertThat(horometro()).isEqualTo(1240);
    }

    @Test
    void corregirHorometro_CambiaLaInspeccionConLecturaOAvisaDeDondeSaleElValor() {
        Long conLectura = inspeccion(12400.0, HOY.minusDays(3));
        Long imprevisto = inspeccion(null, HOY.minusDays(1));

        inspecciones.updateHourMeter(maquina, 1240.0);
        assertThat(inspectionRepository.findById(conLectura).orElseThrow().getHourMeter()).isEqualTo(1240.0);
        assertThat(inspectionRepository.findById(imprevisto).orElseThrow().getHourMeter()).isNull();
        assertThat(horometro()).isEqualTo(1240);

        aceite(1300, HOY);
        assertThatThrownBy(() -> inspecciones.updateHourMeter(maquina, 1250.0))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("el último cambio de aceite de motor").hasMessageContaining("1300 h");
        assertThatThrownBy(() -> inspecciones.updateHourMeter(maquina, 0.0)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void dosCambiosConLaMismaFecha_ValeElRegistradoDeUltimo() {
        LocalDateTime mismaFecha = HOY.minusDays(1).withNano(0);
        aceite(1000, mismaFecha);
        aceite(1100, mismaFecha);
        assertThat(oilChangeRepository.getLastMotorOilChangeByMachineId(maquina).getHourMeter()).isEqualTo(1100.0);
    }

    @Test
    void tanqueoDeVehiculoConUnDigitoDeMas_AlCorregirOEliminarVuelveElKilometraje() {
        Integer v = vehicleRepository.save(VehicleEntity.builder().placa("LEC001").activo(true).kilometrajeActual(55000).build())
                .getIdVehiculo();
        inspPreOperativaRepository.save(InspPreOperativaEntity.builder().idVehiculo(v).fechaRegistro(HOY.minusDays(2))
                .kilometrajeReportado(55000).loginUser("op").build());
        Long id = tanqueos.registrar(tanqueo(v, null, "553000", HOY), null, 1L).id();
        assertThat(km(v)).isEqualTo(553000);

        tanqueos.actualizar(id, tanqueo(v, null, "55300", HOY), null);
        assertThat(km(v)).isEqualTo(55300);
        tanqueos.eliminar(id);
        assertThat(km(v)).isEqualTo(55000);
    }

    @Test
    void kilometrajeCambiadoDespuesPorOtroRegistro_NoSeToca() {
        Integer v = vehicleRepository.save(VehicleEntity.builder().placa("LEC002").activo(true).kilometrajeActual(100).build())
                .getIdVehiculo();
        Long id = tanqueos.registrar(tanqueo(v, null, "200", HOY), null, 1L).id();
        VehicleEntity vehiculo = vehicleRepository.findById(v).orElseThrow();
        vehiculo.setKilometrajeActual(350); // corregido a mano
        vehicleRepository.saveAndFlush(vehiculo);

        tanqueos.eliminar(id);
        assertThat(km(v)).isEqualTo(350);
    }

    private Integer horometro() {
        return machineRepository.findById(maquina).orElseThrow().getHorometroActual();
    }

    private Integer km(Integer vehiculo) {
        return vehicleRepository.findById(vehiculo).orElseThrow().getKilometrajeActual();
    }

    private Long inspeccion(Double horas, LocalDateTime fecha) {
        return inspectionRepository.saveAndFlush(InspectionEntity.builder().UUID(UUID.randomUUID().toString())
                .machine(machineRepository.findById(maquina).orElseThrow()).hourMeter(horas).dateStamp(fecha).build()).getId();
    }

    private void aceite(int horas, LocalDateTime fecha) {
        oilChangeRepository.saveAndFlush(OilChangeEntity.builder().machine(machineRepository.findById(maquina).orElseThrow())
                .oilType(OilType.MOTOR).hourMeter((double) horas).hourStamp(horas).averageHoursChange(250)
                .dateStamp(fecha).quantity(4.0).status(true).build());
    }

    private static RefuelingRecordRequest tanqueo(Integer vehiculo, Long maquina, String lectura, LocalDateTime fecha) {
        return new RefuelingRecordRequest(vehiculo, maquina, "ALMACEN", "DISTRITO", 1L, new BigDecimal("10"),
                new BigDecimal(lectura), false, null, null, null, null, fecha);
    }
}
