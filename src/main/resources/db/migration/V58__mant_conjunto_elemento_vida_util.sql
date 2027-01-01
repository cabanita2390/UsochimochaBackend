-- Vida útil de «Se cambió completo» (01/12/2026). En el paso «Repuestos» el operario puede decir que
-- cambió el elemento entero en vez de una pieza; hasta ahora eso no tenía cada cuánto se cambia y la
-- hoja de vida lo mostraba «sin fecha». La vida útil va en el elemento dentro de su conjunto, igual que
-- en los repuestos: en meses o en horas, nunca las dos; las dos NULL = sin fecha.
-- Al guardarla desde Configuración se recalcula el próximo cambio de lo ya registrado como completo.
ALTER TABLE mant_conjunto_elemento
    ADD COLUMN vida_util_meses INTEGER CHECK (vida_util_meses IS NULL OR vida_util_meses > 0),
    ADD COLUMN vida_util_horas INTEGER CHECK (vida_util_horas IS NULL OR vida_util_horas > 0),
    ADD CONSTRAINT ck_mant_conjunto_elemento_vida CHECK (vida_util_meses IS NULL OR vida_util_horas IS NULL);
