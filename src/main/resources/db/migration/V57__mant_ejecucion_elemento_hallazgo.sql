-- Dónde está el problema de una visita con hallazgo (30/11/2026). Antes el hallazgo era de la visita
-- entera y la hoja de vida lo mostraba en TODOS los equipos que se tocaron; ahora el operario señala
-- en qué elementos encontró el problema y, si quiere, qué le encontró.
--   con_hallazgo     : este elemento (de este equipo) tiene el problema reportado.
--   hallazgo_detalle : lo que escribió el operario sobre ese problema (opcional).
-- Visitas anteriores: todo en FALSE; la hoja de vida sigue mostrando el hallazgo en todos sus equipos.
ALTER TABLE mant_ejecucion_elemento ADD COLUMN con_hallazgo BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE mant_ejecucion_elemento ADD COLUMN hallazgo_detalle VARCHAR(500);
