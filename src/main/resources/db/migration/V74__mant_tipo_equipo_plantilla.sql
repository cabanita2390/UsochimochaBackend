-- Tipo de equipo como plantilla (diseño: Documentos-estaciones/02-planes-desarrollo/plantilla-tipo-equipo/).
--
-- El tipo («Motor WEG 150 HP») deja de ser solo la ficha del F18: cada componente dice en qué disciplinas aparece
-- (las casillas), cada cuánto se cambia entero, sus repuestos (una lista propia, compartida por todas las
-- disciplinas) y lo que se mide en cada disciplina. El servidor proyecta esos componentes como elementos de cada
-- conjunto donde hay equipos de ese tipo (mant_conjunto_elemento.tipo_equipo_id), así la visita, los repuestos, las
-- medidas, el «Por revisar», la hoja de vida y el celular siguen leyendo mant_conjunto_elemento como hasta ahora.
--
--   mant_tipo_equipo                + rol (MOTOR/BOMBA/VALVULA, para el par), version (409 entre administradores)
--   mant_tipo_equipo_componente     + pide_detalle, vida útil del cambio total, paso_propio, lista de repuestos
--   mant_tipo_componente_disciplina las casillas: sin ninguna, el componente solo sale en el F18 (lo de antes)
--   mant_tipo_componente_medida     lo que se mide, por disciplina (se copia a cada fila proyectada)
--   mant_conjunto_elemento          + tipo_equipo_id, tipo_componente_id: NULL = elemento propio del conjunto
--   mant_lista_repuestos            + tipo_componente_id; disciplina_id opcional (la de un componente es de todas)
--   mant_conjunto                   + tipo_equipo_id: el tipo de los equipos que nacen en la primera visita
--                                   + tipo_equipo_bomba_id: en un par, el de la bomba (tipo_equipo_id es el del motor)
--   mant_equipo_componente_quitado  excepciones: «este motor no tiene ventilador»
--
-- Nada cambia para los datos que ya existen: los tipos quedan sin casillas y los conjuntos con sus elementos.

-- Tipo --------------------------------------------------------------------------------------------------
ALTER TABLE mant_tipo_equipo
    ADD COLUMN rol     VARCHAR(10) CONSTRAINT ck_mant_tipo_equipo_rol CHECK (rol IN ('MOTOR', 'BOMBA', 'VALVULA')),
    ADD COLUMN version INTEGER     NOT NULL DEFAULT 0;

-- Listas de repuestos de un componente ------------------------------------------------------------------
-- Los repuestos de un componente sirven en todas sus disciplinas: la lista no es de una disciplina.
ALTER TABLE mant_lista_repuestos ALTER COLUMN disciplina_id DROP NOT NULL;

-- Componente --------------------------------------------------------------------------------------------
ALTER TABLE mant_tipo_equipo_componente
    ADD COLUMN pide_detalle       BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN paso_propio        BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN vida_util_meses    INTEGER CHECK (vida_util_meses IS NULL OR vida_util_meses > 0),
    ADD COLUMN vida_util_horas    INTEGER CHECK (vida_util_horas IS NULL OR vida_util_horas > 0),
    ADD COLUMN lista_repuestos_id BIGINT  REFERENCES mant_lista_repuestos(id),
    ADD CONSTRAINT ck_mant_tipo_equipo_componente_vida CHECK (vida_util_meses IS NULL OR vida_util_horas IS NULL);

ALTER TABLE mant_lista_repuestos ADD COLUMN tipo_componente_id BIGINT REFERENCES mant_tipo_equipo_componente(id);
CREATE UNIQUE INDEX uq_mant_lista_repuestos_componente ON mant_lista_repuestos (tipo_componente_id)
    WHERE tipo_componente_id IS NOT NULL;
-- Una lista es de una disciplina o de un componente.
ALTER TABLE mant_lista_repuestos ADD CONSTRAINT ck_mant_lista_repuestos_duenio
    CHECK (disciplina_id IS NOT NULL OR tipo_componente_id IS NOT NULL);

