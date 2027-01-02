package com.app.usochicamochabackend.review.infrastructure.repository;

import com.app.usochicamochabackend.review.infrastructure.entity.InspectionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface InspectionRepository extends JpaRepository<InspectionEntity, Long> {
    List<InspectionEntity> findByMachineId(Long machineId);

    @Query(
            value = "SELECT * FROM inspections WHERE machine_id = :machineId ORDER BY date_stamp DESC LIMIT 1",
            nativeQuery = true
    )
    InspectionEntity getLastInspection(@Param("machineId") Long machineId);

    /** La última que sí trae horómetro: un imprevisto se puede reportar sin él (vacío o 0). */
    @Query(
            value = "SELECT * FROM inspections WHERE machine_id = :machineId AND hour_meter > 0 "
                    + "ORDER BY date_stamp DESC, id DESC LIMIT 1",
            nativeQuery = true
    )
    InspectionEntity getLastInspectionConHorometro(@Param("machineId") Long machineId);

    List<InspectionEntity> findByMachineIdAndUserIdAndDateStampAfter(Long machineId, Long userId, LocalDateTime dateStamp);

    Optional<InspectionEntity> findByUUID(String uuid);

    /** Última inspección de cada máquina activa; si dos tienen la misma fecha, vienen ambas, primero la más nueva. */
    @Query("SELECT i FROM InspectionEntity i JOIN FETCH i.machine m LEFT JOIN FETCH i.user WHERE m.status = true "
            + "AND i.dateStamp = (SELECT MAX(o.dateStamp) FROM InspectionEntity o WHERE o.machine = i.machine) "
            + "ORDER BY i.id DESC")
    List<InspectionEntity> findUltimasPorMaquinaActiva();

    /** Todas, también las antiguas sin usuario; primero la registrada de última. */
    @Query("SELECT i FROM InspectionEntity i LEFT JOIN FETCH i.machine LEFT JOIN FETCH i.user ORDER BY i.id DESC")
    List<InspectionEntity> findTodasRecientesPrimero();

    @Query("SELECT i FROM InspectionEntity i JOIN FETCH i.machine JOIN FETCH i.user")
    List<InspectionEntity> findAllWithMachineAndUser();
}