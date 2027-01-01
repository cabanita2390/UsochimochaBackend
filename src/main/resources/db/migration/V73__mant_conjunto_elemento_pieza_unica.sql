-- Una sola pieza para el motor y la bomba (QA 2026-12-21): en un conjunto por par, un elemento compartido
-- (destino AMBOS o NULL) que físicamente es una sola pieza del par, como el acoplamiento. El celular no pregunta
-- «¿En cuál?» para sus repuestos: van a la parte en que se trabajó (al motor con «Los dos»). Rodamientos, ejes…
-- son una pieza en cada equipo y siguen preguntando.
ALTER TABLE mant_conjunto_elemento
    ADD COLUMN pieza_unica BOOLEAN NOT NULL DEFAULT FALSE;

-- El catálogo inicial de Electromecánico (V72) trae el acoplamiento: se marca en los conjuntos por par donde esté
-- compartido. Un administrador lo cambia en Configuración.
UPDATE mant_conjunto_elemento ce
SET pieza_unica = TRUE
FROM mant_conjunto c, mant_elemento e
WHERE c.id = ce.conjunto_id
  AND e.id = ce.elemento_id
  AND c.es_par = TRUE
  AND (ce.destino IS NULL OR ce.destino = 'AMBOS')
  AND mant_clave_nombre(e.nombre) = mant_clave_nombre('Acoplamiento');
