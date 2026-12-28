-- =====================================================================================================
-- V76 — Cronograma: semana de la cita y aprobación de las modificaciones (reunión 2026-12-28)
-- =====================================================================================================
-- Semana: una cita con mes puede decir en qué semana del mes se hace. 1..4, la misma cuenta de la «semana de
-- ejecución» de las visitas (la 4 va del día 22 al fin de mes). Es organización: la cita sigue siendo del mes, y el
-- avance y el plazo no cambian. NULL = sin semana.
--
--   semana_nueva + cambio_semana   sobre una PUBLICADA: la semana que tendrá al publicar (NULL = quedará sin semana).
--   mant_publicacion_semana        qué semanas movió cada publicación, para poder deshacerla.
--
-- Aprobación: la primera publicación de un año la hace el supervisor directamente. Si el año ya está publicado, sus
-- cambios van en una solicitud con el porqué, y un administrador la aprueba (= publicar) o la rechaza.
-- =====================================================================================================

ALTER TABLE mant_programacion
    ADD COLUMN semana        SMALLINT CHECK (semana BETWEEN 1 AND 4),
    ADD COLUMN semana_nueva  SMALLINT CHECK (semana_nueva BETWEEN 1 AND 4),
    ADD COLUMN cambio_semana BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT mant_programacion_semana_con_mes
        CHECK (mes IS NOT NULL OR (semana IS NULL AND semana_nueva IS NULL)),
    ADD CONSTRAINT mant_programacion_semana_nueva_marcada
        CHECK (cambio_semana OR semana_nueva IS NULL);

ALTER TABLE mant_publicacion
    ADD COLUMN semanas    INT NOT NULL DEFAULT 0,
    ADD COLUMN comentario VARCHAR(500);

CREATE TABLE mant_publicacion_semana (
    id              BIGSERIAL PRIMARY KEY,
    publicacion_id  BIGINT    NOT NULL REFERENCES mant_publicacion(id),
    programacion_id BIGINT    NOT NULL REFERENCES mant_programacion(id),
    semana_antes    SMALLINT,
    semana_despues  SMALLINT
);
CREATE INDEX idx_mant_publicacion_semana_publicacion ON mant_publicacion_semana(publicacion_id);

CREATE TABLE mant_solicitud_publicacion (
    id              BIGSERIAL    PRIMARY KEY,
    anio            SMALLINT     NOT NULL,
    solicitada_por  BIGINT       NOT NULL REFERENCES users(id),
    solicitada_en   TIMESTAMP    NOT NULL,
    comentario      VARCHAR(500) NOT NULL,
    altas           INT          NOT NULL,
    bajas           INT          NOT NULL,
    semanas         INT          NOT NULL,
    estado          VARCHAR(10)  NOT NULL DEFAULT 'PENDIENTE'
                    CHECK (estado IN ('PENDIENTE', 'APROBADA', 'RECHAZADA', 'RETIRADA')),
    respuesta       VARCHAR(500),
    respondida_por  BIGINT       REFERENCES users(id),
    respondida_en   TIMESTAMP,
    publicacion_id  BIGINT       REFERENCES mant_publicacion(id),
    CONSTRAINT mant_solicitud_respondida_completa
        CHECK (estado = 'PENDIENTE' OR (respondida_por IS NOT NULL AND respondida_en IS NOT NULL))
);
-- Una sola solicitud pendiente por año: el borrador del año es uno solo.
CREATE UNIQUE INDEX ux_mant_solicitud_pendiente ON mant_solicitud_publicacion(anio) WHERE estado = 'PENDIENTE';

-- El móvil arma su Cronograma con esta vista: la semana va al final. La cita con cambio de semana sin publicar
-- sigue mostrando la que está publicada.
CREATE OR REPLACE VIEW v_mant_cumplimiento AS
SELECT
    p.id                AS programacion_id,
    p.anio,
    p.mes,
    e.id                AS estacion_id,
    e.nombre            AS estacion_nombre,
    e.tipo              AS estacion_tipo,
    a.id                AS actividad_id,
    a.nombre            AS actividad_nombre,
    d.codigo            AS disciplina,
    COUNT(ej.id)        AS ejecutado,
    (COUNT(ej.id) > 0)  AS cumple,
    MIN(ej.fecha)       AS fecha_ejecucion,
    p.semana            AS semana
FROM mant_programacion p
JOIN mant_estacion e ON e.id = p.estacion_id
JOIN mant_actividad a ON a.id = p.actividad_id
JOIN mant_disciplina d ON d.id = a.disciplina_id
LEFT JOIN mant_ejecucion ej ON ej.programacion_id = p.id
WHERE p.status = TRUE
  AND p.estado = 'PUBLICADA'
GROUP BY p.id, p.anio, p.mes, e.id, e.nombre, e.tipo, a.id, a.nombre, d.codigo, p.semana;
