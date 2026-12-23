-- Electromecánico: formulario, hoja de vida y F18 (plan v2 del 2026-12-11, sección 5.1). Todo es opcional o tiene un
-- valor por defecto que deja a Civil y Eléctrico como estaban; un móvil viejo sigue enviando igual.
--   Par motor-bomba (D16, D24, D25)   mant_conjunto.es_par, mant_equipo.rol_par, mant_conjunto_elemento.destino
--   Paso aparte (P1, alineación)      mant_conjunto_elemento.paso_propio
--   Listas de repuestos (D19, D26)    mant_lista_repuestos, mant_conjunto_elemento.lista_repuestos_id, mant_repuesto.clave
--   Medidas con grupo (D27)           mant_medida.grupo, mant_ejecucion_medida.grupo
--   Estado por elemento (D18)         mant_disciplina.usa_estado, mant_ejecucion_elemento.estado
--   Crítico escrito (P2)              mant_ejecucion.critico_otro, critico_otro_visto
--   Actividad escrita en una OT (D22) mant_actividad.de_un_uso
--   Ficha F18 por tipo de máquina     mant_tipo_equipo (+ componentes y preventivo), mant_equipo.tipo_equipo_id, ubicacion_manual
-- La captura de Electromecánico en el móvil (mant_disciplina.captura_movil) NO se enciende aquí: es un dato de cada
-- ambiente y se prende cuando el móvil tenga los pasos nuevos (scripts/electromecanico-encender-captura.sql).

-- Clave de referencias (D26) ---------------------------------------------------------------------------
-- Como mant_clave_nombre (V53) y además sin espacios, guiones ni guiones bajos: «6311-ZZ» = «6311 zz» = «6311ZZ».
-- La barra y el punto cuentan: «4/0» no es «40». Igual a ClaveNombre.sinSeparadores en Java.
CREATE OR REPLACE FUNCTION mant_clave_referencia(texto TEXT) RETURNS TEXT
    LANGUAGE sql IMMUTABLE PARALLEL SAFE AS
$$ SELECT regexp_replace(mant_clave_nombre(texto), '[[:space:]_-]', '', 'g') $$;

-- Disciplina -------------------------------------------------------------------------------------------
-- «¿Reportar el estado de los elementos?» con Bueno / Regular / Malo por elemento marcado.
ALTER TABLE mant_disciplina ADD COLUMN usa_estado BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE mant_disciplina SET usa_estado = TRUE WHERE codigo = 'ELECTROMECANICO';

-- Par motor-bomba --------------------------------------------------------------------------------------
-- Un conjunto de par se marca por línea: el móvil elige la línea y el servidor reparte cada elemento al motor, a la
-- bomba o a los dos, según su destino.
ALTER TABLE mant_conjunto ADD COLUMN es_par BOOLEAN NOT NULL DEFAULT FALSE;
-- El papel del equipo en el par de su línea (mant_equipo.subsistema_id). NULL = no es parte de un par.
ALTER TABLE mant_equipo ADD COLUMN rol_par VARCHAR(10)
    CONSTRAINT ck_mant_equipo_rol_par CHECK (rol_par IN ('MOTOR', 'BOMBA'));

-- Elementos de un conjunto -------------------------------------------------------------------------------
ALTER TABLE mant_conjunto_elemento
    -- Solo en conjuntos de par: a qué equipo va el elemento. NULL = a los dos.
    ADD COLUMN destino VARCHAR(10) CONSTRAINT ck_mant_conjunto_elemento_destino CHECK (destino IN ('MOTOR', 'BOMBA', 'AMBOS')),
    -- El móvil lo pregunta en un paso propio («¿Se hizo alineación láser?») y no en «¿Qué se intervino?».
    ADD COLUMN paso_propio BOOLEAN NOT NULL DEFAULT FALSE;

-- Listas de repuestos (D19) ------------------------------------------------------------------------------
-- Una lista con nombre («Rodamientos») compartida por varios elementos («Rodamientos del motor», «de la bomba»):
-- una referencia escrita en uno sirve para todos. Sin lista, cada elemento tiene sus repuestos como hasta ahora.
CREATE TABLE mant_lista_repuestos (
    id            BIGSERIAL    PRIMARY KEY,
    disciplina_id BIGINT       NOT NULL REFERENCES mant_disciplina(id),
    nombre        VARCHAR(120) NOT NULL,
    status        BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en     TIMESTAMP    NOT NULL DEFAULT NOW()
);
CREATE UNIQUE INDEX uq_mant_lista_repuestos_nombre ON mant_lista_repuestos (disciplina_id, mant_clave_nombre(nombre))
    WHERE status;

