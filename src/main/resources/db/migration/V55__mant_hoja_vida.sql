-- Hoja de vida por estación (Eléctrico primero; Electromecánico reutiliza el modelo).
-- Plan: Documentos-estaciones/02-planes-desarrollo/hoja-de-vida/plan-desarrollo-hoja-de-vida.md
--
--   mant_equipo             cada equipo físico de una instalación (único en su estación).
--   mant_equipo_disciplina  en qué disciplinas aparece (un motor: Eléctrico y Electromecánico).
--   mant_repuesto           los repuestos de cada elemento de un conjunto, con su vida útil.
--   mant_ejecucion_repuesto lo que se cambió en cada visita, con el próximo cambio ya calculado.
--   mant_lectura_horas      horas de funcionamiento leídas en la visita.
-- Nada de esto es obligatorio para las visitas viejas: todo es tabla nueva o columna que puede ir vacía.

-- Qué hace cada disciplina (V53): Eléctrico marca equipos y pregunta por repuestos.
ALTER TABLE mant_disciplina ADD COLUMN usa_repuestos BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE mant_disciplina SET usa_equipos = TRUE, usa_repuestos = TRUE WHERE codigo = 'ELECTRICO';

-- Cómo nacen los equipos de un conjunto:
--   varios_equipos = TRUE  → hay varios por instalación (Motores, Gabinete de potencia): se cargan
--                            (script o Configuración) y el móvil pregunta «¿Cuál?».
--   varios_equipos = FALSE → uno por instalación: se crea solo con la primera visita que lo marca.
-- lleva_horas: sus equipos registran horas de funcionamiento (motores).
ALTER TABLE mant_conjunto ADD COLUMN varios_equipos BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE mant_conjunto ADD COLUMN lleva_horas BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE mant_equipo (
    id                BIGSERIAL    PRIMARY KEY,
    estacion_id       BIGINT       NOT NULL REFERENCES mant_estacion(id),
    conjunto_id       BIGINT       NOT NULL REFERENCES mant_conjunto(id),
    nombre            VARCHAR(200) NOT NULL,
    -- SCRIPT (carga inicial), ADMIN (Configuración) o PRIMERA_VISITA (creado al marcar su conjunto).
    origen            VARCHAR(20)  NOT NULL DEFAULT 'ADMIN'
                      CHECK (origen IN ('SCRIPT', 'ADMIN', 'PRIMERA_VISITA')),
    -- Ficha técnica, toda opcional (formato F18-P01-M).
    codigo            VARCHAR(60),
    marca             VARCHAR(120),
    modelo            VARCHAR(120),
    potencia          VARCHAR(120),
    serie             VARCHAR(120),
    anio_adquisicion  INTEGER      CHECK (anio_adquisicion IS NULL OR anio_adquisicion BETWEEN 1900 AND 2100),
    -- NULL = no se sabe (en el F18 no se marca ninguna casilla).
    tiene_manual      BOOLEAN,
    cargo_responsable VARCHAR(120),
    observaciones     VARCHAR(500),
    orden             SMALLINT     NOT NULL DEFAULT 0,
    -- Dar de baja es status = FALSE, nunca borrar: las visitas lo siguen mostrando.
    status            BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en         TIMESTAMP    NOT NULL DEFAULT NOW(),
    actualizado_en    TIMESTAMP    NOT NULL DEFAULT NOW()
);
-- Único en su estación aunque se llame igual en otra (decisión 1); dos visitas que crean a la vez
-- el mismo equipo chocan aquí y el móvil reintenta (la segunda ya lo encuentra).
CREATE UNIQUE INDEX uq_mant_equipo_nombre ON mant_equipo (estacion_id, LOWER(nombre)) WHERE status;
CREATE INDEX idx_mant_equipo_estacion_conjunto ON mant_equipo (estacion_id, conjunto_id);

CREATE TABLE mant_equipo_disciplina (
    equipo_id     BIGINT NOT NULL REFERENCES mant_equipo(id),
    disciplina_id BIGINT NOT NULL REFERENCES mant_disciplina(id),
    PRIMARY KEY (equipo_id, disciplina_id)
);

