package com.app.usochicamochabackend.update.application.service;

import com.app.usochicamochabackend.fuel.infrastructure.entity.RefuelingRecordsEntity;
import com.app.usochicamochabackend.fuel.infrastructure.repository.AssetFuelConfigRepository;
import com.app.usochicamochabackend.fuel.infrastructure.repository.RefuelingRecordsRepository;
import com.app.usochicamochabackend.machine.infrastructure.repository.MachineRepository;
import com.app.usochicamochabackend.review.infrastructure.entity.InspectionEntity;
import com.app.usochicamochabackend.review.infrastructure.repository.InspectionRepository;
import com.app.usochicamochabackend.update.infrastructure.entity.OilChangeEntity;
import com.app.usochicamochabackend.update.infrastructure.repository.OilChangeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * "Horómetro actual" de una máquina para el Consolidado de aceites y sus alertas: la
 * lectura más alta entre la última inspección, el último cambio de aceite (motor e
 * hidráulico) y el último tanqueo, con la fecha de esa lectura.
 *
 * Una lectura vacía o en cero es «sin lectura» (un imprevisto se puede reportar sin
 * horómetro): se usa la anterior que sí lo tenga. Antes esa inspección tapaba a la
 * anterior, el horómetro volvía al del último cambio de aceite y la alerta se apagaba.
 *
 * Sale siempre de los registros: al corregir o eliminar uno, la lectura se corrige sola.
 * machines.horometro_actual es solo una copia de esto ({@link #refrescar}), la que precarga
 * el formulario de tanqueo. Un cambio atrasado (horómetro menor) no afecta la lectura.
 */
@Component
@RequiredArgsConstructor
public class LecturaHorometroMaquina {

    public enum Origen {
        INSPECCION("la última inspección"),
        ACEITE_MOTOR("el último cambio de aceite de motor"),
        ACEITE_HIDRAULICO("el último cambio de aceite hidráulico"),
        TANQUEO("el último tanqueo");

        private final String texto;

        Origen(String texto) {
            this.texto = texto;
        }

        public String texto() {
            return texto;
        }
    }

    public record Lectura(Double horometro, LocalDateTime fecha, Origen origen) {}

    private final InspectionRepository inspectionRepository;
    private final OilChangeRepository oilChangeRepository;
    private final RefuelingRecordsRepository refuelingRecordsRepository;
    private final AssetFuelConfigRepository assetFuelConfigRepository;
    private final MachineRepository machineRepository;

    /** Null si la máquina no tiene ningún registro con horómetro. */
    public Lectura ultima(Long machineId) {
        return mayor(Stream.concat(Stream.of(desdeInspeccion(machineId)), sinInspeccion(machineId)));
    }

    /** La lectura que quedaría si la última inspección no contara. */
    public Lectura ultimaSinInspeccion(Long machineId) {
        return mayor(sinInspeccion(machineId));
    }

    /** Deja machines.horometro_actual igual a la lectura vigente. Sin ninguna lectura no la toca. */
    public void refrescar(Long machineId) {
        // Una máquina que tanquea por kilómetros precarga su último km, no las horas.
        Lectura lectura = tanqueaPorKilometros(machineId) ? desdeTanqueo(machineId) : ultima(machineId);
        if (lectura == null) {
            return;
        }
        int horometro = (int) Math.round(lectura.horometro());
        machineRepository.findById(machineId)
                .filter(m -> !Objects.equals(m.getHorometroActual(), horometro))
                .ifPresent(m -> {
                    m.setHorometroActual(horometro);
                    machineRepository.save(m);
                });
    }

    private Stream<Lectura> sinInspeccion(Long machineId) {
        return Stream.of(
                desdeCambio(oilChangeRepository.getLastMotorOilChangeByMachineId(machineId), Origen.ACEITE_MOTOR),
                desdeCambio(oilChangeRepository.getLastHydraulicOilChangeByMachineId(machineId), Origen.ACEITE_HIDRAULICO),
                // Nunca comparar kilómetros con horas.
                tanqueaPorKilometros(machineId) ? null : desdeTanqueo(machineId));
    }

    private static Lectura mayor(Stream<Lectura> lecturas) {
        return lecturas
                .filter(Objects::nonNull)
                // A igual horómetro gana la primera del Stream (la inspección): es la lectura "oficial".
                .reduce((a, b) -> b.horometro() > a.horometro() ? b : a)
                .orElse(null);
    }

    private Lectura desdeInspeccion(Long machineId) {
        InspectionEntity i = inspectionRepository.getLastInspectionConHorometro(machineId);
        return i == null ? null : lectura(i.getHourMeter(), i.getDateStamp(), Origen.INSPECCION);
    }

    private static Lectura desdeCambio(OilChangeEntity cambio, Origen origen) {
        return cambio == null ? null : lectura(cambio.getHourMeter(), cambio.getDateStamp(), origen);
    }

    private Lectura desdeTanqueo(Long machineId) {
        RefuelingRecordsEntity t = refuelingRecordsRepository.findUltimoConLecturaPorMachineId(machineId).orElse(null);
        return t == null ? null
                : lectura(t.getHorometroKm().doubleValue(), t.getFechaRegistro().toLocalDateTime(), Origen.TANQUEO);
    }

    private static Lectura lectura(Double horometro, LocalDateTime fecha, Origen origen) {
        return horometro == null || horometro <= 0 ? null : new Lectura(horometro, fecha, origen);
    }

    private boolean tanqueaPorKilometros(Long machineId) {
        return assetFuelConfigRepository.findByMachineId(machineId)
                .map(c -> c.getUnidadConsumo() != null && c.getUnidadConsumo().startsWith("KM_"))
                .orElse(false);
    }
}