ALTER TABLE mant_conjunto_elemento ADD COLUMN lista_repuestos_id BIGINT REFERENCES mant_lista_repuestos(id);
CREATE INDEX idx_mant_conjunto_elemento_lista ON mant_conjunto_elemento (lista_repuestos_id);

-- Un repuesto es de un elemento (como hasta ahora) o de una lista, nunca de los dos.
ALTER TABLE mant_repuesto ALTER COLUMN conjunto_elemento_id DROP NOT NULL;
ALTER TABLE mant_repuesto ADD COLUMN lista_id BIGINT REFERENCES mant_lista_repuestos(id);
ALTER TABLE mant_repuesto ADD CONSTRAINT ck_mant_repuesto_duenio
    CHECK ((conjunto_elemento_id IS NULL) <> (lista_id IS NULL));
CREATE INDEX idx_mant_repuesto_lista ON mant_repuesto (lista_id);

-- La clave (D26) reemplaza a LOWER(nombre) de V55: dos teléfonos que escriben «6311-ZZ» y «6311 zz» caen en el mismo.
ALTER TABLE mant_repuesto ADD COLUMN clave VARCHAR(200);
UPDATE mant_repuesto SET clave = mant_clave_referencia(nombre);
ALTER TABLE mant_repuesto ALTER COLUMN clave SET NOT NULL;
DROP INDEX IF EXISTS uq_mant_repuesto_nombre;
CREATE UNIQUE INDEX uq_mant_repuesto_lista_clave ON mant_repuesto (lista_id, clave) WHERE status AND lista_id IS NOT NULL;
-- Con la clave nueva dos repuestos vigentes de un elemento podrían ser ya el mismo («6311-ZZ» y «6311 ZZ»). Si los
-- hay, el índice no se crea y queda un aviso: se unen en Configuración y se crea a mano (como en V53).
DO $$
DECLARE
    repetidos INT;
BEGIN
    SELECT count(*) INTO repetidos FROM (
        SELECT 1 FROM mant_repuesto WHERE status AND conjunto_elemento_id IS NOT NULL
        GROUP BY conjunto_elemento_id, clave HAVING count(*) > 1) r;
    IF repetidos = 0 THEN
        CREATE UNIQUE INDEX uq_mant_repuesto_elemento_clave ON mant_repuesto (conjunto_elemento_id, clave)
            WHERE status AND conjunto_elemento_id IS NOT NULL;
    ELSE
        RAISE WARNING 'mant_repuesto: % referencias repetidas sin distinguir guiones ni espacios; no se crea uq_mant_repuesto_elemento_clave',
            repetidos;
    END IF;
END $$;

-- Medidas con grupo (D27) ------------------------------------------------------------------------------
-- «Antes de alinear», «Después de alinear». La visita lo copia como el nombre: se lee igual si lo renombran.
ALTER TABLE mant_medida ADD COLUMN grupo VARCHAR(60);
ALTER TABLE mant_ejecucion_medida ADD COLUMN grupo VARCHAR(60);
-- El mismo nombre puede repetirse en grupos distintos («Horizontal» antes y después de alinear).
DROP INDEX uq_mant_medida_nombre;
CREATE UNIQUE INDEX uq_mant_medida_nombre
    ON mant_medida (conjunto_elemento_id, LOWER(COALESCE(grupo, '')), LOWER(nombre)) WHERE status;

-- Estado de cada elemento marcado (D18) -----------------------------------------------------------------
ALTER TABLE mant_ejecucion_elemento ADD COLUMN estado VARCHAR(10)
    CONSTRAINT ck_mant_ejecucion_elemento_estado CHECK (estado IN ('BUENO', 'REGULAR', 'MALO'));

-- Crítico escrito (P2) -----------------------------------------------------------------------------------
-- «¿Otro componente crítico? Escribe cuál». Visto = el administrador ya lo revisó en «Por revisar».
ALTER TABLE mant_ejecucion
    ADD COLUMN critico_otro VARCHAR(200),
    ADD COLUMN critico_otro_visto BOOLEAN NOT NULL DEFAULT FALSE;
