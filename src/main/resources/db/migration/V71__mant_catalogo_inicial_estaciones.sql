-- Una base nueva queda lista para registrar visitas de Eléctrico y Electromecánico (prueba de QA de
-- usuario nuevo, 2026-12-21): sin esto Electromecánico no tenía actividades (no se podía programar ni
-- salía en el cronograma) y los 8 conjuntos de Eléctrico que crea V50 llegaban sin elementos (el
-- técnico solo podía usar «Otro»).
--
-- Nada de esto pisa lo cargado a mano en test o producción:
--   * una actividad solo se agrega si su disciplina no tiene otra con el mismo nombre (sin tildes ni
--     mayúsculas, mant_clave_nombre);
--   * los elementos solo entran en un conjunto que nunca tuvo un elemento confirmado, ni activo ni dado de
--     baja (los «Por revisar» que escribió un operario no cuentan); uno que ya tenga su lista, o al que el
--     administrador le quitó todo, no se toca;
--   * nada dado de baja a mano se reactiva: ni un elemento del conjunto, ni un «Por revisar» descartado, ni un
--     nombre de elemento quitado (ese elemento simplemente no entra);
--   * los nombres de elemento se reutilizan si ya existen en la disciplina.
-- La lista es la del jefe de conservación (scripts/catalogo-electrico-conjuntos-elementos.sql,
-- 2026-11-23), limitada a los conjuntos que crea V50.

-- 1. Actividades de Electromecánico (V50 solo sembró las 4 de Eléctrico).
INSERT INTO mant_actividad (nombre, nombre_corto, disciplina_id, captura_movil_habilitada)
SELECT v.nombre, v.corto, d.id, TRUE
FROM (VALUES
    ('Inspección equipos electromecánicos de estaciones', 'Insp. electromecánica'),
    ('Ejecución de hallazgos inspección electromecánica', 'Hallazgos electromec.'),
    ('Mantenimiento válvulas control bomba y anticipadoras', 'Válvulas')
) AS v(nombre, corto)
CROSS JOIN mant_disciplina d
WHERE d.codigo = 'ELECTROMECANICO'
  AND NOT EXISTS (SELECT 1 FROM mant_actividad a
                  WHERE a.disciplina_id = d.id AND NOT a.de_un_uso
                    AND mant_clave_nombre(a.nombre) = mant_clave_nombre(v.nombre));

-- 2. Elementos de los conjuntos de Eléctrico.
CREATE TEMP TABLE _v71_lista (conjunto TEXT, elemento TEXT, pide_detalle BOOLEAN, orden INT);
INSERT INTO _v71_lista VALUES
    ('Gabinetes de control', 'PLC', FALSE, 1),
    ('Gabinetes de control', 'Breaker', FALSE, 2),
    ('Gabinetes de control', 'Fusibles', FALSE, 3),
    ('Gabinetes de control', 'Relés', FALSE, 4),
    ('Gabinetes de control', 'Módulos', FALSE, 5),
    ('Gabinetes de control', 'Iluminación', FALSE, 6),
    ('Gabinetes de control', 'Ventilación', FALSE, 7),
    ('Gabinetes de control', 'Temporizadores', FALSE, 8),
    ('Gabinetes de control', 'Cableado y conexiones', FALSE, 9),
    ('Gabinetes de control', 'Pantalla de maniobra', FALSE, 10),
    ('Gabinetes de control', 'Sensores e instrumentación', FALSE, 11),
    ('Generador VAR', 'Totalizador (breaker)', FALSE, 1),
    ('Generador VAR', 'Módulos', FALSE, 2),
    ('Generador VAR', 'Pararrayos o DPS', FALSE, 3),
    ('Iluminación', 'Iluminación general (cuarto de bombas, cuarto eléctrico y exterior)', FALSE, 1),
    ('Motores', 'Borneras de potencia', FALSE, 1),
    ('Motores', 'Borneras de control', FALSE, 2),
    ('Motores', 'Cableado y conexiones', FALSE, 3),
    ('Motores', 'Sistema de refrigeración (ventaviola)', FALSE, 4),
    ('Motores', 'Sistema de puesta a tierra', FALSE, 5),
    ('Postes', 'Templetes', FALSE, 1),
    ('Postes', 'Aisladores', FALSE, 2),
    ('Postes', 'Etiquetas de seguridad (señalización)', FALSE, 3),
    ('Red de media tensión', 'Cuchillas desconectadoras (seccionadores y reconectadores)', FALSE, 1),
    ('Red de media tensión', 'Aisladores', FALSE, 2),
    ('Red de media tensión', 'Crucetas y herrajes', FALSE, 3),
    ('Red de media tensión', 'Pararrayos o DPS', FALSE, 4),
    ('Red de media tensión', 'Seguridad y puesta a tierra', FALSE, 5),
    ('Red de media tensión', 'Transformador', FALSE, 6),
    ('Red de media tensión', 'Fusibles o cañuelas', FALSE, 7),
    ('Red de media tensión', 'Cableado en aluminio', FALSE, 8),
    ('Red de media tensión', 'Etiquetas de seguridad (señalización)', FALSE, 9),
    ('Subestación', 'Cableado y conexiones', FALSE, 1),
    ('Subestación', 'Transformador de potencia', FALSE, 2),
    ('Subestación', 'Interruptor de potencia', FALSE, 3),
    ('Subestación', 'Cuchillas desconectadoras (seccionadores y reconectadores)', FALSE, 4),
    ('Subestación', 'Pararrayos o DPS', FALSE, 5),
    ('Subestación', 'Fusibles o cañuelas', FALSE, 6),
    ('Subestación', 'Crucetas y herrajes', FALSE, 7),
    ('Subestación', 'Interruptor de baja tensión', FALSE, 8),
    ('Subestación', 'Medidor de energía', FALSE, 9),
    ('Subestación', 'Etiquetas de seguridad (señalización)', FALSE, 10),
    ('Subestación', 'Orden y aseo', FALSE, 11),
    ('Transformador', 'Borneras o conectores', FALSE, 1),
    ('Transformador', 'Nivel de aceite', FALSE, 2),
    ('Transformador', 'Estado del tarro de sílica', FALSE, 3),
    ('Transformador', 'Aisladores', FALSE, 4),
    ('Transformador', 'Sistema de refrigeración', FALSE, 5),
    ('Transformador', 'Sistema de puesta a tierra', FALSE, 6),
    ('Transformador', 'Aisladores cerámicos', FALSE, 7),
    ('Transformador', 'Estado físico', TRUE, 8);

