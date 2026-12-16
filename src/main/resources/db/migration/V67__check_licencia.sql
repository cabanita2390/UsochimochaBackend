-- Auditoría H-14: el móvil envía el estado de la licencia en la inspección de vehículo y de moto, pero el
-- servidor no lo guardaba. La columna existe desde V1; IF NOT EXISTS por las bases creadas antes de Flyway.
ALTER TABLE insp_detalle_documentos ADD COLUMN IF NOT EXISTS check_licencia VARCHAR(20);
