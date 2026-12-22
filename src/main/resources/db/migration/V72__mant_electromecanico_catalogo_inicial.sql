-- Electromecánico arranca con sus conjuntos (2.ª ronda de QA de usuario nuevo, 2026-12-21): en una base nueva
-- no tenía ninguno y el celular no podía registrar la disciplina. Es el catálogo de
-- scripts/catalogo-electromecanico-conjuntos-elementos.sql (los 15 elementos del formulario, el par
-- motor-bomba con sus destinos, «Alineación láser» en su propio paso y sus medidas).
--
-- Solo se siembra si Electromecánico no tiene NINGÚN conjunto (ni activo ni dado de baja): donde ya se cargó a
-- mano (test, producción) no se toca nada. Los nombres de elemento que ya existan en la disciplina se reutilizan.

CREATE TEMP TABLE _v72_disc AS
SELECT d.id FROM mant_disciplina d
WHERE d.codigo = 'ELECTROMECANICO'
  AND NOT EXISTS (SELECT 1 FROM mant_conjunto c WHERE c.disciplina_id = d.id);

INSERT INTO mant_conjunto (nombre, disciplina_id, icono, es_par, varios_equipos, lleva_horas)
SELECT v.nombre, d.id, v.icono, v.es_par, v.varios, v.horas
FROM (VALUES
    ('Conjunto Motor-Bomba', 'BOMBA', TRUE, TRUE, TRUE),
    -- Una estación tiene varias válvulas (de control, anticipadoras…): el celular pregunta «¿Cuál?».
    ('Válvulas', 'VALVULA', FALSE, TRUE, FALSE)
) AS v(nombre, icono, es_par, varios, horas)
CROSS JOIN _v72_disc d;

CREATE TEMP TABLE _v72_lista (conjunto TEXT, elemento TEXT, destino TEXT, paso_propio BOOLEAN, orden INT);
INSERT INTO _v72_lista VALUES
    ('Conjunto Motor-Bomba', 'Motor eléctrico', 'MOTOR', FALSE, 1),
    ('Conjunto Motor-Bomba', 'Bomba', 'BOMBA', FALSE, 2),
    ('Conjunto Motor-Bomba', 'Acoplamiento', 'AMBOS', FALSE, 3),
    ('Conjunto Motor-Bomba', 'Rodamientos', 'AMBOS', FALSE, 4),
    ('Conjunto Motor-Bomba', 'Sello mecánico', 'BOMBA', FALSE, 5),
    ('Conjunto Motor-Bomba', 'Prensa estopa', 'BOMBA', FALSE, 6),
    ('Conjunto Motor-Bomba', 'Cordón plumbaginado', 'BOMBA', FALSE, 7),
    ('Conjunto Motor-Bomba', 'Eje', 'AMBOS', FALSE, 8),
    ('Conjunto Motor-Bomba', 'Sistema de lubricación', 'AMBOS', FALSE, 9),
    ('Conjunto Motor-Bomba', 'Base o estructura del equipo', 'AMBOS', FALSE, 10),
    ('Conjunto Motor-Bomba', 'Alineación láser', 'AMBOS', TRUE, 11),
    ('Válvulas', 'Válvulas de control', NULL, FALSE, 1),
    ('Válvulas', 'Válvulas anticipadoras', NULL, FALSE, 2),
    ('Válvulas', 'Válvulas de retención', NULL, FALSE, 3),
    ('Válvulas', 'Válvulas mariposa', NULL, FALSE, 4);

INSERT INTO mant_elemento (nombre, disciplina_id, provisional)
SELECT l.elemento, d.id, FALSE
FROM _v72_lista l CROSS JOIN _v72_disc d
WHERE NOT EXISTS (SELECT 1 FROM mant_elemento e
                  WHERE e.disciplina_id = d.id AND mant_clave_nombre(e.nombre) = mant_clave_nombre(l.elemento));

UPDATE mant_elemento e SET status = TRUE, provisional = FALSE
FROM _v72_lista l, _v72_disc d
WHERE e.disciplina_id = d.id AND mant_clave_nombre(e.nombre) = mant_clave_nombre(l.elemento)
  AND (NOT e.status OR e.provisional);

INSERT INTO mant_conjunto_elemento (conjunto_id, elemento_id, destino, paso_propio, orden)
SELECT c.id, e.id, l.destino, l.paso_propio, l.orden
FROM _v72_lista l
CROSS JOIN _v72_disc d
JOIN mant_conjunto c ON c.disciplina_id = d.id AND c.nombre = l.conjunto
JOIN mant_elemento e ON e.disciplina_id = d.id AND mant_clave_nombre(e.nombre) = mant_clave_nombre(l.elemento);

INSERT INTO mant_medida (conjunto_elemento_id, grupo, nombre, tipo, unidad, minimo, maximo, entero, opciones, orden)
SELECT ce.id, m.grupo, m.nombre, m.tipo, m.unidad, m.minimo, m.maximo, m.entero, m.opciones, m.orden
FROM (VALUES
    ('Alineación láser', 'Antes de alinear', 'Desalineación horizontal', 'NUMERO', 'mm', -10, 10, FALSE, NULL, 1),
    ('Alineación láser', 'Antes de alinear', 'Desalineación vertical', 'NUMERO', 'mm', -10, 10, FALSE, NULL, 2),
    ('Alineación láser', 'Después de alinear', 'Desalineación horizontal', 'NUMERO', 'mm', -10, 10, FALSE, NULL, 3),
    ('Alineación láser', 'Después de alinear', 'Desalineación vertical', 'NUMERO', 'mm', -10, 10, FALSE, NULL, 4),
    ('Alineación láser', NULL, 'Pata coja', 'SI_NO', NULL, NULL, NULL, FALSE, NULL, 5),
    ('Alineación láser', NULL, 'Resultado', 'OPCION', NULL, NULL, NULL, FALSE,
        'Dentro de tolerancia|Aceptable con observación|Fuera de tolerancia', 6),
    ('Cordón plumbaginado', NULL, 'Longitud total', 'NUMERO', 'cm', 0, 120, FALSE, NULL, 1),
    ('Cordón plumbaginado', NULL, 'Número de anillos', 'NUMERO', NULL, 1, 20, TRUE, NULL, 2),
    ('Prensa estopa', NULL, 'Prensa estopa instalada', 'OPCION', NULL, NULL, NULL, FALSE, 'Completa|Media|Ninguna', 1)
) AS m(elemento, grupo, nombre, tipo, unidad, minimo, maximo, entero, opciones, orden)
CROSS JOIN _v72_disc d
JOIN mant_conjunto c ON c.disciplina_id = d.id AND c.nombre = 'Conjunto Motor-Bomba'
JOIN mant_elemento e ON e.disciplina_id = d.id AND mant_clave_nombre(e.nombre) = mant_clave_nombre(m.elemento)
JOIN mant_conjunto_elemento ce ON ce.conjunto_id = c.id AND ce.elemento_id = e.id;

DROP TABLE _v72_lista;
DROP TABLE _v72_disc;
