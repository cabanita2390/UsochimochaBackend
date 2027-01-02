-- =============================================================================
-- Inventario inicial de Eléctrico: los 55 motores de las 12 estaciones de bombeo
-- (con su ficha del Excel F18 «HOJAS DE VIDA ESTACIONES.xlsx») y un gabinete de
-- potencia por cada motor. Decisión 2 del plan de la hoja de vida
-- (Documentos-estaciones/02-planes-desarrollo/hoja-de-vida/inventario-electrico.md).
--
-- Los demás equipos (Transformador, Subestación, …) no se cargan: nacen con la
-- primera visita que marca su conjunto. Drenes y complementarias no tienen motores
-- en el Excel: sus motores los agrega el ADMIN en Configuración.
--
-- Qué hace:
--   1. Busca los conjuntos de motores y de gabinetes de potencia en Eléctrico y
--      los deja «Hay varios por estación» (los motores, además, con horómetro).
--   2. Crea «Motor eléctrico N» y «Gabinete de potencia N» en cada estación, con
--      origen SCRIPT. Los motores quedan en Eléctrico y en Electromecánico
--      (compartidos); los gabinetes, solo en Eléctrico.
--   3. Lo raro del Excel (series repetidas, modelo que no cuadra con la potencia)
--      queda en «Observaciones» de cada motor para revisar la placa en campo.
--
-- Se puede correr varias veces: un equipo que ya existe en la estación (mismo
-- nombre, sin importar mayúsculas) no se toca. Estaciones y conjuntos se buscan
-- sin mayúsculas, tildes ni espacios de más.
--
-- Requiere V55, V56 y V59 (cada equipo queda en mant_equipo_conjunto,
-- que es por donde se buscan). Correr ANTES de publicar el APK (el móvil pregunta «¿Cuál
-- motor?» solo si la estación tiene motores cargados).
--
-- Uso (prueba primero con ensayo=1: muestra lo que haría y no guarda nada):
--   docker exec -i usochicamocha-db psql -U postgres -d usochicamocha_local \
--     -v ensayo=1 < scripts/inventario-electrico-equipos.sql
--   docker exec -i usochicamocha-db psql -U postgres -d usochicamocha_local \
--     < scripts/inventario-electrico-equipos.sql
--
-- Variables opcionales (-v nombre=valor):
--   conjunto_motores   nombre del conjunto de motores        (por defecto «Motores»)
--   conjunto_gabinete  nombre del conjunto de gabinetes      (por defecto «Gabinete de potencia»)
--   saltar_faltantes=1 si falta alguna estación, carga las demás en vez de detenerse
--   ensayo=1           deshace todo al final (solo muestra el resultado)
-- =============================================================================

\set ON_ERROR_STOP on
\if :{?conjunto_motores}
\else
\set conjunto_motores 'Motores'
\endif
\if :{?conjunto_gabinete}
\else
\set conjunto_gabinete 'Gabinete de potencia'
\endif
\if :{?saltar_faltantes}
\else
\set saltar_faltantes 0
\endif
\if :{?ensayo}
\else
\set ensayo 0
\endif

BEGIN;

CREATE TEMP TABLE _param ON COMMIT DROP AS
SELECT :'conjunto_motores'::TEXT AS conjunto_motores,
       :'conjunto_gabinete'::TEXT AS conjunto_gabinete,
       (:'saltar_faltantes' = '1') AS saltar_faltantes;

-- Igual que en el sistema: sin mayúsculas, tildes ni espacios de más.
CREATE FUNCTION pg_temp.norm(t TEXT) RETURNS TEXT LANGUAGE SQL IMMUTABLE AS $f$
    SELECT LOWER(BTRIM(REGEXP_REPLACE(TRANSLATE(t, 'áéíóúüñÁÉÍÓÚÜÑ', 'aeiouunAEIOUUN'), '\s+', ' ', 'g')))
$f$;

