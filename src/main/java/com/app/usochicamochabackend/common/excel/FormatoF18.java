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
 * referencia {@code Documentos-estaciones/01-fuentes/HOJAS DE VIDA ESTACIONES.xlsx}: cada ficha ocupa las
 * columnas B a L, con el logo y el encabezado del SGC, Arial con bordes negros y los bloques Componentes,
 * Mantenimiento preventivo necesario, Historial y Observaciones.
 *
 * <p>Las fichas van una debajo de otra, con salto de página entre cada una: al imprimir sale una ficha
 * por hoja, como el formato en papel. (Una al lado de otra, como el original, descuadraba las filas
 * cuando los equipos tienen bloques de distinto largo.)
 *
 * <p>No sabe de dónde salen los datos: recibe {@link Ficha}s ya armadas.
 */
public final class FormatoF18 {

    /**
     * Código, versión y fecha del formato. En blanco a propósito: el Excel de referencia es solo eso,
     * referencia, y no se sabe si su «F18-P01-M · Versión 01 · 18-02-2015» es el vigente. Se llenan
     * aquí cuando Calidad lo confirme.
     */
    public static final String CODIGO = "";
    public static final String VERSION = "";
    public static final String FECHA = "";

    static final String LOGO = "excel/logo-usochicamocha.jpeg";
    private static final String[] TITULO = {"USOCHICAMOCHA", "Sistema de Gestión de Calidad", "HOJA DE VIDA - MAQUINARIA"};
    /** Columna B (la A queda de margen). */
    private static final int C0 = 1;
    private static final int COLUMNAS = 11;
    /** Anchos de B a L en caracteres: los del original, un poco más holgados para que el texto no se corte. */
    private static final double[] ANCHOS = {11.5, 11.5, 12, 12, 12, 12, 14, 12, 12, 12, 12};
    private static final int FILAS_VACIAS = 2;
    private static final float ALTO_LINEA = 13.5f;

