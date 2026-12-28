-- El precio de un tanqueo en bomba ya es opcional en el formulario y en el servicio (el costo llega
-- después, en el informe mensual), pero esta regla de la V23 seguía rechazándolo:
-- «No se pudo guardar el registro por restricciones de datos».
ALTER TABLE refueling_records DROP CONSTRAINT IF EXISTS refueling_records_check1;
