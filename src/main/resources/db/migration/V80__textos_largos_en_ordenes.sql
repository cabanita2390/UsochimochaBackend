-- =====================================================================================================
-- V80 — Los textos de las órdenes de flota ya no se limitan a 255 letras (2026-12-29)
-- =====================================================================================================
-- Un trabajo descrito en cuatro renglones, o una orden con varios repuestos (van unidos en un solo campo), no se podía
-- guardar. Pasar de VARCHAR a TEXT no reescribe la tabla ni cambia lo que ya está guardado.
ALTER TABLE orders      ALTER COLUMN description  TYPE TEXT;
ALTER TABLE results     ALTER COLUMN description  TYPE TEXT;
ALTER TABLE labor_force ALTER COLUMN contractor   TYPE TEXT,
                        ALTER COLUMN observations TYPE TEXT;
ALTER TABLE spare_parts ALTER COLUMN ref      TYPE TEXT,
                        ALTER COLUMN name     TYPE TEXT,
                        ALTER COLUMN quantity TYPE TEXT,
                        ALTER COLUMN supplier TYPE TEXT;