-- Hoja del Excel → estación del sistema: SAN RAFA → San Rafael, PANTANO → Pantano de Vargas,
-- FUNTE SALINAS → Fuente Salinas, MONQUIRA → Monquira; el resto igual.
CREATE TEMP TABLE _motor (
    estacion TEXT, numero INT, marca TEXT, potencia TEXT, modelo TEXT, serie TEXT,
    anio INT, tiene_manual BOOLEAN, cargo TEXT, observaciones TEXT
) ON COMMIT DROP;

INSERT INTO _motor VALUES
    ('San Rafael', 1, 'WEG', '200HP-460V 242A-1785 RPM', NULL, 'QB24544', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('San Rafael', 2, 'WEG', '200HP-460V 242A-1785 RPM', NULL, '1000424834', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('San Rafael', 3, 'Siemens', '75 HP-460V 87A-1770 RPM', NULL, '161860', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('San Rafael', 4, 'WEG', '200HP-460V 235A-1785 RPM', NULL, '0B02958', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('San Rafael', 5, 'WEG', '125 HP-460V', NULL, 'QC64361', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('San Rafael', 6, 'WEG', '125 HP 1785 RPM', NULL, 'QC64363', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Tibasosa', 1, 'US', '200HP-460V 235A-1785 RPM', NULL, 'HO2136-Y12Y3530077M-3', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Tibasosa', 2, 'US', '200HP-460V 235A-1785 RPM', NULL, 'Y12Y3530078M-4', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Tibasosa', 3, 'US', '200HP-460V 235A-1785 RPM', NULL, 'Y12Y3530078M-1', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Tibasosa', 4, 'US', '200HP-460V 235A-1785 RPM', NULL, 'Y12Y3530078M-2', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Monquira', 1, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '760913', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Monquira', 2, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '760907', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Monquira', 3, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '811811', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Monquira', 4, 'Siemens', '75 HP-460V', NULL, '3403', NULL, TRUE, 'Administrador de Unidad', 'Serie 3403 repetida en el Excel de origen (Monquira 4, Ministerio 5, Duitama 5, Ayalas 6, Surba 5, Holanda 5): revisar la placa'),
    ('Ministerio', 1, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '760901', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Ministerio', 2, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '7271101', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Ministerio', 3, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '711503', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Ministerio', 4, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '711510', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Ministerio', 5, 'Siemens', '75 HP-460V', NULL, '3403', NULL, TRUE, 'Administrador de Unidad', 'Serie 3403 repetida en el Excel de origen (Monquira 4, Ministerio 5, Duitama 5, Ayalas 6, Surba 5, Holanda 5): revisar la placa'),
    ('Las Vueltas', 1, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '811806', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Las Vueltas', 2, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '760908', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Cuche', 1, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '711509', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Cuche', 2, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '760912', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Cuche', 3, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '711501', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Cuche', 4, 'Siemens', '75 HP-460V', NULL, '1603', NULL, TRUE, 'Administrador de Unidad', 'Serie 1603 repetida en el Excel de origen (Cuche 4, Pantano de Vargas 6): revisar la placa'),
    ('Duitama', 1, 'WEG', '200HP-460V 235A-1785 RPM', NULL, '1017902422', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Duitama', 2, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '811809', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Duitama', 3, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '000760902', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Duitama', 4, 'WEG', '200HP-460V 235A-1785 RPM', NULL, '1017902419', NULL, TRUE, 'Administrador de Unidad', 'En el Excel la potencia dice «200HP-460V 235A-1785 RPM» y el modelo «75 HP-460V»: no cuadran, revisar la placa'),
    ('Duitama', 5, 'Siemens', '75 HP-460V', NULL, '3403', NULL, TRUE, 'Administrador de Unidad', 'Serie 3403 repetida en el Excel de origen (Monquira 4, Ministerio 5, Duitama 5, Ayalas 6, Surba 5, Holanda 5): revisar la placa'),
    ('Ayalas', 1, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '711504', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Ayalas', 2, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '711506', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Ayalas', 3, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '811812', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Ayalas', 4, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '711512', NULL, TRUE, 'Administrador de Unidad', 'Serie 711512 repetida en el Excel de origen (Ayalas 4, Ayalas 5): revisar la placa'),
    ('Ayalas', 5, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '711512', NULL, TRUE, 'Administrador de Unidad', 'Serie 711512 repetida en el Excel de origen (Ayalas 4, Ayalas 5): revisar la placa'),
    ('Ayalas', 6, 'Siemens', '75 HP-460V', NULL, '3403', NULL, TRUE, 'Administrador de Unidad', 'Serie 3403 repetida en el Excel de origen (Monquira 4, Ministerio 5, Duitama 5, Ayalas 6, Surba 5, Holanda 5): revisar la placa'),
    ('Surba', 1, 'WEG', '200HP-460V 235A-1785 RPM', NULL, '1017902416', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Surba', 2, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '711508', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Surba', 3, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '811802', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Surba', 4, 'WEG', '200HP-460V 235A-1785 RPM', NULL, '1017902423', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Surba', 5, 'Siemens', '75 HP-460V', NULL, '3403', NULL, TRUE, 'Administrador de Unidad', 'Serie 3403 repetida en el Excel de origen (Monquira 4, Ministerio 5, Duitama 5, Ayalas 6, Surba 5, Holanda 5): revisar la placa'),
    ('Pantano de Vargas', 1, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '760903', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Pantano de Vargas', 2, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '811810', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Pantano de Vargas', 3, 'WEG', '200HP-460V 235A-1785 RPM', NULL, '1017902418', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Pantano de Vargas', 4, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '811804', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Pantano de Vargas', 5, 'WEG', '200HP-460V 235A-1785 RPM', NULL, '1017902417', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Pantano de Vargas', 6, 'Siemens', '75 HP-460V', NULL, '1603', NULL, TRUE, 'Administrador de Unidad', 'Serie 1603 repetida en el Excel de origen (Cuche 4, Pantano de Vargas 6): revisar la placa'),
    ('Holanda', 1, 'WEG', '200HP-460V 235A-1785 RPM', NULL, '1017902420', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Holanda', 2, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '711511', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Holanda', 3, 'Siemens', '200HP-460V 235A-1785 RPM', NULL, '760906', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Holanda', 4, 'WEG', '200HP-460V 235A-1785 RPM', NULL, '1015588093', NULL, TRUE, 'Administrador de Unidad', NULL),
    ('Holanda', 5, 'Siemens', '75 HP-460V', NULL, '3403', NULL, TRUE, 'Administrador de Unidad', 'Serie 3403 repetida en el Excel de origen (Monquira 4, Ministerio 5, Duitama 5, Ayalas 6, Surba 5, Holanda 5): revisar la placa'),
    ('Fuente Salinas', 1, 'WEG', '20 HP - 1760 RPM', NULL, '1016738858', NULL, TRUE, 'Administrador de Unidad', 'En el Excel la potencia dice «20 HP - 1760 RPM» y el modelo «235A-1785 RPM»: no cuadran, revisar la placa'),
    ('Fuente Salinas', 2, 'WEG', '20 HP - 1760 RPM', NULL, '1016738854', NULL, TRUE, 'Administrador de Unidad', 'En el Excel la potencia dice «20 HP - 1760 RPM» y el modelo «235A-1785 RPM»: no cuadran, revisar la placa'),
    ('Fuente Salinas', 3, 'WEG', '20 HP - 1760 RPM', NULL, '1005863678', NULL, TRUE, 'Administrador de Unidad', 'En el Excel la potencia dice «20 HP - 1760 RPM» y el modelo «235A-1785 RPM»: no cuadran, revisar la placa')
;

CREATE TEMP TABLE _resultado (estacion TEXT, equipo TEXT, que TEXT) ON COMMIT DROP;

DO $$
DECLARE
    p           RECORD;
    m           RECORD;
    d_elec      BIGINT;
    d_emec      BIGINT;
    c_mot       RECORD;
    c_gab       RECORD;
    est_id      BIGINT;
    eq_id       BIGINT;
    faltan      TEXT;
    nombre_eq   TEXT;
    existente   RECORD;
    n_mot       INT := 0;
    n_gab       INT := 0;
BEGIN
    SELECT * INTO p FROM _param;

    SELECT id INTO d_elec FROM mant_disciplina WHERE codigo = 'ELECTRICO';
    IF d_elec IS NULL THEN
        RAISE EXCEPTION 'No existe la disciplina ELECTRICO';
    END IF;
    SELECT id INTO d_emec FROM mant_disciplina WHERE codigo = 'ELECTROMECANICO';

    SELECT * INTO c_mot FROM mant_conjunto
     WHERE disciplina_id = d_elec AND status AND pg_temp.norm(nombre) = pg_temp.norm(p.conjunto_motores);
    SELECT * INTO c_gab FROM mant_conjunto
     WHERE disciplina_id = d_elec AND status AND pg_temp.norm(nombre) = pg_temp.norm(p.conjunto_gabinete);
    IF c_mot.id IS NULL OR c_gab.id IS NULL THEN
        RAISE EXCEPTION 'No encuentro el conjunto «%» en Eléctrico. Conjuntos activos: %. Créalo en Configuración o pásalo con -v conjunto_motores=… / -v conjunto_gabinete=…',
            CASE WHEN c_mot.id IS NULL THEN p.conjunto_motores ELSE p.conjunto_gabinete END,
            (SELECT STRING_AGG(nombre, ', ' ORDER BY nombre) FROM mant_conjunto WHERE disciplina_id = d_elec AND status);
    END IF;

    SELECT STRING_AGG(DISTINCT x.estacion, ', ') INTO faltan FROM _motor x
     WHERE NOT EXISTS (SELECT 1 FROM mant_estacion e WHERE e.status AND pg_temp.norm(e.nombre) = pg_temp.norm(x.estacion));
    IF faltan IS NOT NULL THEN
        IF p.saltar_faltantes THEN
            RAISE NOTICE 'Estaciones que no están (o están inactivas) y se saltan: %', faltan;
        ELSE
            RAISE EXCEPTION 'Faltan estaciones (o están inactivas): %. Créalas en Configuración, o corre con -v saltar_faltantes=1 para cargar las demás.', faltan;
        END IF;
    END IF;

    -- Varios por estación; los motores con horómetro. La versión sube para que una pantalla
    -- abierta en Configuración no pise este cambio (V56).
    UPDATE mant_conjunto SET varios_equipos = TRUE, lleva_horas = TRUE, version = version + 1
     WHERE id = c_mot.id AND NOT (varios_equipos AND lleva_horas);
    UPDATE mant_conjunto SET varios_equipos = TRUE, version = version + 1
     WHERE id = c_gab.id AND NOT varios_equipos;

    FOR m IN SELECT * FROM _motor ORDER BY estacion, numero LOOP
        SELECT e.id INTO est_id FROM mant_estacion e
         WHERE e.status AND pg_temp.norm(e.nombre) = pg_temp.norm(m.estacion);
        CONTINUE WHEN est_id IS NULL;

        -- Motor
        nombre_eq := 'Motor eléctrico ' || m.numero;
        SELECT q.id, q.conjunto_id INTO existente FROM mant_equipo q
         WHERE q.estacion_id = est_id AND q.status AND LOWER(q.nombre) = LOWER(nombre_eq);
        IF existente.id IS NOT NULL THEN
            INSERT INTO _resultado VALUES (m.estacion, nombre_eq,
                CASE WHEN existente.conjunto_id = c_mot.id THEN 'ya estaba' ELSE 'NO SE CARGÓ: ya hay un equipo con ese nombre en otro conjunto' END);
        ELSE
            INSERT INTO mant_equipo (estacion_id, conjunto_id, nombre, origen, marca, modelo, potencia, serie,
                                     anio_adquisicion, tiene_manual, cargo_responsable, observaciones, orden)
            VALUES (est_id, c_mot.id, nombre_eq, 'SCRIPT', m.marca, m.modelo, m.potencia, m.serie,
                    m.anio, m.tiene_manual, m.cargo, m.observaciones, m.numero)
            RETURNING id INTO eq_id;
            INSERT INTO mant_equipo_conjunto (equipo_id, conjunto_id) VALUES (eq_id, c_mot.id);
            INSERT INTO mant_equipo_disciplina (equipo_id, disciplina_id) VALUES (eq_id, d_elec);
            IF d_emec IS NOT NULL THEN
                INSERT INTO mant_equipo_disciplina (equipo_id, disciplina_id) VALUES (eq_id, d_emec);
            END IF;
            n_mot := n_mot + 1;
            INSERT INTO _resultado VALUES (m.estacion, nombre_eq,
                CASE WHEN m.observaciones IS NULL THEN 'creado' ELSE 'creado · revisar placa' END);
        END IF;

        -- Gabinete de potencia del motor
        nombre_eq := 'Gabinete de potencia ' || m.numero;
        SELECT q.id, q.conjunto_id INTO existente FROM mant_equipo q
         WHERE q.estacion_id = est_id AND q.status AND LOWER(q.nombre) = LOWER(nombre_eq);
        IF existente.id IS NOT NULL THEN
            INSERT INTO _resultado VALUES (m.estacion, nombre_eq,
                CASE WHEN existente.conjunto_id = c_gab.id THEN 'ya estaba' ELSE 'NO SE CARGÓ: ya hay un equipo con ese nombre en otro conjunto' END);
        ELSE
            INSERT INTO mant_equipo (estacion_id, conjunto_id, nombre, origen, observaciones, orden)
            VALUES (est_id, c_gab.id, nombre_eq, 'SCRIPT', 'Gabinete del Motor eléctrico ' || m.numero, m.numero)
            RETURNING id INTO eq_id;
            INSERT INTO mant_equipo_conjunto (equipo_id, conjunto_id) VALUES (eq_id, c_gab.id);
            INSERT INTO mant_equipo_disciplina (equipo_id, disciplina_id) VALUES (eq_id, d_elec);
            n_gab := n_gab + 1;
            INSERT INTO _resultado VALUES (m.estacion, nombre_eq, 'creado');
        END IF;
    END LOOP;

    -- Equipos que ya había en esos conjuntos con otro nombre: pueden ser los mismos motores
    -- cargados a mano. Se avisan para que el ADMIN dé de baja los repetidos.
    INSERT INTO _resultado
    SELECT e.nombre, q.nombre, 'YA EXISTÍA con otro nombre: revisar si es un repetido'
      FROM mant_equipo q JOIN mant_estacion e ON e.id = q.estacion_id
     WHERE q.status AND q.conjunto_id IN (c_mot.id, c_gab.id) AND q.origen <> 'SCRIPT';

    IF n_mot + n_gab > 0 THEN
        INSERT INTO actions_auditory (details, perfomer_id)
        VALUES (LEFT('Script de inventario eléctrico: ' || n_mot || ' motores y ' || n_gab
                     || ' gabinetes de potencia cargados el ' || NOW()::TIMESTAMP(0), 255), NULL);
    END IF;
    RAISE NOTICE 'Motores creados: % · Gabinetes creados: %', n_mot, n_gab;
END $$;

\echo
\echo '== Resumen por estación'
SELECT estacion AS "Estación",
       COUNT(*) FILTER (WHERE que LIKE 'creado%') AS "Creados",
       COUNT(*) FILTER (WHERE que = 'ya estaba') AS "Ya estaban",
       COUNT(*) FILTER (WHERE que LIKE 'creado · revisar%') AS "Motores a revisar"
  FROM _resultado GROUP BY estacion ORDER BY estacion;

\echo '== Para revisar'
SELECT estacion AS "Estación", equipo AS "Equipo", que AS "Qué pasa"
  FROM _resultado WHERE que NOT IN ('creado', 'ya estaba') ORDER BY estacion, equipo;

\if :ensayo
\echo '== ENSAYO: no se guardó nada (ROLLBACK)'
ROLLBACK;
\else
COMMIT;
\endif
