-- =====================================================================================================
-- V62 — Citas sin mes (D20, D21, P6)
-- =====================================================================================================
-- Una cita puede no tener mes fijo: se hace cuando se pueda dentro de su año, con plazo hasta el 31/12.
-- No cuenta en el avance ni en el porcentaje de cumplimiento (D21), pero sigue siendo una cita: el móvil
-- la ve, la visita se enlaza a ella y el Cronograma la muestra en la columna «Sin mes».
--
--   mes NULL         cita sin mes. El CHECK (mes BETWEEN 1 AND 12) de V29 ya deja pasar el NULL.
--   Índice único     con COALESCE(mes, 0): sin él dos citas sin mes iguales pasarían (los NULL son distintos).
--   v_mant_cumplimiento    sigue trayendo las citas sin mes (mes NULL): es la lista de citas, no el avance.
--   Vistas de indicadores  las excluyen de lo programado y lo cumplido.
-- =====================================================================================================

ALTER TABLE mant_programacion ALTER COLUMN mes DROP NOT NULL;

DROP INDEX ux_mant_programacion_vigente;
CREATE UNIQUE INDEX ux_mant_programacion_vigente
    ON mant_programacion (anio, COALESCE(mes, 0), actividad_id, estacion_id)
    WHERE status = TRUE AND estado <> 'RETIRADA';

CREATE OR REPLACE VIEW v_mant_indicadores_estacion AS
WITH cumplimiento AS (
    SELECT estacion_id,
           COUNT(*)                          AS programado,
           COUNT(*) FILTER (WHERE cumple)    AS cumple,
           COUNT(*) FILTER (WHERE NOT cumple) AS no_cumple
    FROM v_mant_cumplimiento
    WHERE mes IS NOT NULL
    GROUP BY estacion_id
),
ejecuciones AS (
    SELECT estacion_id,
           COUNT(*) FILTER (WHERE es_programada)                    AS ejecutado_programado,
           COUNT(*) FILTER (WHERE NOT es_programada)                AS ejecutado_no_programado,
           COUNT(*) FILTER (WHERE tipo_actividad = 'MANTENIMIENTO') AS ejecutado_mantenimiento,
           COUNT(*) FILTER (WHERE tipo_actividad = 'INSPECCION')    AS ejecutado_inspeccion,
           COUNT(*)                                                  AS ejecutado_total
    FROM mant_ejecucion
    GROUP BY estacion_id
)
SELECT
    e.id                                                                       AS estacion_id,
    e.nombre                                                                   AS estacion_nombre,
    e.tipo                                                                     AS estacion_tipo,
    COALESCE(c.programado, 0)                                                  AS programado,
    COALESCE(c.cumple, 0)                                                      AS cumple,
    COALESCE(c.no_cumple, 0)                                                   AS no_cumple,
    ROUND(100.0 * COALESCE(c.cumple, 0) / NULLIF(c.programado, 0), 1)          AS porcentaje_cumplimiento,
    COALESCE(ej.ejecutado_programado, 0)                                       AS ejecutado_programado,
    COALESCE(ej.ejecutado_no_programado, 0)                                    AS ejecutado_no_programado,
    COALESCE(ej.ejecutado_mantenimiento, 0)                                    AS ejecutado_mantenimiento,
    COALESCE(ej.ejecutado_inspeccion, 0)                                       AS ejecutado_inspeccion,
    COALESCE(ej.ejecutado_total, 0)                                            AS ejecutado_total
FROM mant_estacion e
LEFT JOIN cumplimiento c ON c.estacion_id = e.id
LEFT JOIN ejecuciones ej ON ej.estacion_id = e.id
WHERE e.status = TRUE;

CREATE OR REPLACE VIEW v_mant_resumen_actividad AS
WITH cumplimiento AS (
    SELECT actividad_id,
           COUNT(*)                       AS programado,
           COUNT(*) FILTER (WHERE cumple) AS cumple
    FROM v_mant_cumplimiento
    WHERE mes IS NOT NULL
    GROUP BY actividad_id
),
ejecuciones AS (
    SELECT actividad_id,
           COUNT(*) FILTER (WHERE NOT es_programada)                    AS ejecutado_no_programado,
           COUNT(*) FILTER (WHERE tipo_actividad = 'MANTENIMIENTO')     AS mantenimiento,
           COUNT(*) FILTER (WHERE tipo_actividad = 'INSPECCION')        AS inspeccion,
           COUNT(*)                                                      AS ejecutado_total
    FROM mant_ejecucion
    WHERE actividad_id IS NOT NULL
    GROUP BY actividad_id
)
SELECT
    a.id                                     AS actividad_id,
    a.nombre                                 AS actividad_nombre,
    d.codigo                                 AS disciplina,
    COALESCE(c.programado, 0)                AS programado_anual,
    COALESCE(ej.ejecutado_total, 0)          AS ejecutado_anual,
    COALESCE(ej.ejecutado_no_programado, 0)  AS ejecutado_no_programado,
    COALESCE(ej.mantenimiento, 0)            AS mantenimiento,
    COALESCE(ej.inspeccion, 0)               AS inspeccion,
    COALESCE(ej.ejecutado_total, 0)          AS ejecutado_total
FROM mant_actividad a
JOIN mant_disciplina d ON d.id = a.disciplina_id
LEFT JOIN cumplimiento c ON c.actividad_id = a.id
LEFT JOIN ejecuciones ej ON ej.actividad_id = a.id
WHERE a.status = TRUE;
