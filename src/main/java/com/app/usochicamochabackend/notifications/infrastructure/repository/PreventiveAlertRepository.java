package com.app.usochicamochabackend.notifications.infrastructure.repository;

import com.app.usochicamochabackend.notifications.infrastructure.entity.PreventiveAlertEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public interface PreventiveAlertRepository extends JpaRepository<PreventiveAlertEntity, Long> {

    /**
     * Obtiene una alerta ACTIVA para un activo específico.
     * Busca por assetId, alertType, y opcionalmente alertSubtype.
     */
    @Query("SELECT p FROM PreventiveAlertEntity p " +
           "WHERE p.assetId = :assetId " +
           "AND p.alertType = :alertType " +
           "AND p.estado = 'ACTIVA' " +
           "AND p.status = true " +
           "AND (p.alertSubtype = :alertSubtype OR (:alertSubtype IS NULL AND p.alertSubtype IS NULL))")
    Optional<PreventiveAlertEntity> findActiveAlertForAsset(
        @Param("assetId") String assetId,
        @Param("alertType") String alertType,
        @Param("alertSubtype") String alertSubtype
    );

    /**
     * Retira (borrado lógico, status = false) las alertas ACTIVAS de un tipo para un assetId.
     * Nunca se borran filas: el índice único de V15 solo cuenta las de status = true.
     */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE PreventiveAlertEntity p SET p.status = false, p.fechaActualizacion = LOCAL DATETIME " +
           "WHERE p.assetId = :assetId " +
           "AND p.alertType = :alertType " +
           "AND p.estado = 'ACTIVA' " +
           "AND p.status = true")
    void deleteActiveAlertForAsset(
        @Param("assetId") String assetId,
        @Param("alertType") String alertType
    );

    /**
     * Retira (borrado lógico) las alertas ACTIVAS de un tipo y subtipo específico para un assetId.
     * A diferencia de {@link #deleteActiveAlertForAsset}, no arrastra otros subtipos
     * del mismo alertType (ej. no borra el aviso de TECNOMECANICA al resolver el de SOAT,
     * ni el de aceite HYDRAULIC al resolver el de MOTOR).
     */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE PreventiveAlertEntity p SET p.status = false, p.fechaActualizacion = LOCAL DATETIME " +
           "WHERE p.assetId = :assetId " +
           "AND p.alertType = :alertType " +
           "AND p.estado = 'ACTIVA' " +
           "AND p.status = true " +
           "AND (p.alertSubtype = :alertSubtype OR (:alertSubtype IS NULL AND p.alertSubtype IS NULL))")
    void deleteActiveAlertForAssetAndSubtype(
        @Param("assetId") String assetId,
        @Param("alertType") String alertType,
        @Param("alertSubtype") String alertSubtype
    );

    /**
     * Retira (borrado lógico) las alertas VERDES: no se muestran.
     */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE PreventiveAlertEntity p SET p.status = false, p.fechaActualizacion = LOCAL DATETIME " +
           "WHERE p.colorEstado = 'VERDE' AND p.status = true")
    void deleteGreenAlerts();

    /** Descartar una alerta desde la web: borrado lógico. Devuelve cuántas filas cambió (0 o 1). */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE PreventiveAlertEntity p SET p.status = false, p.fechaActualizacion = LOCAL DATETIME " +
           "WHERE p.id = :id AND p.status = true")
    int desactivar(@Param("id") Long id);

    /**
     * Obtiene todas las alertas en un estado específico.
     */
    List<PreventiveAlertEntity> findByEstado(String estado);

    /**
     * Obtiene todas las alertas activas de un assetId.
     */
    List<PreventiveAlertEntity> findByAssetIdAndEstado(String assetId, String estado);

    /**
     * Obtiene todas las alertas activas de un tipo específico.
     */
    List<PreventiveAlertEntity> findByAlertTypeAndEstado(String alertType, String estado);

    /**
     * Obtiene alertas por tipo de activo y estado.
     */
    List<PreventiveAlertEntity> findByAssetTypeAndEstado(String assetType, String estado);

    /**
     * Obtiene alertas con paginación por status (para REST API).
     */
    Page<PreventiveAlertEntity> findByStatus(Boolean status, Pageable pageable);

    /**
     * Obtiene alertas con paginación por estado y status.
     */
    Page<PreventiveAlertEntity> findByEstadoAndStatus(String estado, Boolean status, Pageable pageable);

    /**
     * Obtiene alertas de un activo específico con paginación.
     */
    Page<PreventiveAlertEntity> findByAssetIdAndStatus(String assetId, Boolean status, Pageable pageable);

    /**
     * Cuenta alertas por color y status.
     */
    long countByColorEstadoAndStatus(String colorEstado, Boolean status);

    /**
     * Obtiene alertas por tipo con paginación.
     */
    Page<PreventiveAlertEntity> findByAlertType(String alertType, Pageable pageable);
}
