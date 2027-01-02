-- Electromecánico trabaja con equipos (motor, bomba, válvulas) y con repuestos (sello, rodamientos, cordón, aceite).
-- V59 encendió usa_criticos y V61 usa_estado, pero ninguna migración encendió usa_equipos ni usa_repuestos:
-- en una base nueva la disciplina quedaba sin «¿Cuál línea?», sin hoja de vida y sin el paso Repuestos, y la web
-- no tiene cómo prenderlos (revisión del 2026-12-21).
--
-- La captura en el móvil (captura_movil) sigue sin encenderse aquí: es un dato de cada ambiente y se prende con
-- scripts/electromecanico-encender-captura.sql cuando el catálogo y los celulares estén listos (V61).
UPDATE mant_disciplina SET usa_equipos = TRUE, usa_repuestos = TRUE WHERE codigo = 'ELECTROMECANICO';
