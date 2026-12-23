package com.app.usochicamochabackend.common.excel;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.ClientAnchor;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Hoja de vida en el formato del Sistema de Gestión de Calidad (F18-P01-M), con la forma del Excel de
 * referencia {@code Documentos-estaciones/01-fuentes/HOJAS DE VIDA ESTACIONES.xlsx} (medida sobre la hoja de
 * Surba, plan Electromecánico 5.5):
 * <ul>
 *   <li>Una columna por subsistema (línea de bombeo), una al lado de la otra: B–L, N–X, Z–AJ… con
 *       «SUBSISTEMA  1» combinado arriba. Sin líneas, una sola columna y sin título.</li>
 *   <li>En cada columna las fichas por franja (Bomba → Motor → Válvula de control → Mariposas → lo demás), y
 *       cada franja a la misma altura en todas las columnas: toma el alto de la ficha más larga.</li>
 *   <li>Cada ficha con las celdas combinadas del original: logo B:C, título D:J, código K:L; Nombre B:E, Código
 *       F:G, Cargo H:L; Ubicación, Marca, Modelo, Serie y Año en la fila 8; el manual en una sola celda;
 *       Componentes, Preventivo, Historial y la tabla de observaciones (sin renglón de título).</li>
 * </ul>
 * Para imprimir: un salto de página al final de cada franja y de cada columna (una ficha por hoja).
 *
 * <p>No sabe de dónde salen los datos: recibe {@link Ficha}s ya armadas y dónde va cada una.
 */
public final class FormatoF18 {

    /** Código, versión y fecha del formato, como el Excel de referencia (pendiente que Calidad confirme que siguen vigentes). */
    public static final String CODIGO = "F18-P01-M";
    public static final String VERSION = "01";
    public static final String FECHA = "18-02-2015";

    static final String LOGO = "excel/logo-usochicamocha.jpeg";
    static final String TITULO = "USOCHICAMOCHA\nSistema de Gestión de Calidad\nHOJA DE VIDA - MAQUINARIA";
    /** Columna B (la A queda de margen). */
    private static final int C0 = 1;
    private static final int COLUMNAS = 11;
    /** Columnas de una ficha más la de separación (B–L y M). */
    static final int PASO_COLUMNA = COLUMNAS + 1;
    /** Fila de la primera ficha (la 3 del original): arriba van «SUBSISTEMA  1» y una vacía. */
    static final int FILA_INICIO = 2;
    /** Anchos de B a L en caracteres, los del original (hoja de Surba). */
    private static final double[] ANCHOS = {10.14, 9.86, 13, 14.29, 13, 13, 13, 13, 13.14, 11.43, 13};
    private static final double ANCHO_SEPARACION = 2.57;
    private static final int FILAS_VACIAS = 2;
    private static final float ALTO_LINEA = 13.5f;

    /** Una ficha F18. Los textos null salen vacíos. */
    public record Ficha(
            String nombreMaquina,
            String codigo,
            String cargoResponsable,
            String ubicacion,
            String marca,
            String modelo,
            String serie,
            String anioAdquisicion,
            /** null = no se sabe: no se marca ninguna casilla. */
            Boolean tieneManual,
            /** Dónde está el manual; null = en blanco. */
            String ubicacionManual,
            /** Código, descripción, cantidad. */
            List<String[]> componentes,
            /** Actividad, periodicidad, materiales. */
            List<String[]> preventivo,
            /** Inicio, termina, descripción, avería o daño, repuestos, responsable. */
            List<String[]> historial,
            /** Fecha, observación, responsable. */
            List<String[]> observaciones) {
    }

    /**
     * Dónde va una ficha: [columna] (0 = la primera, B–L) y [franja] (el tipo de equipo; las fichas de la misma franja
     * empiezan a la misma altura en todas las columnas). Dos fichas de la misma columna y franja van una debajo de otra.
     */
    public record Ubicada(int columna, int franja, Ficha ficha) {
    }

    private enum Estilo { COLUMNA, TITULO, SGC, NOMBRE, TEXTO, CENTRO, SECCION, CABECERA, VACIO }

    /** Un bloque de celdas (fila y columna relativas a la ficha; columna 0 = B). */
    record Pieza(int fila, int col, int filas, int cols, String texto, Estilo estilo) {
    }

    private FormatoF18() {
    }

