-- Configuración de conjuntos (página por conjunto): número de versión para avisar cuando otra persona
-- guardó cambios en el mismo conjunto mientras se editaba (si no, el último en guardar borra lo del otro).
-- Sube cada vez que se guardan sus datos, sus elementos o su estado.
ALTER TABLE mant_conjunto ADD COLUMN version INTEGER NOT NULL DEFAULT 0;
