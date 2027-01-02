package com.app.usochicamochabackend.common.excel;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El F18 generado tiene la forma de la hoja de Surba del Excel de referencia
 * ({@code Documentos-estaciones/01-fuentes/HOJAS DE VIDA ESTACIONES.xlsx}, ficha «Bomba 1», B3:L76). Las celdas
 * combinadas esperadas se copiaron de ese archivo: si alguien cambia el formato, esta prueba dice qué dejó de cuadrar.
 */
class FormatoF18Test {

    /** Encabezado y datos de la ficha (filas 3 a 11 del original), tal cual están en Surba. */
    private static final List<String> ENCABEZADO_SURBA = List.of(
            "B3:C5", "D3:J5", "K3:L3", "K4:L4", "K5:L5",
            "B7:E7", "F7:G7", "H7:L7",
            "B8:D8", "E8:F8", "G8:H8", "I8:J8", "K8:L8",
            "B9:L9", "B10:L10", "B11:C11", "D11:J11", "K11:L11");

    /** Las columnas combinadas de cada tipo de renglón en Surba (letras de inicio y fin, alto en filas). */
    private static final List<String> COMPONENTE = List.of("B:C", "D:J", "K:L");
    private static final List<String> PREVENTIVO = List.of("B:F", "G:H", "I:L");
    private static final List<String> CABECERA_HISTORIAL = List.of("B:C", "D:G/2", "H:I/2", "J:J/2", "K:L/2");
    private static final List<String> HISTORIAL = List.of("D:G", "H:I", "K:L");
    private static final List<String> OBSERVACIONES = List.of("B:C", "D:I", "J:L");

    @Test
    void laFichaTieneLaFormaDeLaHojaDeSurba() throws Exception {
        try (XSSFWorkbook wb = generar()) {
            Sheet h = wb.getSheet("SURBA");
            // La primera ficha empieza en B3, como el original: el encabezado combina las mismas celdas.
            Set<String> combinadas = combinadas(h);
            for (String r : ENCABEZADO_SURBA) {
                assertTrue(combinadas.contains(r), "falta la combinación " + r + " del original");
            }
            assertEquals("SUBSISTEMA  1", texto(h, "B1"));
            assertTrue(combinadas.contains("B1:L1"));
            assertEquals("USOCHICAMOCHA\nSistema de Gestión de Calidad\nHOJA DE VIDA - MAQUINARIA", texto(h, "D3"));
            assertEquals("Código: F18-P01-M", texto(h, "K3"));
            assertEquals("Versión: 01", texto(h, "K4"));
            assertEquals("Fecha:18-02-2015", texto(h, "K5"));
            assertEquals("Nombre Máquina:  BOMBA 1", texto(h, "B7"));
            assertEquals("Código:", texto(h, "F7"));
            assertEquals("Cargo responsable:  Administrador de Unidad", texto(h, "H7"));
            assertEquals("Ubicación:  SURBA", texto(h, "B8"));
            assertTrue(texto(h, "B9").startsWith("Cuenta con manual:"));
            assertTrue(texto(h, "B9").contains("Ubicación del manual: copia magnetica (Mantenimiento)"), "el manual en una sola celda");
            assertEquals("COMPONENTES", texto(h, "B10"));

            // Cada sección con las mismas columnas combinadas que el original.
            int preventivo = filaDe(h, 1, "DESCRIPCIÓN DEL MANTENIMIENTO PREVENTIVO NECESARIO");
            int historial = filaDe(h, 1, "HISTORIAL DE MANTENIMIENTOS REALIZADOS");
            int observaciones = filaDe(h, 1, "Fecha");
            assertEquals(COMPONENTE, forma(h, 11, 1), "renglón de componente (fila 12 del original)");
            assertEquals(PREVENTIVO, forma(h, preventivo + 1, 1), "cabecera del preventivo");
            assertEquals(PREVENTIVO, forma(h, preventivo + 2, 1), "renglón del preventivo");
            assertEquals(CABECERA_HISTORIAL, forma(h, historial + 1, 1), "cabecera del historial");
            assertEquals("Inicio", texto(h, "B" + (historial + 2)));
            assertEquals("Termina", texto(h, "C" + (historial + 2)));
            assertEquals("Averia o daño encontrado", texto(h, "H" + (historial + 1)));
            assertEquals("Repuestos", texto(h, "J" + (historial + 1)));
            assertEquals("Nombre del responsable del mantenimiento", texto(h, "K" + (historial + 1)));
            assertEquals(HISTORIAL, forma(h, historial + 3, 1), "renglón del historial: inicio, termina y repuestos sin combinar");
            assertEquals(OBSERVACIONES, forma(h, observaciones, 1), "tabla de observaciones");
            assertEquals("Observaciones sobre el estado de la maquinaria o equipo", texto(h, "D" + observaciones));
            assertEquals("Nombre del responsable del mantenimiento", texto(h, "J" + observaciones));
            assertEquals(observaciones, historial + 3 + 3 + 2, "las observaciones van pegadas al historial, sin renglón de título");
            assertFalse(todo(h).contains("OBSERVACIONES SOBRE EL ESTADO"), "sin título de sección en observaciones");

            // La segunda línea, al lado (N–X) y con la misma forma.
            assertEquals("SUBSISTEMA  2", texto(h, "N1"));
            assertTrue(combinadas.contains("N1:X1"));
            for (String r : ENCABEZADO_SURBA) {
                assertTrue(combinadas.contains(correr(r, 12)), "la columna N–X repite " + r);
            }
            assertEquals("Nombre Máquina:  BOMBA 2", texto(h, "N7"));
            assertEquals(OBSERVACIONES.stream().map(x -> correrLetras(x, 12)).toList(), forma(h, filaDe(h, 13, "Fecha"), 13));

            // Cada tipo a la misma altura: el motor de la línea 2 empieza donde el de la línea 1, aunque su bomba sea más corta.
            int motor1 = filaDe(h, 1, "Nombre Máquina:  MOTOR ELÉCTRICO 1");
            int motor2 = filaDe(h, 13, "Nombre Máquina:  MOTOR ELÉCTRICO 2");
            assertEquals(motor1, motor2);
            assertNotEquals(filaDe(h, 1, "Fecha"), filaDe(h, 13, "Fecha"), "la bomba 1 tiene más historial que la 2");
        }
    }

