package com.app.usochicamochabackend.fuel.application.service;

import com.app.usochicamochabackend.fuel.infrastructure.entity.AssetFuelConfigEntity;
import com.app.usochicamochabackend.fuel.infrastructure.entity.RefuelingRecordsEntity;
import com.app.usochicamochabackend.fuel.infrastructure.repository.AssetFuelConfigRepository;
import com.app.usochicamochabackend.fuel.infrastructure.repository.RefuelingRecordsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

/**
 * Compara el horómetro/km de un tanqueo con los tanqueos vecinos (por fecha) del mismo activo.
 * Menor que el anterior: 400, no se guarda. Lo que es raro pero puede ser cierto (0, igual al anterior,
 * mayor que el siguiente, recorrido exagerado): 409 hasta que la persona confirme ({@code confirmada}).
 */
@Component
@RequiredArgsConstructor
public class LecturaTanqueoValidator {

    static final int MAXIMO_HORAS_POR_DIA = 24;
    static final int MAXIMO_KM_POR_DIA = 1000;
    /** Entre dos tanqueos no se gasta más de un tanque; el margen cubre un consumo mejor que el estándar. */
    static final BigDecimal MARGEN_TANQUE = new BigDecimal("1.5");

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final RefuelingRecordsRepository refuelingRecordsRepository;
    private final AssetFuelConfigRepository assetFuelConfigRepository;
    private final FuelUnidades fuelUnidades;

    /** @param idPropio el tanqueo que se está editando (no se compara consigo mismo); null si es nuevo. */
    public void validar(Long idPropio, Integer vehicleId, Long machineId, Long fuelTypeId, BigDecimal lectura,
            LocalDateTime fecha, boolean confirmada) {
        if (lectura.signum() == 0) {
            pedirConfirmacion(confirmada, "La lectura está en 0: el tanqueo queda sin horómetro/kilometraje y no "
                    + "sirve para calcular el rendimiento.");
            return;
        }
        AssetFuelConfigEntity config = (machineId != null
                ? assetFuelConfigRepository.findByMachineId(machineId)
                : assetFuelConfigRepository.findByVehicleId(vehicleId)).orElse(null);
        String unidadConsumo = config == null ? null : config.getUnidadConsumo();
        boolean enHoras = unidadConsumo != null ? unidadConsumo.startsWith("HORA_") : machineId != null;
        String unidad = enHoras ? " h" : " km";

        List<RefuelingRecordsEntity> historial = machineId != null
                ? refuelingRecordsRepository.findByMachineIdOrderByFechaRegistroAsc(machineId)
                : refuelingRecordsRepository.findByVehicleIdOrderByFechaRegistroAsc(vehicleId);
        RefuelingRecordsEntity anterior = null;
        RefuelingRecordsEntity siguiente = null;
        int tanques = 1; // los tanqueos sin lectura entre el anterior y este también aportaron combustible
        Set<Long> tiposEnM3 = fuelUnidades.tiposEnM3();
        boolean mismaUnidad = FuelUnidades.comparable(fuelTypeId, unidadConsumo, tiposEnM3);
        for (RefuelingRecordsEntity t : historial) {
            if (t.getId().equals(idPropio)) {
                continue;
            }
            boolean conLectura = t.getHorometroKm() != null && t.getHorometroKm().signum() > 0;
            if (esAnterior(t, fecha, idPropio)) {
                boolean comparable = FuelUnidades.comparable(t.getFuelTypeId(), unidadConsumo, tiposEnM3);
                if (conLectura) {
                    anterior = t;
                    tanques = 1;
                    mismaUnidad = comparable && FuelUnidades.comparable(fuelTypeId, unidadConsumo, tiposEnM3);
                } else {
                    tanques++;
                    mismaUnidad = mismaUnidad && comparable;
                }
            } else if (conLectura) {
                siguiente = t;
                break;
            }
        }

        if (anterior != null) {
            BigDecimal recorrido = lectura.subtract(anterior.getHorometroKm());
            String previa = "tanqueo anterior (" + texto(anterior.getHorometroKm()) + unidad + ", "
                    + dia(anterior).format(FECHA) + ")";
            if (recorrido.signum() < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La lectura " + texto(lectura) + unidad
                        + " es menor que la del " + previa + ". Revísela; si la errada es la anterior, corrija primero ese tanqueo.");
            }
            if (recorrido.signum() == 0) {
                pedirConfirmacion(confirmada, "La lectura es igual a la del " + previa + ".");
            }
            long dias = Math.max(1, ChronoUnit.DAYS.between(dia(anterior), fecha.toLocalDate()));
            BigDecimal maximo = BigDecimal.valueOf(dias * (enHoras ? MAXIMO_HORAS_POR_DIA : MAXIMO_KM_POR_DIA));
            if (recorrido.compareTo(maximo) > 0) {
                pedirConfirmacion(confirmada, "Son " + texto(recorrido) + unidad + " más que en el " + previa
                        + ": demasiado para " + dias + (dias == 1 ? " día." : " días."));
            } else if (mismaUnidad && config != null && config.getTanqueCapacidadGal() != null && config.getTanqueCapacidadGal().signum() > 0
                    && config.getConsumoEstandar() != null && config.getConsumoEstandar().signum() > 0) {
                BigDecimal alcance = config.getTanqueCapacidadGal().multiply(config.getConsumoEstandar())
                        .multiply(BigDecimal.valueOf(tanques)).multiply(MARGEN_TANQUE);
                if (recorrido.compareTo(alcance) > 0) {
                    pedirConfirmacion(confirmada, "Son " + texto(recorrido) + unidad + " más que en el " + previa
                            + ": más de lo que alcanza a recorrer con el tanque lleno.");
                }
            }
        }
        if (siguiente != null && lectura.compareTo(siguiente.getHorometroKm()) > 0) {
            pedirConfirmacion(confirmada, "La lectura " + texto(lectura) + unidad + " es mayor que la de un tanqueo posterior ("
                    + texto(siguiente.getHorometroKm()) + unidad + ", " + dia(siguiente).format(FECHA) + ").");
        }
    }

    /** Con la misma fecha y hora manda el orden de registro (el nuevo va de último), igual que en Rendimiento. */
    private static boolean esAnterior(RefuelingRecordsEntity t, LocalDateTime fecha, Long idPropio) {
        int orden = t.getFechaRegistro().toLocalDateTime().compareTo(fecha);
        return orden < 0 || (orden == 0 && (idPropio == null || t.getId() < idPropio));
    }

    private static void pedirConfirmacion(boolean confirmada, String motivo) {
        if (!confirmada) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, motivo);
        }
    }

    private static LocalDate dia(RefuelingRecordsEntity t) {
        return t.getFechaRegistro().toLocalDateTime().toLocalDate();
    }

    private static String texto(BigDecimal valor) {
        return valor.stripTrailingZeros().toPlainString();
    }
}
