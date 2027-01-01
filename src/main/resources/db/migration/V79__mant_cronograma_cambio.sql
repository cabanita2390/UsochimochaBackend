-- =====================================================================================================
-- V79 — Historial del cronograma con el detalle de cada cambio (2026-12-29)
-- =====================================================================================================
-- Hasta aquí el historial solo sabía cuántas citas cambiaron. Cada publicación y cada solicitud guardan ahora una
-- copia de sus cambios, que no se pierde al deshacer, rechazar o seguir editando el borrador.
--   tipo          ALTA (semana = en la que entra) · BAJA (semana_antes = en la que estaba) · SEMANA (las dos)
--   Pasar una cita de mes es una BAJA y una ALTA de la misma actividad y estación: la web las une al mostrarlas.
CREATE TABLE mant_cronograma_cambio (
    id              BIGSERIAL   PRIMARY KEY,
    publicacion_id  BIGINT      REFERENCES mant_publicacion(id),
    solicitud_id    BIGINT      REFERENCES mant_solicitud_publicacion(id),
    tipo            VARCHAR(10) NOT NULL CHECK (tipo IN ('ALTA', 'BAJA', 'SEMANA')),
    estacion_id     BIGINT      NOT NULL REFERENCES mant_estacion(id),
    actividad_id    BIGINT      NOT NULL REFERENCES mant_actividad(id),
    mes             SMALLINT    CHECK (mes BETWEEN 1 AND 12),
    semana_antes    SMALLINT    CHECK (semana_antes BETWEEN 1 AND 4),
    semana          SMALLINT    CHECK (semana BETWEEN 1 AND 4),
    CONSTRAINT mant_cronograma_cambio_de_uno CHECK (num_nonnulls(publicacion_id, solicitud_id) = 1)
);
CREATE INDEX idx_mant_cronograma_cambio_publicacion ON mant_cronograma_cambio(publicacion_id);
CREATE INDEX idx_mant_cronograma_cambio_solicitud ON mant_cronograma_cambio(solicitud_id);

-- Lo ya publicado, con lo que se sabe (la carga inicial no: no fue un cambio). La semana con la que entró una cita es
-- la que tenía antes de su primer cambio de semana. De las solicitudes viejas no quedó el detalle.
INSERT INTO mant_cronograma_cambio (publicacion_id, tipo, estacion_id, actividad_id, mes, semana)
SELECT pub.id, 'ALTA', p.estacion_id, p.actividad_id, p.mes,
       CASE WHEN primero.id IS NOT NULL THEN primero.semana_antes ELSE p.semana END
FROM mant_programacion p
JOIN mant_publicacion pub ON pub.id = p.publicada_en_id AND NOT pub.inicial
LEFT JOIN LATERAL (SELECT s.id, s.semana_antes FROM mant_publicacion_semana s
                   WHERE s.programacion_id = p.id ORDER BY s.id LIMIT 1) primero ON TRUE
WHERE p.status
ORDER BY p.id;

INSERT INTO mant_cronograma_cambio (publicacion_id, tipo, estacion_id, actividad_id, mes, semana_antes)
SELECT p.retirada_en_id, 'BAJA', p.estacion_id, p.actividad_id, p.mes, p.semana
FROM mant_programacion p
WHERE p.retirada_en_id IS NOT NULL AND p.status
ORDER BY p.id;

INSERT INTO mant_cronograma_cambio (publicacion_id, tipo, estacion_id, actividad_id, mes, semana_antes, semana)
SELECT s.publicacion_id, 'SEMANA', p.estacion_id, p.actividad_id, p.mes, s.semana_antes, s.semana_despues
FROM mant_publicacion_semana s
JOIN mant_programacion p ON p.id = s.programacion_id
ORDER BY s.id;