    /**
     * Escribe las fichas y cierra la hoja. [titulos]: el de cada columna («SUBSISTEMA  1»); null o vacío = sin
     * título. Devuelve cuántas fichas escribió.
     */
    public static int escribir(LibroExcel.HojaLibre hoja, List<String> titulos, List<Ubicada> fichas) throws IOException {
        SXSSFSheet s = hoja.hoja();
        SXSSFWorkbook libro = hoja.libro();
        Estilos estilos = new Estilos(libro);
        int logo = logo(libro);
        int columnas = Math.max(1, Math.max(titulos.size(), fichas.stream().mapToInt(u -> u.columna() + 1).max().orElse(1)));

        s.setColumnWidth(0, 2 * 256);
        for (int k = 0; k < columnas; k++) {
            int base = C0 + k * PASO_COLUMNA;
            for (int c = 0; c < COLUMNAS; c++) {
                s.setColumnWidth(base + c, (int) (ANCHOS[c] * 256));
            }
            if (k < columnas - 1) {
                s.setColumnWidth(base + COLUMNAS, (int) (ANCHO_SEPARACION * 256));
                s.setColumnBreak(base + COLUMNAS - 1);
            }
        }
        s.setDisplayGridlines(false);
        s.setPrintGridlines(false);

        // Toda la hoja en memoria y después fila por fila: SXSSF solo escribe hacia abajo.
        Map<Integer, Map<Integer, Object[]>> grilla = new TreeMap<>();
        Map<Integer, Float> altos = new HashMap<>();
        List<int[]> logos = new ArrayList<>();
        for (int k = 0; k < titulos.size(); k++) {
            String t = titulos.get(k);
            if (t != null && !t.isBlank()) {
                poner(s, grilla, altos, 0, C0 + k * PASO_COLUMNA, new Pieza(0, 0, 1, COLUMNAS, t, Estilo.COLUMNA));
            }
        }
        Map<Integer, Map<Integer, List<Ficha>>> porFranja = new TreeMap<>();
        for (Ubicada u : fichas) {
            porFranja.computeIfAbsent(u.franja(), x -> new TreeMap<>())
                    .computeIfAbsent(u.columna(), x -> new ArrayList<>()).add(u.ficha());
        }
        int fila = FILA_INICIO;
        for (Map<Integer, List<Ficha>> franja : porFranja.values()) {
            int alto = 0;
            for (Map.Entry<Integer, List<Ficha>> col : franja.entrySet()) {
                int base = C0 + col.getKey() * PASO_COLUMNA;
                int r = fila;
                for (Ficha f : col.getValue()) {
                    List<Pieza> piezas = piezas(f);
                    for (Pieza p : piezas) {
                        poner(s, grilla, altos, r, base, p);
                    }
                    logos.add(new int[]{r, base});
                    r += altoDe(piezas);
                }
                alto = Math.max(alto, r - fila);
            }
            fila += alto;
            s.setRowBreak(fila - 1);
        }
        for (Map.Entry<Integer, Map<Integer, Object[]>> f : grilla.entrySet()) {
            Row row = s.createRow(f.getKey());
            row.setHeightInPoints(altos.getOrDefault(f.getKey(), 16f));
            for (Map.Entry<Integer, Object[]> e : f.getValue().entrySet()) {
                Object[] v = e.getValue();
                Cell cell = row.createCell(e.getKey());
                cell.setCellStyle(estilos.de((Estilo) v[1], (int) v[2]));
                if (v[0] != null) {
                    cell.setCellValue((String) v[0]);
                }
            }
        }
        if (logo >= 0) {
            var dibujo = s.createDrawingPatriarch();
            for (int[] l : logos) {
                ClientAnchor ancla = libro.getCreationHelper().createClientAnchor();
                ancla.setCol1(l[1]);
                ancla.setRow1(l[0]);
                ancla.setCol2(l[1] + 2);
                ancla.setRow2(l[0] + 3);
                ancla.setDx1(60_000);
                ancla.setDy1(40_000);
                ancla.setAnchorType(ClientAnchor.AnchorType.MOVE_AND_RESIZE);
                dibujo.createPicture(ancla, logo);
            }
        }
        // Una ficha por hoja al imprimir (los saltos de arriba); sin «ajustar a una página», que los ignora.
        PrintSetup ps = s.getPrintSetup();
        ps.setScale((short) 70);
        s.setHorizontallyCenter(true);
        s.setMargin(org.apache.poi.ss.usermodel.Sheet.LeftMargin, 0.4);
        s.setMargin(org.apache.poi.ss.usermodel.Sheet.RightMargin, 0.4);
        hoja.terminar(fichas.size());
        return fichas.size();
    }

