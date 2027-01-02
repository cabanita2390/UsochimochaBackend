-- Borrado lógico en el catálogo (áreas, ubicaciones, tipos de vehículo): antes DELETE físico.
-- status = false es «eliminado» (no aparece en las listas); activo sigue siendo el interruptor
-- que el administrador prende y apaga desde la web.
ALTER TABLE cat_areas          ADD COLUMN IF NOT EXISTS status BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE cat_ubicaciones    ADD COLUMN IF NOT EXISTS status BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE cat_tipos_vehiculo ADD COLUMN IF NOT EXISTS status BOOLEAN NOT NULL DEFAULT TRUE;
