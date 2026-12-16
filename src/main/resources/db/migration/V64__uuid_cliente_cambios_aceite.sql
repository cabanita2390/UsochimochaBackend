-- Reintentos del móvil sin duplicar cambios de aceite (auditoría E2E 2026-12-16).
-- Igual que las inspecciones (V52): el móvil manda un UUID por cambio pendiente y, si la respuesta
-- se pierde y lo reenvía, el servidor responde con el registro ya guardado en vez de crear otro.
-- NULL en los registros viejos y en versiones del móvil o de la web que no lo envían.
ALTER TABLE oil_changes ADD COLUMN uuid_cliente VARCHAR(36);
CREATE UNIQUE INDEX ux_oil_changes_uuid_cliente ON oil_changes(uuid_cliente);

ALTER TABLE vehicle_oil_changes ADD COLUMN uuid_cliente VARCHAR(36);
CREATE UNIQUE INDEX ux_vehicle_oil_changes_uuid_cliente ON vehicle_oil_changes(uuid_cliente);
