-- Por qué no se hizo a tiempo una cita vencida (diseño aprobado el 2026-12-10).
--   mant_motivo_retraso        lista que el administrador edita en Configuración; el móvil la baja y la ofrece
--                              cuando la visita queda enlazada a una cita cuyo mes ya pasó.
--   mant_ejecucion.motivo_*    lo que respondió el operario: un motivo de la lista, o «Otro motivo» con su texto
--                              (motivo_retraso_id NULL + motivo_retraso_detalle). Ambos NULL = la cita no estaba
--                              vencida, o la visita es anterior a esta pregunta. El servidor no los exige: las colas
--                              offline de móviles anteriores siguen entrando.

CREATE TABLE mant_motivo_retraso (
    id        BIGSERIAL    PRIMARY KEY,
    nombre    VARCHAR(120) NOT NULL,
    orden     SMALLINT     NOT NULL DEFAULT 0,
    -- Quitarlo es status = FALSE, nunca borrar: las visitas que lo usaron lo siguen nombrando.
    status    BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en TIMESTAMP    NOT NULL DEFAULT NOW()
);
CREATE UNIQUE INDEX uq_mant_motivo_retraso_nombre ON mant_motivo_retraso (LOWER(nombre)) WHERE status;

-- Sin lista inicial: el administrador crea los motivos en Configuración (2026-12-24). El móvil siempre ofrece
-- «Otro motivo» con texto libre, así que la pregunta funciona aunque la lista esté vacía.

ALTER TABLE mant_ejecucion ADD COLUMN motivo_retraso_id BIGINT REFERENCES mant_motivo_retraso(id);
ALTER TABLE mant_ejecucion ADD COLUMN motivo_retraso_detalle VARCHAR(300);
CREATE INDEX idx_mant_ejecucion_motivo_retraso ON mant_ejecucion (motivo_retraso_id);
