package com.app.usochicamochabackend.vehicle.application.service;

import com.app.usochicamochabackend.catalog.infrastructure.entity.TipoVehiculoEntity;
import com.app.usochicamochabackend.update.infrastructure.entity.BrandEntity;
import com.app.usochicamochabackend.update.infrastructure.entity.VehicleOilChangeEntity;
import com.app.usochicamochabackend.vehicle.infrastructure.entity.MarcaModeloEntity;
import com.app.usochicamochabackend.vehicle.infrastructure.entity.VehicleEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.DocumentacionYElementosEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspPreOperativaEntity;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** El tablero de vehículos con vehículos de verdad en la base, no con una lista vacía. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class VehicleMonitoringIntegrationTest {

    @Autowired
    private VehicleMonitoringService monitoreo;

    @Autowired
    private EntityManager em;

    @Test
    void cadaVehiculoSaleConSusDocumentosSuAceiteYSuUltimoReporte() {
        TipoVehiculoEntity camioneta = tipo("CAMIONETA PRUEBA");
        TipoVehiculoEntity moto = tipo("MOTOCICLETA");
        LocalDate hoy = LocalDate.now();

        VehicleEntity completo = vehiculo("MON-001", camioneta, 14500, true);
        documento(completo, "SOAT", hoy.plusDays(100));
        documento(completo, "TECNOMECANICA", hoy.minusDays(3));
        BrandEntity marca = guardar(BrandEntity.builder().name("Mobil").type("motor").build());
        guardar(VehicleOilChangeEntity.builder().vehicle(completo).brand(marca).quantity(5.0)
                .kmAtChange(10000).intervalKm(5000).airFilterChanged(true)
                .dateStamp(hoy.minusDays(30).atStartOfDay()).build());
        guardar(InspPreOperativaEntity.builder().idVehiculo(completo.getIdVehiculo()).loginUser("operario")
                .kilometrajeReportado(14500).fechaRegistro(hoy.minusDays(4).atTime(7, 0)).build());

        vehiculo("MON-002", camioneta, 200, true);
        vehiculo("MON-003", camioneta, 300, false);
        vehiculo("MON-04M", moto, 400, true);
        em.flush();
        em.clear();

        var filas = monitoreo.getConsolidatedMonitoring().stream()
                .filter(f -> f.placa().startsWith("MON-")).toList();

        // Ni el eliminado ni la moto salen en este tablero.
        assertThat(filas).extracting(f -> f.placa()).containsExactly("MON-001", "MON-002");

        var fila = filas.get(0);
        assertThat(fila.kmActual()).isEqualTo(14500);
        assertThat(fila.diasUltimoReporte()).isEqualTo(4);
        assertThat(fila.soat().estado()).isEqualTo("Vigente");
        assertThat(fila.soat().diasRestantes()).isEqualTo(100);
        assertThat(fila.tecno().estado()).isEqualTo("Vencido");
        assertThat(fila.maintenance().brandName()).isEqualTo("Mobil");
        assertThat(fila.maintenance().kmProximoCambio()).isEqualTo(15000);
        assertThat(fila.maintenance().kmParaProximo()).isEqualTo(500);
        assertThat(fila.maintenance().percentageUsed()).isEqualTo(90.0);
        assertThat(fila.maintenance().alertColor()).isEqualTo("YELLOW");

        // Sin documentos, aceite ni reportes sale igual, con esos datos vacíos.
        var vacia = filas.get(1);
        assertThat(vacia.soat()).isNull();
        assertThat(vacia.tecno()).isNull();
        assertThat(vacia.maintenance()).isNull();
        assertThat(vacia.diasUltimoReporte()).isNull();
    }

    @Test
    void hacerElTableroCuestaLasMismasConsultasConPocosOConMuchosVehiculos() {
        TipoVehiculoEntity camioneta = tipo("CAMIONETA PRUEBA");
        llenar(camioneta, 1, 2);
        long conPocos = consultasDelTablero();
        llenar(camioneta, 3, 30);
        long conMuchos = consultasDelTablero();

        assertThat(conMuchos).as("el tablero no debe consultar la base por cada vehículo").isEqualTo(conPocos);
        assertThat(conMuchos).isLessThanOrEqualTo(5);
    }

    @Test
    void conVariosRegistrosMuestraElVigenteMasReciente() {
        VehicleEntity v = vehiculo("MON-010", tipo("CAMIONETA PRUEBA"), 9000, true);
        LocalDate hoy = LocalDate.now();
        documento(v, "SOAT", hoy.minusDays(200));
        documento(v, "SOAT", hoy.plusDays(5));
        guardar(DocumentacionYElementosEntity.builder().idVehiculo(v.getIdVehiculo()).tipoDocumento("SOAT")
                .fechaVencimiento(hoy.plusDays(300)).activo(false).build());
        cambioDeAceite(v, 8000, hoy.minusDays(10), true);
        cambioDeAceite(v, 3000, hoy.minusDays(90), true);
        cambioDeAceite(v, 8500, hoy.minusDays(1), false);
        inspeccion(v, hoy.minusDays(2));
        inspeccion(v, hoy.minusDays(20));
        em.flush();
        em.clear();

        var fila = monitoreo.getConsolidatedMonitoring().stream()
                .filter(f -> f.placa().equals("MON-010")).findFirst().orElseThrow();

        assertThat(fila.soat().diasRestantes()).isEqualTo(5);
        assertThat(fila.soat().estado()).isEqualTo("Proximo a Vencer");
        assertThat(fila.maintenance().kmCambio()).isEqualTo(8000);
        assertThat(fila.diasUltimoReporte()).isEqualTo(2);
    }

    /** Cada vehículo con su propia marca, dos documentos, dos cambios de aceite y una inspección. */
    private void llenar(TipoVehiculoEntity tipo, int desde, int hasta) {
        for (int i = desde; i <= hasta; i++) {
            MarcaModeloEntity marca = guardar(MarcaModeloEntity.builder().descripcion("Marca " + i).build());
            VehicleEntity v = vehiculo("CON-" + i, tipo, 12000, true);
            v.setIdMarca(marca.getIdMarca());
            documento(v, "SOAT", LocalDate.now().plusDays(i));
            documento(v, "TECNOMECANICA", LocalDate.now().plusDays(i));
            cambioDeAceite(v, 8000, LocalDate.now().minusDays(50), true);
            cambioDeAceite(v, 10000, LocalDate.now().minusDays(5), true);
            inspeccion(v, LocalDate.now().minusDays(1));
        }
    }

    /** Consultas que hace el tablero con la sesión vacía, como en una petición real. */
    private long consultasDelTablero() {
        em.flush();
        em.clear();
        var estadisticas = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        estadisticas.setStatisticsEnabled(true);
        estadisticas.clear();
        monitoreo.getConsolidatedMonitoring();
        long consultas = estadisticas.getPrepareStatementCount();
        estadisticas.setStatisticsEnabled(false);
        return consultas;
    }

    private void cambioDeAceite(VehicleEntity v, int km, LocalDate dia, boolean vigente) {
        BrandEntity marca = guardar(BrandEntity.builder().name("Aceite " + v.getPlaca()).type("motor").build());
        guardar(VehicleOilChangeEntity.builder().vehicle(v).brand(marca).quantity(5.0).kmAtChange(km)
                .intervalKm(5000).dateStamp(dia.atStartOfDay()).status(vigente).build());
    }

    private void inspeccion(VehicleEntity v, LocalDate dia) {
        guardar(InspPreOperativaEntity.builder().idVehiculo(v.getIdVehiculo()).loginUser("operario")
                .kilometrajeReportado(100).fechaRegistro(dia.atTime(7, 0)).build());
    }

    private TipoVehiculoEntity tipo(String nombre) {
        return em.createQuery("SELECT t FROM TipoVehiculoEntity t WHERE t.nombreTipo = :n", TipoVehiculoEntity.class)
                .setParameter("n", nombre).getResultStream().findFirst()
                .orElseGet(() -> guardar(TipoVehiculoEntity.builder().nombreTipo(nombre).activo(true).build()));
    }

    private VehicleEntity vehiculo(String placa, TipoVehiculoEntity tipo, int km, boolean activo) {
        return guardar(VehicleEntity.builder().placa(placa).idTipoVehiculo(tipo.getId())
                .kilometrajeActual(km).belongsTo("distrito").activo(activo).build());
    }

    private void documento(VehicleEntity v, String tipo, LocalDate vence) {
        guardar(DocumentacionYElementosEntity.builder().idVehiculo(v.getIdVehiculo()).tipoDocumento(tipo)
                .fechaVencimiento(vence).activo(true).build());
    }

    private <T> T guardar(T entidad) {
        em.persist(entidad);
        return entidad;
    }
}
