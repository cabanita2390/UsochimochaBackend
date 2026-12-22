-- Electromecánico, ajustes del 18/12/2026.
--
-- 1. El estado (Bueno / Regular / Malo) se pide para todos los elementos del conjunto, no solo para los
--    que se marcaron. Un elemento que solo se calificó queda en la visita con intervenido = FALSE: se ve
--    cómo está, pero no cuenta como trabajo hecho. Todo lo guardado hasta hoy sí se intervino.
ALTER TABLE mant_ejecucion_elemento ADD COLUMN intervenido BOOLEAN NOT NULL DEFAULT TRUE;

-- 2. Una línea de bombeo también lleva sus válvulas. Puede haber varias y no hacen parte del par
--    (no reciben marcas del motor-bomba ni las horas del motor).
ALTER TABLE mant_equipo DROP CONSTRAINT ck_mant_equipo_rol_par;
ALTER TABLE mant_equipo ADD CONSTRAINT ck_mant_equipo_rol_par CHECK (rol_par IN ('MOTOR', 'BOMBA', 'VALVULA'));