    /** Pone un bloque en la grilla (fila [r] y columna [c] de la esquina de la ficha), con su combinación y su alto. */
    private static void poner(SXSSFSheet s, Map<Integer, Map<Integer, Object[]>> grilla, Map<Integer, Float> altos,
                              int r0, int c0, Pieza p) {
        for (int r = 0; r < p.filas(); r++) {
            for (int c = 0; c < p.cols(); c++) {
                // Bordes solo por fuera del bloque: por dentro de una combinación no se ven líneas.
                int bordes = (r == 0 ? Estilos.ARRIBA : 0) | (r == p.filas() - 1 ? Estilos.ABAJO : 0)
                        | (c == 0 ? Estilos.IZQUIERDA : 0) | (c == p.cols() - 1 ? Estilos.DERECHA : 0);
                grilla.computeIfAbsent(r0 + p.fila() + r, x -> new TreeMap<>())
                        .put(c0 + p.col() + c, new Object[]{r == 0 && c == 0 ? p.texto() : null, p.estilo(), bordes});
            }
        }
        if (p.filas() > 1 || p.cols() > 1) {
            s.addMergedRegion(new CellRangeAddress(r0 + p.fila(), r0 + p.fila() + p.filas() - 1, c0 + p.col(), c0 + p.col() + p.cols() - 1));
        }
        if (p.filas() == 1) {
            altos.merge(r0 + p.fila(), altoDe(p), Math::max);
        }
    }

    private static int altoDe(List<Pieza> piezas) {
        return piezas.stream().mapToInt(p -> p.fila() + p.filas()).max().orElse(0);
    }