CREATE INDEX idx_mant_ejecucion_critico_por_revisar ON mant_ejecucion (id)
    WHERE critico_otro IS NOT NULL AND NOT critico_otro_visto;

-- Actividad escrita en una orden de trabajo (D22) --------------------------------------------------------
-- Se crea con la orden y solo vale para ella: nunca sale en el cronograma, el registro libre, el catálogo ni
-- Configuración. Dos órdenes pueden escribir lo mismo: cada una tiene la suya, así que los dos controles de nombres
-- repetidos (el exacto de V36 y el de la clave de V53) dejan de mirarlas.
ALTER TABLE mant_actividad ADD COLUMN de_un_uso BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE mant_actividad DROP CONSTRAINT IF EXISTS mant_actividad_nombre_disciplina_id_key;
CREATE UNIQUE INDEX uq_mant_actividad_nombre ON mant_actividad (nombre, disciplina_id) WHERE NOT de_un_uso;
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'uq_mant_actividad_clave_nombre') THEN
        DROP INDEX uq_mant_actividad_clave_nombre;
        CREATE UNIQUE INDEX uq_mant_actividad_clave_nombre ON mant_actividad (disciplina_id, mant_clave_nombre(nombre))
            WHERE NOT de_un_uso;
    END IF;
END $$;

-- Tipos de equipo (ficha F18) ----------------------------------------------------------------------------
-- La clase de máquina (Bomba estándar, Motor, Válvula de control…): sus componentes y su mantenimiento preventivo
-- salen igual en la ficha de cada equipo de ese tipo; se corrigen una vez y cambian en todas.
CREATE TABLE mant_tipo_equipo (
    id        BIGSERIAL    PRIMARY KEY,
    nombre    VARCHAR(120) NOT NULL,
    status    BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en TIMESTAMP    NOT NULL DEFAULT NOW()
);
CREATE UNIQUE INDEX uq_mant_tipo_equipo_nombre ON mant_tipo_equipo (mant_clave_nombre(nombre)) WHERE status;

CREATE TABLE mant_tipo_equipo_componente (
    id             BIGSERIAL    PRIMARY KEY,
    tipo_equipo_id BIGINT       NOT NULL REFERENCES mant_tipo_equipo(id),
    codigo         VARCHAR(40),
    descripcion    VARCHAR(300) NOT NULL,
    -- Texto, como en el papel («1», «2 juegos», «N/A»).
    cantidad       VARCHAR(40),
    orden          SMALLINT     NOT NULL DEFAULT 0,
    status         BOOLEAN      NOT NULL DEFAULT TRUE
);
CREATE INDEX idx_mant_tipo_equipo_componente_tipo ON mant_tipo_equipo_componente (tipo_equipo_id);

CREATE TABLE mant_tipo_equipo_preventivo (
    id             BIGSERIAL    PRIMARY KEY,
    tipo_equipo_id BIGINT       NOT NULL REFERENCES mant_tipo_equipo(id),
    actividad      VARCHAR(300) NOT NULL,
    -- Texto libre («Cada 6 meses»). NULL con repuesto: «Cada N horas» sale de la vida útil del repuesto, así la ficha
    -- y el próximo cambio nunca se contradicen (la alineación cada 300 h se configura en su repuesto, no aquí).
    periodicidad   VARCHAR(80),
    materiales     VARCHAR(300),
    repuesto_id    BIGINT       REFERENCES mant_repuesto(id),
    orden          SMALLINT     NOT NULL DEFAULT 0,
    status         BOOLEAN      NOT NULL DEFAULT TRUE
);
CREATE INDEX idx_mant_tipo_equipo_preventivo_tipo ON mant_tipo_equipo_preventivo (tipo_equipo_id);

-- NULL = sin tipo: componentes y preventivo salen vacíos en el F18, como en el papel.
ALTER TABLE mant_equipo
    ADD COLUMN tipo_equipo_id BIGINT REFERENCES mant_tipo_equipo(id),
    ADD COLUMN ubicacion_manual VARCHAR(200);
CREATE INDEX idx_mant_equipo_tipo ON mant_equipo (tipo_equipo_id);
