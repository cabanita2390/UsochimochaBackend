package com.app.usochicamochabackend.fuel.application.service;

import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.fuel.application.dto.RefuelingRecordRequest;
import com.app.usochicamochabackend.fuel.application.dto.RefuelingRecordResponse;
import com.app.usochicamochabackend.fuel.application.port.RegisterRefuelingRecordUseCase;
import com.app.usochicamochabackend.fuel.infrastructure.entity.FuelReintegrationsEntity;
import com.app.usochicamochabackend.fuel.infrastructure.entity.RefuelingRecordsEntity;
import com.app.usochicamochabackend.fuel.infrastructure.repository.FuelReintegrationsRepository;
import com.app.usochicamochabackend.fuel.infrastructure.repository.RefuelingRecordsRepository;
import com.app.usochicamochabackend.machine.infrastructure.repository.MachineRepository;
import com.app.usochicamochabackend.notifications.application.RecalculoAlertasPreventivas;
import com.app.usochicamochabackend.update.application.service.LecturaHorometroMaquina;
import com.app.usochicamochabackend.update.application.service.LecturaKilometrajeVehiculo;
import com.app.usochicamochabackend.vehicle.infrastructure.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class RefuelingRecordService implements RegisterRefuelingRecordUseCase {

    private static final String LUGAR_BOMBA = "BOMBA";
    private static final String LUGAR_ALMACEN = "ALMACEN";

    private final RefuelingRecordsRepository refuelingRecordsRepository;
    private final FuelDocumentStorageService fuelDocumentStorageService;
    private final SaveActionUseCase saveActionUseCase;
    private final VehicleRepository vehicleRepository;
    private final MachineRepository machineRepository;
    private final LecturaHorometroMaquina lecturaHorometroMaquina;
    private final LecturaKilometrajeVehiculo lecturaKilometrajeVehiculo;
    private final RecalculoAlertasPreventivas recalculoAlertas;
    private final LecturaTanqueoValidator lecturaTanqueoValidator;
    private final AssetFuelCapacityService assetFuelCapacityService;
    private final FuelPriceAnomalyService fuelPriceAnomalyService;
    private final FuelFullConsistencyService fuelFullConsistencyService;
    private final FuelReintegrationsRepository fuelReintegrationsRepository;

    @Value("${app.fuel.discrepancia-tolerancia-porcentaje:0.01}")
    private BigDecimal tolerancia;

    @Override
    @Transactional
    public RefuelingRecordResponse registrar(RefuelingRecordRequest request, MultipartFile factura, Long responsableId) {
        validar(request);
        LocalDateTime fecha = request.fecha() != null ? request.fecha() : LocalDateTime.now();
        lecturaTanqueoValidator.validar(null, request.vehicleId(), request.machineId(), request.fuelTypeId(),
                request.horometroKm(), fecha, request.confirmarLectura());
        boolean tieneVehiculo = request.vehicleId() != null;
        boolean esBomba = request.lugar().equals(LUGAR_BOMBA);

        BigDecimal totalCalculado = null;
        Boolean discrepanciaValor = false;

        if (esBomba) {
            // Precio unitario y total pagado son opcionales (a los operarios no les
            // interesa tanto el costo por tanqueo individual — llega un informe
            // mensual aparte; el foco real está en Rendimiento). Sin ninguno
            // de los dos, el tanqueo se registra igual, solo sin totalCalculado/discrepancia.
            TotalYDiscrepancia calculo = calcularTotalYDiscrepancia(
                    request.cantidadGalones(), request.precioUnitario(), request.descuento(), request.totalIngresado());
            totalCalculado = calculo.totalCalculado();
            discrepanciaValor = calculo.discrepanciaValor();
        }

        RefuelingRecordsEntity entity = RefuelingRecordsEntity.builder()
                .vehicleId(request.vehicleId())
                .machineId(request.machineId())
                .lugar(request.lugar())
                .areaCosto(request.areaCosto())
                .fuelTypeId(request.fuelTypeId())
                .cantidadGalones(request.cantidadGalones())
                .horometroKm(request.horometroKm())
                .esFull(request.esFull() != null ? request.esFull() : false)
                .precioUnitario(request.precioUnitario())
                .descuento(request.descuento())
                .totalIngresado(request.totalIngresado())
                .totalCalculado(totalCalculado)
                .discrepanciaValor(discrepanciaValor)
                // Factura opcional (V23): ya no hace falta el placeholder "pendiente" que
                // exigía el CHECK original de la V20 — null es válido incluso en BOMBA.
                .urlFactura(null)
                .origen(request.origen())
                .responsableId(responsableId)
                // Fecha real del tanqueo, opcional: si no viene, se usa el momento del
                // registro (comportamiento anterior). Permite registrar tanqueos tarde
                // sin perder el histórico real (ver actualizar()).
                .fechaRegistro(Timestamp.valueOf(fecha))
                .status(true)
                .build();
        entity = refuelingRecordsRepository.save(entity);

        if (esBomba && factura != null && !factura.isEmpty()) {
            try {
                String urlFactura = fuelDocumentStorageService.store(factura, "refueling", entity.getId());
                entity.setUrlFactura(urlFactura);
                entity = refuelingRecordsRepository.save(entity);
            } catch (IOException e) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo guardar la factura.", e);
            }
        }

        actualizarLecturaActual(request.vehicleId(), request.machineId(), request.horometroKm());

        String activo = tieneVehiculo ? ("vehículo id=" + request.vehicleId()) : ("máquina id=" + request.machineId());
        saveActionUseCase.save("Se registró un tanqueo de " + request.cantidadGalones()
                + " galones en " + request.lugar() + " para " + activo);

        return mapToResponse(entity);
    }

    @Override
    @Transactional
    public RefuelingRecordResponse actualizar(Long id, RefuelingRecordRequest request, MultipartFile factura) {
        RefuelingRecordsEntity entity = refuelingRecordsRepository.findByIdAndStatus(id, true)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tanqueo no encontrado."));

        validar(request);
        if (cambiaLaLectura(entity, request)) {
            lecturaTanqueoValidator.validar(id, request.vehicleId(), request.machineId(), request.fuelTypeId(),
                    request.horometroKm(), request.fecha() != null ? request.fecha() : entity.getFechaRegistro().toLocalDateTime(),
                    request.confirmarLectura());
        }

        boolean esBomba = LUGAR_BOMBA.equals(request.lugar());

        BigDecimal totalCalculado = null;
        Boolean discrepanciaValor = false;
        if (esBomba) {
            // Precio unitario y total pagado son opcionales (ver nota en registrar()).
            TotalYDiscrepancia calculo = calcularTotalYDiscrepancia(
                    request.cantidadGalones(), request.precioUnitario(), request.descuento(), request.totalIngresado());
            totalCalculado = calculo.totalCalculado();
            discrepanciaValor = calculo.discrepanciaValor();
        }

        Integer vehiculoAnterior = entity.getVehicleId();
        Long maquinaAnterior = entity.getMachineId();
        BigDecimal lecturaAnterior = entity.getHorometroKm();
        entity.setVehicleId(request.vehicleId());
        entity.setMachineId(request.machineId());
        entity.setLugar(request.lugar());
        entity.setAreaCosto(request.areaCosto());
        entity.setFuelTypeId(request.fuelTypeId());
        entity.setCantidadGalones(request.cantidadGalones());
        entity.setHorometroKm(request.horometroKm());
        entity.setEsFull(request.esFull() != null ? request.esFull() : false);
        entity.setPrecioUnitario(request.precioUnitario());
        entity.setDescuento(request.descuento());
        entity.setTotalIngresado(request.totalIngresado());
        entity.setTotalCalculado(totalCalculado);
        entity.setDiscrepanciaValor(discrepanciaValor);
        entity.setOrigen(request.origen());
        // Permite corregir la fecha de un tanqueo registrado tarde; si no viene,
        // conserva la fecha que ya tenía (no la pisa con "ahora").
        if (request.fecha() != null) {
            entity.setFechaRegistro(Timestamp.valueOf(request.fecha()));
        }
        entity = refuelingRecordsRepository.save(entity);

        if (esBomba && factura != null && !factura.isEmpty()) {
            try {
                String urlFactura = fuelDocumentStorageService.store(factura, "refueling", entity.getId());
                entity.setUrlFactura(urlFactura);
                entity = refuelingRecordsRepository.save(entity);
            } catch (IOException e) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo guardar la factura.", e);
            }
        }

        devolverLectura(vehiculoAnterior, maquinaAnterior, lecturaAnterior);
        actualizarLecturaActual(entity.getVehicleId(), entity.getMachineId(), entity.getHorometroKm());

        auditar("Se editó el tanqueo id=" + id);
        return mapToResponse(entity);
    }

    @Override
    @Transactional
    public void eliminar(Long id) {
        RefuelingRecordsEntity entity = refuelingRecordsRepository.findByIdAndStatus(id, true)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tanqueo no encontrado."));

        entity.setStatus(false);
        refuelingRecordsRepository.save(entity);
        devolverLectura(entity.getVehicleId(), entity.getMachineId(), entity.getHorometroKm());

        auditar("Se eliminó el tanqueo id=" + id);
    }

    /**
     * Corregir solo el precio o la factura de un tanqueo viejo no obliga a arreglar su lectura. La fecha se
     * compara por minuto: el formulario no maneja segundos.
     */
    private static boolean cambiaLaLectura(RefuelingRecordsEntity e, RefuelingRecordRequest r) {
        return e.getHorometroKm() == null || e.getHorometroKm().compareTo(r.horometroKm()) != 0
                || !Objects.equals(e.getVehicleId(), r.vehicleId()) || !Objects.equals(e.getMachineId(), r.machineId())
                || (r.fecha() != null && (e.getFechaRegistro() == null || !r.fecha().truncatedTo(ChronoUnit.MINUTES)
                        .equals(e.getFechaRegistro().toLocalDateTime().truncatedTo(ChronoUnit.MINUTES))));
    }

    private void validar(RefuelingRecordRequest request) {
        boolean tieneVehiculo = request.vehicleId() != null;
        boolean tieneMaquina = request.machineId() != null;
        if (tieneVehiculo == tieneMaquina) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Debe indicar exactamente uno de vehicleId o machineId.");
        }
        if (request.lugar() == null || (!request.lugar().equals(LUGAR_BOMBA) && !request.lugar().equals(LUGAR_ALMACEN))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "lugar debe ser BOMBA o ALMACEN.");
        }
        if (request.areaCosto() == null || request.fuelTypeId() == null || request.cantidadGalones() == null
                || request.horometroKm() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "areaCosto, fuelTypeId, cantidadGalones y horometroKm son obligatorios.");
        }
        if (request.cantidadGalones().signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La cantidad debe ser mayor a 0.");
        }
        if (request.horometroKm().signum() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El horómetro o kilometraje no puede ser negativo.");
        }
    }

    private record TotalYDiscrepancia(BigDecimal totalCalculado, boolean discrepanciaValor) {}

    private TotalYDiscrepancia calcularTotalYDiscrepancia(BigDecimal cantidad, BigDecimal precioUnitario,
                                                            BigDecimal descuento, BigDecimal totalIngresado) {
        // Con el precio basta para saber cuánto costó; con solo el total pagado, ese es el costo.
        // Antes hacían falta los dos y el tanqueo no sumaba en el gasto.
        if (precioUnitario == null) {
            return new TotalYDiscrepancia(totalIngresado, false);
        }
        BigDecimal desc = descuento != null ? descuento : BigDecimal.ZERO;
        BigDecimal totalCalculado = cantidad.multiply(precioUnitario).subtract(desc);
        boolean discrepancia = totalIngresado != null && totalCalculado.subtract(totalIngresado).abs()
                .compareTo(totalCalculado.multiply(tolerancia)) > 0;
        return new TotalYDiscrepancia(totalCalculado, discrepancia);
    }

    // El horómetro/km del tanqueo pasa a ser la lectura "actual" del activo (Inventario,
    // Consolidado y alertas de aceite) solo si es mayor a la que ya tenía. En una máquina
    // la lectura sale de sus registros (LecturaHorometroMaquina).
    private void actualizarLecturaActual(Integer vehicleId, Long machineId, BigDecimal horometroKm) {
        int nuevaLectura = redondear(horometroKm);
        if (vehicleId != null) {
            vehicleRepository.findById(vehicleId).ifPresent(vehicle -> {
                int actual = vehicle.getKilometrajeActual() != null ? vehicle.getKilometrajeActual() : 0;
                if (nuevaLectura > actual) {
                    vehicle.setKilometrajeActual(nuevaLectura);
                    vehicle.setFechaUltimoReporte(LocalDateTime.now());
                    vehicleRepository.save(vehicle);
                }
            });
        } else {
            lecturaHorometroMaquina.refrescar(machineId);
        }
        recalculoAlertas.solicitar();
    }

    /** Tanqueo corregido, eliminado o pasado a otro activo: el anterior no se queda con esa lectura. */
    private void devolverLectura(Integer vehicleId, Long machineId, BigDecimal lectura) {
        if (vehicleId != null) {
            lecturaKilometrajeVehiculo.devolverSiLaFijo(vehicleId, redondear(lectura));
        } else {
            lecturaHorometroMaquina.refrescar(machineId);
        }
        recalculoAlertas.solicitar();
    }

    private static int redondear(BigDecimal lectura) {
        return lectura == null ? 0 : lectura.setScale(0, RoundingMode.HALF_UP).intValue();
    }

    private void auditar(String mensajeBase) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof UserPrincipal userPrincipal) {
            saveActionUseCase.save(mensajeBase + " por " + userPrincipal.username());
        } else {
            saveActionUseCase.save(mensajeBase);
        }
    }

    @Override
    public Page<RefuelingRecordResponse> listar(Pageable pageable, Boolean activo) {
        Page<RefuelingRecordsEntity> page = activo != null
                ? refuelingRecordsRepository.findByStatus(activo, pageable)
                : refuelingRecordsRepository.findAll(pageable);
        return page.map(this::mapToResponse);
    }

    private RefuelingRecordResponse mapToResponse(RefuelingRecordsEntity entity) {
        boolean capacidadExcedida = assetFuelCapacityService.excedeCapacidad(
                entity.getVehicleId(), entity.getMachineId(), entity.getCantidadGalones());
        boolean cantidadFueraDeRango = assetFuelCapacityService.cantidadFueraDeRangoTipico(
                entity.getVehicleId(), entity.getMachineId(), entity.getCantidadGalones());
        boolean precioFueraDeRango = fuelPriceAnomalyService.precioFueraDeRango(
                entity.getFuelTypeId(), entity.getPrecioUnitario(), entity.getId(), entity.getFechaRegistro());
        BigDecimal cantidadReintegrada = sumaReintegros(entity.getId());
        BigDecimal capacidadConfiguradaGal = assetFuelCapacityService.capacidadConfigurada(
                entity.getVehicleId(), entity.getMachineId());
        BigDecimal cantidadMaximaTipica = assetFuelCapacityService.maximoTipico(
                entity.getVehicleId(), entity.getMachineId());
        BigDecimal precioPromedioReciente = fuelPriceAnomalyService.promedioReciente(
                entity.getFuelTypeId(), entity.getId(), entity.getFechaRegistro());
        boolean fullInconsistente = fuelFullConsistencyService.fullInconsistente(
                entity.getVehicleId(), entity.getMachineId(), entity.getEsFull(), entity.getCantidadGalones(),
                entity.getHorometroKm(), entity.getFechaRegistro(), capacidadConfiguradaGal, entity.getFuelTypeId());
        BigDecimal cantidadEsperadaLlenoGal = fuelFullConsistencyService.cantidadEsperadaParaLleno(
                entity.getVehicleId(), entity.getMachineId(), entity.getEsFull(), entity.getHorometroKm(),
                entity.getFechaRegistro(), capacidadConfiguradaGal, entity.getFuelTypeId());
        // Resolver nombre del activo (vehículo/máquina/moto) para auditoría
        String assetName = entity.getVehicleId() != null ?
                vehicleRepository.findById(entity.getVehicleId())
                        .map(v -> v.getPlaca()).orElse("Vehículo #" + entity.getVehicleId()) :
                machineRepository.findById(entity.getMachineId())
                        .map(m -> m.getName()).orElse("Máquina #" + entity.getMachineId());
        String assetType = entity.getVehicleId() != null ? "Vehículo" : "Máquina";

        return RefuelingRecordResponse.from(entity, capacidadExcedida, cantidadFueraDeRango, precioFueraDeRango,
                fullInconsistente, cantidadReintegrada, capacidadConfiguradaGal, cantidadMaximaTipica,
                precioPromedioReciente, cantidadEsperadaLlenoGal, assetName, assetType);
    }

    private BigDecimal sumaReintegros(Long refuelingId) {
        return fuelReintegrationsRepository.findByRefuelingId(refuelingId).stream()
                .map(FuelReintegrationsEntity::getCantidadReintegrada)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