    /** Las piezas de una ficha, con las combinaciones del original (fila 0 = la 3 de Surba; columna 0 = B). */
    static List<Pieza> piezas(Ficha f) {
        List<Pieza> p = new ArrayList<>();
        // Encabezado del SGC: logo B:C (se dibuja aparte), título D:J y código, versión y fecha K:L.
        p.add(new Pieza(0, 0, 3, 2, "", Estilo.VACIO));
        p.add(new Pieza(0, 2, 3, 7, TITULO, Estilo.TITULO));
        p.add(new Pieza(0, 9, 1, 2, "Código: " + CODIGO, Estilo.SGC));
        p.add(new Pieza(1, 9, 1, 2, "Versión: " + VERSION, Estilo.SGC));
        p.add(new Pieza(2, 9, 1, 2, "Fecha:" + FECHA, Estilo.SGC));
        int r = 4; // la fila 6 del original va vacía
        p.add(new Pieza(r, 0, 1, 4, "Nombre Máquina:  " + nn(f.nombreMaquina()), Estilo.NOMBRE));
        p.add(new Pieza(r, 4, 1, 2, "Código:" + conEspacio(f.codigo()), Estilo.TEXTO));
        p.add(new Pieza(r++, 6, 1, 5, "Cargo responsable:  " + nn(f.cargoResponsable()), Estilo.TEXTO));
        p.add(new Pieza(r, 0, 1, 3, "Ubicación:  " + nn(f.ubicacion()), Estilo.TEXTO));
        p.add(new Pieza(r, 3, 1, 2, "Marca:" + conEspacio(f.marca()), Estilo.TEXTO));
        p.add(new Pieza(r, 5, 1, 2, "Modelo:  " + nn(f.modelo()), Estilo.TEXTO));
        p.add(new Pieza(r, 7, 1, 2, "No. de  serie:" + conEspacio(f.serie()), Estilo.TEXTO));
        p.add(new Pieza(r++, 9, 1, 2, "Año adquisición:" + conEspacio(f.anioAdquisicion()), Estilo.TEXTO));
        p.add(new Pieza(r++, 0, 1, 11, "Cuenta con manual:     SI:  " + (Boolean.TRUE.equals(f.tieneManual()) ? "X" : " ")
                + "     NO:  " + (Boolean.FALSE.equals(f.tieneManual()) ? "X" : " ")
                + "          Ubicación del manual:" + conEspacio(f.ubicacionManual()), Estilo.TEXTO));

        r = seccion(p, r, "COMPONENTES");
        p.add(new Pieza(r, 0, 1, 2, "Código", Estilo.CABECERA));
        p.add(new Pieza(r, 2, 1, 7, "Descripción", Estilo.CABECERA));
        p.add(new Pieza(r++, 9, 1, 2, "Cantidad", Estilo.CABECERA));
        for (String[] c : conVacias(f.componentes(), 3)) {
            p.add(new Pieza(r, 0, 1, 2, c[0], Estilo.TEXTO));
            p.add(new Pieza(r, 2, 1, 7, c[1], Estilo.TEXTO));
            p.add(new Pieza(r++, 9, 1, 2, c[2], Estilo.CENTRO));
        }

        r = seccion(p, r, "DESCRIPCIÓN DEL MANTENIMIENTO PREVENTIVO NECESARIO");
        p.add(new Pieza(r, 0, 1, 5, "Actividad", Estilo.CABECERA));
        p.add(new Pieza(r, 5, 1, 2, "Periodicidad", Estilo.CABECERA));
        p.add(new Pieza(r++, 7, 1, 4, "Materiales a utilizar", Estilo.CABECERA));
        for (String[] c : conVacias(f.preventivo(), 3)) {
            p.add(new Pieza(r, 0, 1, 5, c[0], Estilo.TEXTO));
            p.add(new Pieza(r, 5, 1, 2, c[1], Estilo.CENTRO));
            p.add(new Pieza(r++, 7, 1, 4, c[2], Estilo.TEXTO));
        }

        r = seccion(p, r, "HISTORIAL DE MANTENIMIENTOS REALIZADOS");
        p.add(new Pieza(r, 0, 1, 2, "Fechas", Estilo.CABECERA));
        p.add(new Pieza(r, 2, 2, 4, "Descripción del mantenimiento", Estilo.CABECERA));
        p.add(new Pieza(r, 6, 2, 2, "Averia o daño encontrado", Estilo.CABECERA));
        p.add(new Pieza(r, 8, 2, 1, "Repuestos", Estilo.CABECERA));
        p.add(new Pieza(r++, 9, 2, 2, "Nombre del responsable del mantenimiento", Estilo.CABECERA));
        p.add(new Pieza(r, 0, 1, 1, "Inicio", Estilo.CABECERA));
        p.add(new Pieza(r++, 1, 1, 1, "Termina", Estilo.CABECERA));
        for (String[] c : conVacias(f.historial(), 6)) {
            p.add(new Pieza(r, 0, 1, 1, c[0], Estilo.CENTRO));
            p.add(new Pieza(r, 1, 1, 1, c[1], Estilo.CENTRO));
            p.add(new Pieza(r, 2, 1, 4, c[2], Estilo.TEXTO));
            p.add(new Pieza(r, 6, 1, 2, c[3], Estilo.TEXTO));
            p.add(new Pieza(r, 8, 1, 1, c[4], Estilo.TEXTO));
            p.add(new Pieza(r++, 9, 1, 2, c[5], Estilo.TEXTO));
        }

        // La tabla de observaciones va sin renglón de título, como el original.
        p.add(new Pieza(r, 0, 1, 2, "Fecha", Estilo.CABECERA));
        p.add(new Pieza(r, 2, 1, 6, "Observaciones sobre el estado de la maquinaria o equipo", Estilo.CABECERA));
        p.add(new Pieza(r++, 8, 1, 3, "Nombre del responsable del mantenimiento", Estilo.CABECERA));
        for (String[] c : conVacias(f.observaciones(), 3)) {
            p.add(new Pieza(r, 0, 1, 2, c[0], Estilo.CENTRO));
            p.add(new Pieza(r, 2, 1, 6, c[1], Estilo.TEXTO));
            p.add(new Pieza(r++, 8, 1, 3, c[2], Estilo.TEXTO));
        }
        return p;
    }

    private static int seccion(List<Pieza> p, int r, String titulo) {
        p.add(new Pieza(r, 0, 1, 11, titulo, Estilo.SECCION));
        return r + 1;
    }

