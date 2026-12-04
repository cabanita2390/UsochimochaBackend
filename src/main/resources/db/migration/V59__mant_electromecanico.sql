-- Electromecánico (plan `Documentos-estaciones/02-planes-desarrollo/electromecanico/`, decisiones del 2026-12-03):
--   mant_equipo_conjunto   D10: el mismo equipo físico visto desde cada especialidad. El Motor 1 está en
--                          «Motores» (Eléctrico) y en «Motor» / «Conjunto Motor-Bomba» (Electromecánico),
--                          cada conjunto con sus elementos. mant_equipo.conjunto_id queda como el de origen.
--   mant_subsistema        D12: líneas de bombeo de una estación (bomba + motor + válvulas), opcional en el equipo.
--   mant_medida            D13: lo que se mide al marcar un elemento (alineación, cordón), definido en Configuración.
--   mant_ejecucion_medida  D13: el valor medido en la visita, por visita × equipo × elemento.
--   critico                Pregunta 21: el elemento marcado es un componente crítico (como con_hallazgo, V57).

-- D10 ------------------------------------------------------------------------------------------------
CREATE TABLE mant_equipo_conjunto (
    equipo_id   BIGINT NOT NULL REFERENCES mant_equipo(id),
    conjunto_id BIGINT NOT NULL REFERENCES mant_conjunto(id),
    PRIMARY KEY (equipo_id, conjunto_id)
);
CREATE INDEX idx_mant_equipo_conjunto_conjunto ON mant_equipo_conjunto (conjunto_id);
-- Cada equipo que ya existe sigue apareciendo en su conjunto de siempre: Eléctrico no cambia.
INSERT INTO mant_equipo_conjunto (equipo_id, conjunto_id) SELECT id, conjunto_id FROM mant_equipo;

-- D12 ------------------------------------------------------------------------------------------------
CREATE TABLE mant_subsistema (
    id          BIGSERIAL    PRIMARY KEY,
    estacion_id BIGINT       NOT NULL REFERENCES mant_estacion(id),
    nombre      VARCHAR(120) NOT NULL,
    orden       SMALLINT     NOT NULL DEFAULT 0,
    -- Quitarlo es status = FALSE, nunca borrar: sus equipos y su historia lo siguen nombrando.
    status      BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en   TIMESTAMP    NOT NULL DEFAULT NOW()
);
CREATE UNIQUE INDEX uq_mant_subsistema_nombre ON mant_subsistema (estacion_id, LOWER(nombre)) WHERE status;

-- Opcional: un transformador o un gabinete no son de una línea.
ALTER TABLE mant_equipo ADD COLUMN subsistema_id BIGINT REFERENCES mant_subsistema(id);
CREATE INDEX idx_mant_equipo_subsistema ON mant_equipo (subsistema_id);

-- D13 ------------------------------------------------------------------------------------------------
CREATE TABLE mant_medida (
    id                   BIGSERIAL     PRIMARY KEY,
    conjunto_elemento_id BIGINT        NOT NULL REFERENCES mant_conjunto_elemento(id),
    nombre               VARCHAR(120)  NOT NULL,
    -- NUMERO (con unidad y rango), SI_NO u OPCION (una de las opciones).
    tipo                 VARCHAR(10)   NOT NULL CHECK (tipo IN ('NUMERO', 'SI_NO', 'OPCION')),
    unidad               VARCHAR(30),
    minimo               NUMERIC(12,3),
    maximo               NUMERIC(12,3),
    entero               BOOLEAN       NOT NULL DEFAULT FALSE,
    -- Solo OPCION: las opciones en su orden, separadas por «|».
    opciones             VARCHAR(500),
    orden                SMALLINT      NOT NULL DEFAULT 0,
    status               BOOLEAN       NOT NULL DEFAULT TRUE,
    CONSTRAINT ck_mant_medida_rango CHECK (minimo IS NULL OR maximo IS NULL OR minimo <= maximo),
    CONSTRAINT ck_mant_medida_opciones CHECK (tipo <> 'OPCION' OR opciones IS NOT NULL)
);
CREATE UNIQUE INDEX uq_mant_medida_nombre ON mant_medida (conjunto_elemento_id, LOWER(nombre)) WHERE status;
CREATE INDEX idx_mant_medida_conjunto_elemento ON mant_medida (conjunto_elemento_id);

CREATE TABLE mant_ejecucion_medida (
    id                    BIGSERIAL    PRIMARY KEY,
    -- Va y viene con su elemento marcado: al quitar la marca al editar se va con ella.
    ejecucion_elemento_id BIGINT       NOT NULL REFERENCES mant_ejecucion_elemento(id) ON DELETE CASCADE,
    medida_id             BIGINT       NOT NULL REFERENCES mant_medida(id),
    -- Nombre y unidad tal como estaban: el historial se lee igual si después se renombran.
    nombre                VARCHAR(120) NOT NULL,
    unidad                VARCHAR(30),
    -- Normalizado: número con punto («12.5»), SI / NO, o el texto exacto de la opción.
    valor                 VARCHAR(120) NOT NULL,
    CONSTRAINT uq_mant_ejecucion_medida UNIQUE (ejecucion_elemento_id, medida_id)
);
CREATE INDEX idx_mant_ejecucion_medida_medida ON mant_ejecucion_medida (medida_id);

-- Pregunta 21 ----------------------------------------------------------------------------------------
ALTER TABLE mant_ejecucion_elemento ADD COLUMN critico BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE mant_disciplina ADD COLUMN usa_criticos BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE mant_disciplina SET usa_criticos = TRUE WHERE codigo = 'ELECTROMECANICO';
