-- «Sale en el F18» de cada componente de un tipo de equipo.
--
-- Un componente marcado en una disciplina se pregunta en la visita y además salía siempre en «Componentes» del F18. Para
-- las válvulas eso no sirve: lo que se pregunta es la válvula entera («Válvulas mariposa», D14, sin subcomponentes) y en
-- el papel van sus piezas (cuerpo, eje, anillo…). Con sale_en_f18 = FALSE el componente solo se pregunta en la visita.
--
-- Nada cambia para los datos que ya existen: todos siguen saliendo.
ALTER TABLE mant_tipo_equipo_componente
    ADD COLUMN sale_en_f18 BOOLEAN NOT NULL DEFAULT TRUE;