CREATE TABLE mant_tipo_componente_disciplina (
    componente_id BIGINT NOT NULL REFERENCES mant_tipo_equipo_componente(id),
    disciplina_id BIGINT NOT NULL REFERENCES mant_disciplina(id),
    PRIMARY KEY (componente_id, disciplina_id)
);
CREATE INDEX idx_mant_tipo_componente_disciplina_disciplina ON mant_tipo_componente_disciplina (disciplina_id);

CREATE TABLE mant_tipo_componente_medida (
    id            BIGSERIAL     PRIMARY KEY,
    componente_id BIGINT        NOT NULL REFERENCES mant_tipo_equipo_componente(id),
    disciplina_id BIGINT        NOT NULL REFERENCES mant_disciplina(id),
    nombre        VARCHAR(120)  NOT NULL,
    grupo         VARCHAR(60),
    tipo          VARCHAR(10)   NOT NULL CHECK (tipo IN ('NUMERO', 'SI_NO', 'OPCION')),
    unidad        VARCHAR(30),
    minimo        NUMERIC(12,3),
    maximo        NUMERIC(12,3),
    entero        BOOLEAN       NOT NULL DEFAULT FALSE,
    opciones      VARCHAR(500),
    orden         SMALLINT      NOT NULL DEFAULT 0,
    status        BOOLEAN       NOT NULL DEFAULT TRUE,
    CONSTRAINT ck_mant_tipo_componente_medida_rango CHECK (minimo IS NULL OR maximo IS NULL OR minimo <= maximo),
    CONSTRAINT ck_mant_tipo_componente_medida_opciones CHECK (tipo <> 'OPCION' OR opciones IS NOT NULL)
);
CREATE INDEX idx_mant_tipo_componente_medida_componente ON mant_tipo_componente_medida (componente_id);

-- Filas proyectadas en los conjuntos ---------------------------------------------------------------------
ALTER TABLE mant_conjunto_elemento
    ADD COLUMN tipo_equipo_id     BIGINT REFERENCES mant_tipo_equipo(id),
    ADD COLUMN tipo_componente_id BIGINT REFERENCES mant_tipo_equipo_componente(id),
    ADD CONSTRAINT ck_mant_conjunto_elemento_tipo
        CHECK ((tipo_equipo_id IS NULL) = (tipo_componente_id IS NULL));
-- El mismo elemento puede estar como propio del conjunto y como componente de uno o varios tipos («Rodamientos»
-- del Motor 50 HP y del Motor 150 HP, cada uno con sus referencias).
ALTER TABLE mant_conjunto_elemento DROP CONSTRAINT uq_mant_conjunto_elemento;
CREATE UNIQUE INDEX uq_mant_conjunto_elemento
    ON mant_conjunto_elemento (conjunto_id, elemento_id, COALESCE(tipo_equipo_id, 0));
CREATE INDEX idx_mant_conjunto_elemento_tipo ON mant_conjunto_elemento (tipo_equipo_id);

-- Tipo de los equipos que nacen en la primera visita ------------------------------------------------------
ALTER TABLE mant_conjunto ADD COLUMN tipo_equipo_id BIGINT REFERENCES mant_tipo_equipo(id);
-- En un conjunto por par, tipo_equipo_id es el del motor y tipo_equipo_bomba_id el de la bomba de la línea que nace con
-- la primera visita. Fuera del par queda NULL.
ALTER TABLE mant_conjunto ADD COLUMN tipo_equipo_bomba_id BIGINT REFERENCES mant_tipo_equipo(id);

-- Excepciones de un equipo -------------------------------------------------------------------------------
CREATE TABLE mant_equipo_componente_quitado (
    equipo_id     BIGINT NOT NULL REFERENCES mant_equipo(id),
    componente_id BIGINT NOT NULL REFERENCES mant_tipo_equipo_componente(id),
    PRIMARY KEY (equipo_id, componente_id)
);
