-- Electromecánico queda listo para el celular desde que arranca el back, también en una base nueva (decisión del
-- 2026-12-21: «la idea es que sea automático»). Hasta ahora la captura se encendía a mano con
-- scripts/electromecanico-encender-captura.sql en cada ambiente (V61); V69 ya había encendido equipos y repuestos.
--
-- El script sigue sirviendo para lo que depende del catálogo de cada ambiente (rango del cordón plumbaginado);
-- su paso de encender la captura ya no hace nada nuevo.
UPDATE mant_disciplina SET captura_movil = TRUE WHERE codigo = 'ELECTROMECANICO';