    @Test
    void sinLineasSaleEnUnaSolaColumnaSinTitulo() throws Exception {
        try (LibroExcel libro = new LibroExcel("F18", "admin", Periodo.todo())) {
            FormatoF18.escribir(libro.hojaLibre("AYALAS", "F18"), List.of(),
                    List.of(new FormatoF18.Ubicada(0, 2, ficha("MOTOR 1", 0)), new FormatoF18.Ubicada(0, 3, ficha("TRANSFORMADOR", 0))));
            try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(libro.bytes()))) {
                Sheet h = wb.getSheet("AYALAS");
                assertEquals("", texto(h, "B1"));
                assertEquals("Nombre Máquina:  MOTOR 1", texto(h, "B7"));
                assertTrue(filaDe(h, 1, "Nombre Máquina:  TRANSFORMADOR") > 7, "una debajo de otra");
                assertEquals("", texto(h, "N7"));
            }
        }
    }

    private static XSSFWorkbook generar() throws Exception {
        try (LibroExcel libro = new LibroExcel("F18", "admin", Periodo.todo())) {
            FormatoF18.escribir(libro.hojaLibre("SURBA", "F18"), List.of("SUBSISTEMA  1", "SUBSISTEMA  2"), List.of(
                    new FormatoF18.Ubicada(0, 0, ficha("BOMBA 1", 3)),
                    new FormatoF18.Ubicada(1, 0, ficha("BOMBA 2", 0)),
                    new FormatoF18.Ubicada(0, 1, ficha("MOTOR ELÉCTRICO 1", 0)),
                    new FormatoF18.Ubicada(1, 1, ficha("MOTOR ELÉCTRICO 2", 1))));
            return new XSSFWorkbook(new ByteArrayInputStream(libro.bytes()));
        }
    }

    private static FormatoF18.Ficha ficha(String nombre, int visitas) {
        List<String[]> historial = new ArrayList<>();
        for (int i = 0; i < visitas; i++) {
            historial.add(new String[]{"01/0" + (i + 1) + "/2026", "01/0" + (i + 1) + "/2026", "Cambio de aceite", "", "Aceite R-68", "Andrés Vargas"});
        }
        return new FormatoF18.Ficha(nombre, null, "Administrador de Unidad", "SURBA", "HIDROMAC 380M3/H-1785 RPM", "150-450",
                "121663-17", "N.A", true, "copia magnetica (Mantenimiento)",
                List.<String[]>of(new String[]{"", "Caracol", "1"}),
                List.<String[]>of(new String[]{"Cambio de aceite", "Cada 3000 horas", "Hidráulico 68"}),
                historial, List.of());
    }

    // ---- Lectura del archivo ----

    private static Set<String> combinadas(Sheet h) {
        Set<String> r = new TreeSet<>();
        for (CellRangeAddress c : h.getMergedRegions()) {
            r.add(c.formatAsString());
        }
        return r;
    }

    /** Las combinaciones que empiezan en la fila [fila] (1 = la primera) desde la columna [desde] (1 = B), como «B:C» o «D:G/2». */
    private static List<String> forma(Sheet h, int fila, int desde) {
        List<CellRangeAddress> enFila = new ArrayList<>();
        for (CellRangeAddress c : h.getMergedRegions()) {
            if (c.getFirstRow() == fila - 1 && c.getFirstColumn() >= desde && c.getFirstColumn() < desde + 11) {
                enFila.add(c);
            }
        }
        enFila.sort((a, b) -> Integer.compare(a.getFirstColumn(), b.getFirstColumn()));
        // Una sola celda de dos filas (Repuestos J32:J33) también es una combinación.
        return enFila.stream().map(c -> CellReference.convertNumToColString(c.getFirstColumn()) + ":"
                + CellReference.convertNumToColString(c.getLastColumn())
                + (c.getLastRow() > c.getFirstRow() ? "/" + (c.getLastRow() - c.getFirstRow() + 1) : "")).toList();
    }

    /** Primera fila (1 = la primera) cuya celda en la columna [col] (1 = B) dice [texto]. */
    private static int filaDe(Sheet h, int col, String texto) {
        for (Row r : h) {
            Cell c = r.getCell(col);
            if (c != null && texto.equals(c.getStringCellValue())) {
                return r.getRowNum() + 1;
            }
        }
        throw new AssertionError("no está «" + texto + "»");
    }

    private static String texto(Sheet h, String celda) {
        CellReference ref = new CellReference(celda);
        Row r = h.getRow(ref.getRow());
        Cell c = r == null ? null : r.getCell(ref.getCol());
        return c == null ? "" : c.getStringCellValue();
    }

    private static String todo(Sheet h) {
        StringBuilder sb = new StringBuilder();
        h.forEach(r -> r.forEach(c -> sb.append(c.getStringCellValue()).append('\n')));
        return sb.toString();
    }

    /** «B3:C5» corrido [n] columnas: «N3:O5». */
    private static String correr(String rango, int n) {
        CellRangeAddress c = CellRangeAddress.valueOf(rango);
        return new CellRangeAddress(c.getFirstRow(), c.getLastRow(), c.getFirstColumn() + n, c.getLastColumn() + n).formatAsString();
    }

    /** «B:C» corrido [n] columnas: «N:O». */
    private static String correrLetras(String forma, int n) {
        String[] p = forma.split("[:/]");
        String alto = forma.contains("/") ? forma.substring(forma.indexOf('/')) : "";
        return CellReference.convertNumToColString(CellReference.convertColStringToIndex(p[0]) + n) + ":"
                + CellReference.convertNumToColString(CellReference.convertColStringToIndex(p[1]) + n) + alto;
    }
}
