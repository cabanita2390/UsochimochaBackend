-- «Pieza solo de este equipo».
--
-- Un equipo con tipo recibe las piezas de su tipo (V74). Si una máquina tiene algo que las demás de su tipo no (un
-- variador, un sensor), no había dónde ponerlo: en el conjunto no le llega a un equipo con tipo y en el tipo les saldría
-- a todas. Ahora un componente es de un tipo o de un solo equipo. El equipo sigue recibiendo los cambios de su tipo y
-- además conserva sus piezas propias, que se proyectan en sus conjuntos igual que las del tipo y salen en el celular,
-- la hoja de vida y el F18.
--
--   mant_tipo_equipo_componente  + equipo_id; tipo_equipo_id opcional: es de un tipo o de un equipo, nunca de los dos
--   mant_conjunto_elemento       + equipo_id: la fila la ve solo ese equipo
--
-- Nada cambia para los datos que ya existen: todos los componentes siguen siendo de su tipo.

ALTER TABLE mant_tipo_equipo_componente ALTER COLUMN tipo_equipo_id DROP NOT NULL;
ALTER TABLE mant_tipo_equipo_componente
    ADD COLUMN equipo_id BIGINT REFERENCES mant_equipo(id),
    ADD CONSTRAINT ck_mant_tipo_equipo_componente_duenio
        CHECK ((tipo_equipo_id IS NULL) <> (equipo_id IS NULL));
CREATE INDEX idx_mant_tipo_equipo_componente_equipo ON mant_tipo_equipo_componente (equipo_id)
    WHERE equipo_id IS NOT NULL;

ALTER TABLE mant_conjunto_elemento
    ADD COLUMN equipo_id BIGINT REFERENCES mant_equipo(id),
    DROP CONSTRAINT ck_mant_conjunto_elemento_tipo,
    ADD CONSTRAINT ck_mant_conjunto_elemento_duenio
        CHECK ((tipo_equipo_id IS NULL OR equipo_id IS NULL)
            AND (tipo_componente_id IS NOT NULL) = (tipo_equipo_id IS NOT NULL OR equipo_id IS NOT NULL));

-- La misma pieza en dos equipos («Variador» del Motor 1 y del Motor 2) son dos filas, cada una con sus repuestos.
DROP INDEX uq_mant_conjunto_elemento;
CREATE UNIQUE INDEX uq_mant_conjunto_elemento
    ON mant_conjunto_elemento (conjunto_id, elemento_id, COALESCE(tipo_equipo_id, 0), COALESCE(equipo_id, 0));
CREATE INDEX idx_mant_conjunto_elemento_equipo ON mant_conjunto_elemento (equipo_id) WHERE equipo_id IS NOT NULL;
