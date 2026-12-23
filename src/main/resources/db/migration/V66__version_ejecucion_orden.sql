-- Auditoría S-03: número de versión de la visita y de la orden de trabajo. La web (y el móvil al editar)
-- manda la versión que leyó; si otra persona guardó después, el servidor responde 409 en vez de pisar
-- sus cambios. Sube con cada edición (mismo patrón que mant_conjunto.version, V56).
ALTER TABLE mant_ejecucion ADD COLUMN version INTEGER NOT NULL DEFAULT 0;
ALTER TABLE mant_orden_trabajo ADD COLUMN version INTEGER NOT NULL DEFAULT 0;
