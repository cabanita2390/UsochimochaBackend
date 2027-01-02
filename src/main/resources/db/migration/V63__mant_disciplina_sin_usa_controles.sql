-- =====================================================================================================
-- V63 — Se quita mant_disciplina.usa_controles (plan Electromecánico, tabla 5.1)
-- =====================================================================================================
-- Sin uso desde V59: los controles (alineación, sellos, rodamientos) son medidas de los elementos que se
-- definen en Configuración (mant_medida, D13), no un interruptor de la disciplina. Nadie lo leía: la web
-- no lo usa y el móvil lo lee como opcional (sin el campo queda en falso).
-- =====================================================================================================

ALTER TABLE mant_disciplina DROP COLUMN usa_controles;
