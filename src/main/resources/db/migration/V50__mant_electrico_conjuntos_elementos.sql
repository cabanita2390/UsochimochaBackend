-- Disciplina Eléctrico.
-- El formulario eléctrico pide, además de lo que ya registra Civil, el "tipo de conjunto
-- intervenido" y los "elementos inspeccionados o intervenidos", ambos
-- de selección múltiple, opcionales y con "Otros". "No aplica" = no marcar nada.
-- Las listas son genéricas por disciplina (igual para todas las estaciones) y se administran
-- desde Configuración, como las estaciones y las actividades.

-- --- Conjuntos (mismo patrón que mant_elemento) ---------------------------

CREATE TABLE mant_conjunto (
    id            BIGSERIAL    PRIMARY KEY,
    nombre        VARCHAR(200) NOT NULL,
    disciplina_id BIGINT       NOT NULL REFERENCES mant_disciplina(id),
    status        BOOLEAN      NOT NULL DEFAULT TRUE,
    CONSTRAINT mant_conjunto_nombre_disciplina_id_key UNIQUE (nombre, disciplina_id)
);
CREATE INDEX idx_mant_conjunto_disciplina_id ON mant_conjunto(disciplina_id);

-- --- Qué se intervino en cada visita (las tablas que V34 dejó pendientes) --

CREATE TABLE mant_ejecucion_conjunto (
    ejecucion_id BIGINT NOT NULL REFERENCES mant_ejecucion(id),
    conjunto_id  BIGINT NOT NULL REFERENCES mant_conjunto(id),
    PRIMARY KEY (ejecucion_id, conjunto_id)
);
CREATE INDEX idx_mant_ejecucion_conjunto_conjunto ON mant_ejecucion_conjunto(conjunto_id);

CREATE TABLE mant_ejecucion_elemento (
    ejecucion_id BIGINT NOT NULL REFERENCES mant_ejecucion(id),
    elemento_id  BIGINT NOT NULL REFERENCES mant_elemento(id),
    PRIMARY KEY (ejecucion_id, elemento_id)
);
CREATE INDEX idx_mant_ejecucion_elemento_elemento ON mant_ejecucion_elemento(elemento_id);

-- Texto de la opción "Otros" del formulario; NULL si no se usó.
ALTER TABLE mant_ejecucion ADD COLUMN conjunto_otro VARCHAR(200);
ALTER TABLE mant_ejecucion ADD COLUMN elemento_otro VARCHAR(200);

-- --- Sin catálogos iniciales ----------------------------------------------
-- Los conjuntos, elementos y actividades de Eléctrico se crean a mano desde Configuración en cada ambiente
-- (2026-12-24: los que sembraba esta migración confundían al armar una base desde cero). Esta versión nunca
-- llegó a producción.