    /** Una ficha F18. Los textos null salen vacíos. */
    public record Ficha(
            String grupo,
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

    private enum Estilo { GRUPO, TITULO, TITULO_GRANDE, TITULO_FINAL, SGC, NOMBRE, TEXTO, CENTRO, SECCION, CABECERA, VACIO }

    /** Un bloque de celdas (fila y columna relativas a la ficha; columna 0 = B). */
    private record Pieza(int fila, int col, int filas, int cols, String texto, Estilo estilo) {
    }

    private FormatoF18() {
    }

    /** Escribe las fichas, una debajo de otra, y cierra la hoja. Devuelve cuántas escribió. */
    public static int escribir(LibroExcel.HojaLibre hoja, List<Ficha> fichas) throws IOException {
        SXSSFSheet s = hoja.hoja();
        SXSSFWorkbook libro = hoja.libro();
        Estilos estilos = new Estilos(libro);
        int logo = logo(libro);

        s.setColumnWidth(0, 2 * 256);
        for (int c = 0; c < COLUMNAS; c++) {
            s.setColumnWidth(C0 + c, (int) (ANCHOS[c] * 256));
        }
        s.setDisplayGridlines(false);
        s.setPrintGridlines(false);

        int base = 1;
        for (Ficha f : fichas) {
            List<Pieza> piezas = piezas(f);
            int alto = piezas.stream().mapToInt(p -> p.fila() + p.filas()).max().orElse(0);
            Map<Integer, Float> altos = new HashMap<>();
            Map<Integer, Map<Integer, Object[]>> grilla = new TreeMap<>();
            for (Pieza p : piezas) {
                for (int r = 0; r < p.filas(); r++) {
                    for (int c = 0; c < p.cols(); c++) {
                        // Bordes solo por fuera del bloque: por dentro de una combinación no se ven líneas.
                        int bordes = (r == 0 ? Estilos.ARRIBA : 0) | (r == p.filas() - 1 ? Estilos.ABAJO : 0)
                                | (c == 0 ? Estilos.IZQUIERDA : 0) | (c == p.cols() - 1 ? Estilos.DERECHA : 0);
                        grilla.computeIfAbsent(p.fila() + r, x -> new TreeMap<>())
                                .put(C0 + p.col() + c, new Object[]{r == 0 && c == 0 ? p.texto() : null, p.estilo(), bordes});
                    }
                }
                if (p.filas() > 1 || p.cols() > 1) {
                    s.addMergedRegion(new CellRangeAddress(base + p.fila(), base + p.fila() + p.filas() - 1,
                            C0 + p.col(), C0 + p.col() + p.cols() - 1));
                }
                if (p.filas() == 1) {
                    altos.merge(p.fila(), altoDe(p), Math::max);
                }
            }
            for (int r = 0; r < alto; r++) {
                Row row = s.createRow(base + r);
                row.setHeightInPoints(altos.getOrDefault(r, 16f));
                for (Map.Entry<Integer, Object[]> e : grilla.getOrDefault(r, Map.of()).entrySet()) {
                    Object[] v = e.getValue();
                    Cell cell = row.createCell(e.getKey());
                    cell.setCellStyle(estilos.de((Estilo) v[1], (int) v[2]));
                    if (v[0] != null) {
                        cell.setCellValue((String) v[0]);
                    }
                }
            }
            if (logo >= 0) {
                ClientAnchor ancla = libro.getCreationHelper().createClientAnchor();
                ancla.setCol1(C0);
                ancla.setRow1(base + 1);
                ancla.setCol2(C0 + 2);
                ancla.setRow2(base + 4);
                ancla.setDx1(60_000);
                ancla.setDy1(40_000);
                ancla.setAnchorType(ClientAnchor.AnchorType.MOVE_AND_RESIZE);
                s.createDrawingPatriarch().createPicture(ancla, logo);
            }
            s.setRowBreak(base + alto);
            base += alto + 2;
        }
        PrintSetup ps = s.getPrintSetup();
        ps.setFitWidth((short) 1);
        ps.setFitHeight((short) 0);
        s.setFitToPage(true);
        s.setHorizontallyCenter(true);
        s.setMargin(org.apache.poi.ss.usermodel.Sheet.LeftMargin, 0.4);
        s.setMargin(org.apache.poi.ss.usermodel.Sheet.RightMargin, 0.4);
        hoja.terminar(fichas.size());
        return fichas.size();
    }

    /** Las piezas de una ficha. */
    private static List<Pieza> piezas(Ficha f) {
        List<Pieza> p = new ArrayList<>();
        int r = 0;
        p.add(new Pieza(r++, 0, 1, 11, nn(f.grupo()), Estilo.GRUPO));
        // Encabezado del SGC: logo (B:C, se dibuja aparte), título en tres renglones (D:J) y código, versión y fecha (K:L).
        p.add(new Pieza(r, 0, 3, 2, "", Estilo.VACIO));
        p.add(new Pieza(r, 2, 1, 7, TITULO[0], Estilo.TITULO_GRANDE));
        p.add(new Pieza(r + 1, 2, 1, 7, TITULO[1], Estilo.TITULO));
        p.add(new Pieza(r + 2, 2, 1, 7, TITULO[2], Estilo.TITULO_FINAL));
        p.add(new Pieza(r, 9, 1, 2, "Código: " + CODIGO, Estilo.SGC));
        p.add(new Pieza(r + 1, 9, 1, 2, "Versión: " + VERSION, Estilo.SGC));
        p.add(new Pieza(r + 2, 9, 1, 2, "Fecha: " + FECHA, Estilo.SGC));
        r += 4;
        // Los mismos datos del original, repartidos en tres filas para que ninguno se corte.
        p.add(new Pieza(r, 0, 1, 5, "Nombre Máquina:  " + nn(f.nombreMaquina()), Estilo.NOMBRE));
        p.add(new Pieza(r, 5, 1, 2, "Código: " + nn(f.codigo()), Estilo.NOMBRE));
        p.add(new Pieza(r++, 7, 1, 4, "Cargo responsable: " + nn(f.cargoResponsable()), Estilo.NOMBRE));
        p.add(new Pieza(r, 0, 1, 2, "Ubicación:  " + nn(f.ubicacion()), Estilo.TEXTO));
        p.add(new Pieza(r, 2, 1, 5, "Marca: " + nn(f.marca()), Estilo.TEXTO));
        p.add(new Pieza(r++, 7, 1, 4, "Modelo: " + nn(f.modelo()), Estilo.TEXTO));
        p.add(new Pieza(r, 0, 1, 4, "No. de serie: " + nn(f.serie()), Estilo.TEXTO));
        p.add(new Pieza(r, 4, 1, 3, "Año adquisición: " + nn(f.anioAdquisicion()), Estilo.TEXTO));
        p.add(new Pieza(r++, 7, 1, 4, "Cuenta con manual:   SI: " + (Boolean.TRUE.equals(f.tieneManual()) ? "X" : "  ")
                + "     NO: " + (Boolean.FALSE.equals(f.tieneManual()) ? "X" : "  ")
                + "     Ubicación del manual: " + nn(f.ubicacionManual()), Estilo.TEXTO));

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
        p.add(new Pieza(r, 0, 1, 7, "Actividad", Estilo.CABECERA));
        p.add(new Pieza(r, 7, 1, 2, "Periodicidad", Estilo.CABECERA));
        p.add(new Pieza(r++, 9, 1, 2, "Materiales a utilizar", Estilo.CABECERA));
        for (String[] c : conVacias(f.preventivo(), 3)) {
            p.add(new Pieza(r, 0, 1, 7, c[0], Estilo.TEXTO));
            p.add(new Pieza(r, 7, 1, 2, c[1], Estilo.CENTRO));
            p.add(new Pieza(r++, 9, 1, 2, c[2], Estilo.TEXTO));
        }

        r = seccion(p, r, "HISTORIAL DE MANTENIMIENTOS REALIZADOS");
        p.add(new Pieza(r, 0, 1, 2, "Fechas", Estilo.CABECERA));
        p.add(new Pieza(r, 2, 2, 3, "Descripción del mantenimiento", Estilo.CABECERA));
        p.add(new Pieza(r, 5, 2, 2, "Avería o daño encontrado", Estilo.CABECERA));
        p.add(new Pieza(r, 7, 2, 2, "Repuestos", Estilo.CABECERA));
        p.add(new Pieza(r++, 9, 2, 2, "Responsable", Estilo.CABECERA));
        p.add(new Pieza(r, 0, 1, 1, "Inicio", Estilo.CABECERA));
        p.add(new Pieza(r++, 1, 1, 1, "Termina", Estilo.CABECERA));
        for (String[] c : conVacias(f.historial(), 6)) {
            p.add(new Pieza(r, 0, 1, 1, c[0], Estilo.CENTRO));
            p.add(new Pieza(r, 1, 1, 1, c[1], Estilo.CENTRO));
            p.add(new Pieza(r, 2, 1, 3, c[2], Estilo.TEXTO));
            p.add(new Pieza(r, 5, 1, 2, c[3], Estilo.TEXTO));
            p.add(new Pieza(r, 7, 1, 2, c[4], Estilo.TEXTO));
            p.add(new Pieza(r++, 9, 1, 2, c[5], Estilo.TEXTO));
        }

        r = seccion(p, r, "OBSERVACIONES SOBRE EL ESTADO");
        p.add(new Pieza(r, 0, 1, 2, "Fecha", Estilo.CABECERA));
        p.add(new Pieza(r, 2, 1, 6, "Observaciones sobre el estado de la maquinaria o equipo", Estilo.CABECERA));
        p.add(new Pieza(r++, 8, 1, 3, "Responsable", Estilo.CABECERA));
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
        if (p.estilo() == Estilo.TITULO_GRANDE) {
            return 20f;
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
            grande = fuente(true, 13);
        }

        CellStyle de(Estilo estilo, int bordes) {
            return cache.computeIfAbsent(estilo + ":" + bordes, k -> crear(estilo, bordes));
        }

        private CellStyle crear(Estilo e, int bordes) {
            XSSFCellStyle st = (XSSFCellStyle) libro.createCellStyle();
            st.setFont(switch (e) {
                case TITULO_GRANDE -> grande;
                case GRUPO, TITULO, TITULO_FINAL, NOMBRE, SECCION, CABECERA -> negrita;
                default -> normal;
            });
            st.setAlignment(switch (e) {
                case GRUPO, TITULO, TITULO_GRANDE, TITULO_FINAL, CENTRO, SECCION, CABECERA -> HorizontalAlignment.CENTER;
                default -> HorizontalAlignment.LEFT;
            });
            st.setVerticalAlignment(VerticalAlignment.CENTER);
            st.setWrapText(true);
            // El título del SGC va sin líneas entre sus tres renglones, como el original.
            int b = switch (e) {
                case TITULO_GRANDE -> bordes & ~ABAJO;
                case TITULO -> bordes & (IZQUIERDA | DERECHA);
                case TITULO_FINAL -> bordes & ~ARRIBA;
                default -> bordes;
            };
            st.setBorderTop((b & ARRIBA) != 0 ? BorderStyle.THIN : BorderStyle.NONE);
            st.setBorderBottom((b & ABAJO) != 0 ? BorderStyle.THIN : BorderStyle.NONE);
            st.setBorderLeft((b & IZQUIERDA) != 0 ? BorderStyle.THIN : BorderStyle.NONE);
            st.setBorderRight((b & DERECHA) != 0 ? BorderStyle.THIN : BorderStyle.NONE);
            byte[] fondo = switch (e) {
                case GRUPO -> new byte[]{(byte) 0xCC, (byte) 0xFF, (byte) 0xCC};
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
}