-- Los conjuntos que reciben la lista: activos, de Eléctrico y que nunca tuvieron un elemento confirmado (uno dado
-- de baja también cuenta: el administrador lo quitó y no debe volver).
CREATE TEMP TABLE _v71_conjunto AS
SELECT c.id, c.nombre
FROM mant_conjunto c JOIN mant_disciplina d ON d.id = c.disciplina_id
WHERE d.codigo = 'ELECTRICO' AND c.status
  AND NOT EXISTS (SELECT 1 FROM mant_conjunto_elemento ce
                  WHERE ce.conjunto_id = c.id AND NOT ce.provisional);

-- Nombres de elemento que faltan en Eléctrico (solo los que va a usar algún conjunto vacío).
INSERT INTO mant_elemento (nombre, disciplina_id, provisional)
SELECT DISTINCT ON (mant_clave_nombre(l.elemento)) l.elemento, d.id, FALSE
FROM _v71_lista l
JOIN _v71_conjunto c ON mant_clave_nombre(c.nombre) = mant_clave_nombre(l.conjunto)
CROSS JOIN mant_disciplina d
WHERE d.codigo = 'ELECTRICO'
  AND NOT EXISTS (SELECT 1 FROM mant_elemento e
                  WHERE e.disciplina_id = d.id AND mant_clave_nombre(e.nombre) = mant_clave_nombre(l.elemento));

-- Cada conjunto vacío con sus elementos. Un «Por revisar» activo con el mismo nombre queda confirmado; uno que el
-- administrador descartó (dado de baja) se queda así. Un nombre de elemento dado de baja no entra.
INSERT INTO mant_conjunto_elemento (conjunto_id, elemento_id, pide_detalle, orden)
SELECT c.id, e.id, l.pide_detalle, l.orden
FROM _v71_lista l
JOIN _v71_conjunto c ON mant_clave_nombre(c.nombre) = mant_clave_nombre(l.conjunto)
JOIN mant_disciplina d ON d.codigo = 'ELECTRICO'
JOIN mant_elemento e ON e.disciplina_id = d.id AND mant_clave_nombre(e.nombre) = mant_clave_nombre(l.elemento)
                    AND e.status
ON CONFLICT (conjunto_id, elemento_id)
    DO UPDATE SET pide_detalle = EXCLUDED.pide_detalle, orden = EXCLUDED.orden, provisional = FALSE
    WHERE mant_conjunto_elemento.status;

-- Los «Por revisar» que ya tenía el conjunto quedan después de la lista.
UPDATE mant_conjunto_elemento ce SET orden = 100 + ce.orden
FROM _v71_conjunto c
WHERE ce.conjunto_id = c.id AND ce.provisional;

UPDATE mant_elemento e SET provisional = FALSE
FROM mant_disciplina d
WHERE e.disciplina_id = d.id AND d.codigo = 'ELECTRICO' AND e.provisional AND e.status
  AND EXISTS (SELECT 1 FROM mant_conjunto_elemento ce JOIN _v71_conjunto c ON c.id = ce.conjunto_id
              WHERE ce.elemento_id = e.id AND ce.status AND NOT ce.provisional);

-- 3. Una estación tiene un motor por línea: «Motores» es de varios por estación (así el celular pregunta
-- «¿Cuál?» en vez de crear un equipo «Motores» que no es ninguno).
UPDATE mant_conjunto c SET varios_equipos = TRUE
FROM mant_disciplina d
WHERE c.disciplina_id = d.id AND d.codigo = 'ELECTRICO' AND mant_clave_nombre(c.nombre) = 'motores'
  AND NOT c.varios_equipos;

DROP TABLE _v71_conjunto;
DROP TABLE _v71_lista;