CREATE TABLE mant_repuesto (
    id                   BIGSERIAL    PRIMARY KEY,
    conjunto_elemento_id BIGINT       NOT NULL REFERENCES mant_conjunto_elemento(id),
    nombre               VARCHAR(200) NOT NULL,
    unidad               VARCHAR(30)  NOT NULL DEFAULT 'unidad',
    -- Cada cuánto se cambia: en meses o en horas, nunca las dos; las dos NULL = sin fecha.
    vida_util_meses      INTEGER      CHECK (vida_util_meses IS NULL OR vida_util_meses > 0),
    vida_util_horas      INTEGER      CHECK (vida_util_horas IS NULL OR vida_util_horas > 0),
    -- Lo escribió un operario con «Otro»: el administrador lo acepta o lo une a uno existente.
    provisional          BOOLEAN      NOT NULL DEFAULT FALSE,
    orden                SMALLINT     NOT NULL DEFAULT 0,
    status               BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en            TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_mant_repuesto_vida CHECK (vida_util_meses IS NULL OR vida_util_horas IS NULL)
);
CREATE UNIQUE INDEX uq_mant_repuesto_nombre ON mant_repuesto (conjunto_elemento_id, LOWER(nombre)) WHERE status;

-- El elemento marcado en la visita ahora dice también en qué equipo (Motor 3); NULL en visitas
-- viejas y en conjuntos sin equipos cargados.
ALTER TABLE mant_ejecucion_elemento ADD COLUMN equipo_id BIGINT REFERENCES mant_equipo(id);
DROP INDEX uq_mant_ejecucion_elemento;
CREATE UNIQUE INDEX uq_mant_ejecucion_elemento
    ON mant_ejecucion_elemento (ejecucion_id, COALESCE(conjunto_id, 0), COALESCE(equipo_id, 0), elemento_id);
CREATE INDEX idx_mant_ejecucion_elemento_equipo ON mant_ejecucion_elemento (equipo_id);

CREATE TABLE mant_ejecucion_repuesto (
    id                   BIGSERIAL     PRIMARY KEY,
    ejecucion_id         BIGINT        NOT NULL REFERENCES mant_ejecucion(id),
    equipo_id            BIGINT        REFERENCES mant_equipo(id),
    conjunto_id          BIGINT        REFERENCES mant_conjunto(id),
    elemento_id          BIGINT        NOT NULL REFERENCES mant_elemento(id),
    -- Botón «Se cambió completo»: el repuesto es el elemento mismo (repuesto_id NULL).
    elemento_completo    BOOLEAN       NOT NULL DEFAULT FALSE,
    repuesto_id          BIGINT        REFERENCES mant_repuesto(id),
    -- Nombre tal como quedó en la visita: el historial se lee igual si después se renombra.
    repuesto_nombre      VARCHAR(200)  NOT NULL,
    cantidad             NUMERIC(10,2) NOT NULL CHECK (cantidad > 0),
    unidad               VARCHAR(30)   NOT NULL DEFAULT 'unidad',
    -- Se guarda al registrar: si después cambia la vida útil, el historial no se reescribe.
    proximo_cambio_fecha DATE,
    proximo_cambio_horas INTEGER
);
CREATE INDEX idx_mant_ejecucion_repuesto_ejecucion ON mant_ejecucion_repuesto (ejecucion_id);
CREATE INDEX idx_mant_ejecucion_repuesto_equipo ON mant_ejecucion_repuesto (equipo_id);

CREATE TABLE mant_lectura_horas (
    id           BIGSERIAL PRIMARY KEY,
    equipo_id    BIGINT    NOT NULL REFERENCES mant_equipo(id),
    ejecucion_id BIGINT    NOT NULL REFERENCES mant_ejecucion(id),
    horas        INTEGER   NOT NULL CHECK (horas >= 0),
    fecha        DATE      NOT NULL,
    -- Menor que la lectura anterior: se guarda (el operario ya confirmó «¿Seguro?») pero queda marcada.
    sospechosa   BOOLEAN   NOT NULL DEFAULT FALSE,
    CONSTRAINT uq_mant_lectura_horas UNIQUE (ejecucion_id, equipo_id)
);
CREATE INDEX idx_mant_lectura_horas_equipo ON mant_lectura_horas (equipo_id, fecha);