    /** Las filas con sus textos completos y dos vacías al final para escribir a mano. */
    private static List<String[]> conVacias(List<String[]> filas, int columnas) {
        List<String[]> todas = new ArrayList<>();
        for (String[] f : filas == null ? List.<String[]>of() : filas) {
            String[] completa = new String[columnas];
            for (int i = 0; i < columnas; i++) {
                completa[i] = i < f.length ? nn(f[i]) : "";
            }
            todas.add(completa);
        }
        for (int i = 0; i < FILAS_VACIAS; i++) {
            String[] vacia = new String[columnas];
            java.util.Arrays.fill(vacia, "");
            todas.add(vacia);
        }
        return todas;
    }

    /** Alto de la fila para que el texto ajustado se vea completo (Excel no lo calcula en celdas combinadas). */
    private static float altoDe(Pieza p) {
        if (p.estilo() == Estilo.COLUMNA) {
            return 18.75f;
        }
        if (p.texto() == null || p.texto().isEmpty()) {
            return 16f;
        }
        double ancho = 0;
        for (int c = p.col(); c < p.col() + p.cols(); c++) {
            ancho += ANCHOS[c];
        }
        int lineas = (int) Math.ceil(p.texto().length() / Math.max(6, ancho * 0.95));
        return Math.max(16f, Math.min(8, lineas) * ALTO_LINEA + 3);
    }

    private static int logo(Workbook libro) throws IOException {
        ClassPathResource recurso = new ClassPathResource(LOGO);
        if (!recurso.exists()) {
            return -1;
        }
        try (InputStream in = recurso.getInputStream()) {
            return libro.addPicture(in.readAllBytes(), Workbook.PICTURE_TYPE_JPEG);
        }
    }

    /** Estilos por tipo y por qué bordes lleva la celda (solo los de fuera de cada bloque), creados una vez. */
    private static final class Estilos {
        static final int ARRIBA = 1, ABAJO = 2, IZQUIERDA = 4, DERECHA = 8;
        private final Workbook libro;
        private final Map<String, CellStyle> cache = new HashMap<>();
        private final Font normal;
        private final Font negrita;
        private final Font grande;

        Estilos(Workbook libro) {
            this.libro = libro;
            normal = fuente(false, 10);
            negrita = fuente(true, 10);
            grande = fuente(true, 12);
        }

        CellStyle de(Estilo estilo, int bordes) {
            return cache.computeIfAbsent(estilo + ":" + bordes, k -> crear(estilo, bordes));
        }

        private CellStyle crear(Estilo e, int bordes) {
            XSSFCellStyle st = (XSSFCellStyle) libro.createCellStyle();
            st.setFont(switch (e) {
                case COLUMNA, TITULO -> grande;
                case NOMBRE, SECCION, CABECERA -> negrita;
                default -> normal;
            });
            st.setAlignment(switch (e) {
                case COLUMNA, TITULO, CENTRO, SECCION, CABECERA -> HorizontalAlignment.CENTER;
                default -> HorizontalAlignment.LEFT;
            });
            st.setVerticalAlignment(VerticalAlignment.CENTER);
            st.setWrapText(true);
            int b = bordes;
            st.setBorderTop((b & ARRIBA) != 0 ? BorderStyle.THIN : BorderStyle.NONE);
            st.setBorderBottom((b & ABAJO) != 0 ? BorderStyle.THIN : BorderStyle.NONE);
            st.setBorderLeft((b & IZQUIERDA) != 0 ? BorderStyle.THIN : BorderStyle.NONE);
            st.setBorderRight((b & DERECHA) != 0 ? BorderStyle.THIN : BorderStyle.NONE);
            byte[] fondo = switch (e) {
                case NOMBRE -> new byte[]{(byte) 0xCC, (byte) 0xEC, (byte) 0xFF};
                case SECCION -> new byte[]{(byte) 0xF2, (byte) 0xF2, (byte) 0xF2};
                default -> null;
            };
            if (fondo != null) {
                st.setFillForegroundColor(new XSSFColor(fondo, null));
                st.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            }
            return st;
        }

        private Font fuente(boolean bold, int tamano) {
            Font f = libro.createFont();
            f.setFontName("Arial");
            f.setBold(bold);
            f.setFontHeightInPoints((short) tamano);
            return f;
        }
    }

    private static String nn(String texto) {
        return texto == null ? "" : texto;
    }

    /** « valor» o nada: «Código:» queda sin espacio al final cuando no hay código, como el original. */
    private static String conEspacio(String texto) {
        return texto == null || texto.isBlank() ? "" : " " + texto;
    }
}
