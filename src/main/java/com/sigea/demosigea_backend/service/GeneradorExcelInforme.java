package com.sigea.demosigea_backend.service;

import com.sigea.demosigea_backend.dto.informe.ColumnaInformeResponse;
import com.sigea.demosigea_backend.dto.informe.FiltroAplicadoResponse;
import com.sigea.demosigea_backend.dto.informe.InformeResponse;
import com.sigea.demosigea_backend.model.TipoDatoInforme;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Exporta un informe a Excel (.xlsx, Office Open XML) sin dependencias (HU-30, RF53, Criterio 3).
 * <p>
 * El libro tiene dos hojas:
 * </p>
 * <ul>
 *   <li><b>Informe</b>: la fila 1 con los encabezados (fija al desplazarse y con autofiltro) y una fila por registro.
 *       Los números, valores en pesos, porcentajes, fechas y horas quedan como valores de Excel con su formato, no
 *       como texto, para poder ordenar, filtrar y calcular. Al final, si el informe tiene columnas sumables, una fila
 *       de totales con fórmulas {@code SUBTOTAL} (que respetan el autofiltro) y su valor ya calculado.</li>
 *   <li><b>Parámetros</b>: título, descripción, filtros aplicados, fecha de generación y cantidad de registros.</li>
 * </ul>
 * <p>
 * Nada se recorta: cada celda lleva el texto completo (Excel admite hasta {@value #MAXIMO_CARACTERES_CELDA}
 * caracteres por celda; si un valor lo supera la exportación falla en lugar de cortarlo). Las cadenas van en línea
 * ({@code inlineStr}) en UTF-8, así que se conservan todos los caracteres válidos en XML.
 * </p>
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
@Component
public class GeneradorExcelInforme {

    /** Máximo de caracteres de una celda de Excel. */
    static final int MAXIMO_CARACTERES_CELDA = 32_767;
    /** Máximo de filas de una hoja de Excel. */
    static final int MAXIMO_FILAS_HOJA = 1_048_576;
    static final String HOJA_INFORME = "Informe";
    static final String HOJA_PARAMETROS = "Parámetros";

    private static final LocalDate ORIGEN_EXCEL = LocalDate.of(1899, 12, 30);
    private static final double ANCHO_MINIMO = 8;
    private static final double ANCHO_MAXIMO = 60;

    // Índices de cellXfs en styles.xml.
    private static final int S_ENCABEZADO = 1;
    private static final int S_TEXTO = 2;
    private static final int S_ENTERO = 3;
    private static final int S_DECIMAL = 4;
    private static final int S_MONEDA = 5;
    private static final int S_PORCENTAJE = 6;
    private static final int S_FECHA = 7;
    private static final int S_FECHA_HORA = 8;
    private static final int S_HORA = 9;
    private static final int S_TITULO = 10;
    private static final int S_ETIQUETA = 11;
    private static final int S_TOTAL_TEXTO = 12;
    private static final int S_TOTAL_ENTERO = 13;
    private static final int S_TOTAL_DECIMAL = 14;
    private static final int S_TOTAL_MONEDA = 15;
    private static final int S_VALOR_PARAMETRO = 16;

    /**
     * Genera el archivo.
     *
     * @param informe informe con datos.
     * @return bytes del .xlsx.
     * @throws IllegalArgumentException si un valor no cabe en una celda o hay más filas de las que admite Excel.
     */
    public byte[] generar(InformeResponse informe) {
        if (informe.filas().size() + 2 > MAXIMO_FILAS_HOJA) {
            throw new IllegalArgumentException("El informe tiene más filas de las que admite una hoja de Excel.");
        }
        try {
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(salida, StandardCharsets.UTF_8)) {
                entrada(zip, "[Content_Types].xml", tiposContenido());
                entrada(zip, "_rels/.rels", relacionesRaiz());
                entrada(zip, "docProps/core.xml", propiedades(informe));
                entrada(zip, "docProps/app.xml", aplicacion());
                entrada(zip, "xl/workbook.xml", libro(informe));
                entrada(zip, "xl/_rels/workbook.xml.rels", relacionesLibro());
                entrada(zip, "xl/styles.xml", estilos());
                entrada(zip, "xl/worksheets/sheet1.xml", hojaInforme(informe));
                entrada(zip, "xl/worksheets/sheet2.xml", hojaParametros(informe));
            }
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo escribir el archivo de Excel.", e);
        }
    }

    // ──────────────────────────────────────────────────────────────────────────────
    // Hojas
    // ──────────────────────────────────────────────────────────────────────────────

    private static String hojaInforme(InformeResponse informe) {
        List<ColumnaInformeResponse> columnas = informe.columnas();
        List<Map<String, Object>> filas = informe.filas();
        int ultimaFilaDatos = filas.size() + 1;
        String ultimaColumna = columna(columnas.size() - 1);
        boolean conTotales = columnas.stream().anyMatch(ColumnaInformeResponse::sumable) && !filas.isEmpty();

        StringBuilder x = new StringBuilder(64 * (filas.size() + 2) * Math.max(1, columnas.size()));
        x.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
                .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" ")
                .append("xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">")
                .append("<dimension ref=\"A1:").append(ultimaColumna).append(ultimaFilaDatos + (conTotales ? 1 : 0))
                .append("\"/>")
                .append("<sheetViews><sheetView workbookViewId=\"0\" tabSelected=\"1\">")
                .append("<pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/>")
                .append("<selection pane=\"bottomLeft\" activeCell=\"A2\" sqref=\"A2\"/>")
                .append("</sheetView></sheetViews>")
                .append("<sheetFormatPr defaultRowHeight=\"15\"/>");

        x.append("<cols>");
        for (int i = 0; i < columnas.size(); i++) {
            x.append("<col min=\"").append(i + 1).append("\" max=\"").append(i + 1).append("\" width=\"")
                    .append(String.format(java.util.Locale.ROOT, "%.1f", anchoColumna(columnas.get(i), filas)))
                    .append("\" customWidth=\"1\"/>");
        }
        x.append("</cols><sheetData>");

        x.append("<row r=\"1\">");
        for (int i = 0; i < columnas.size(); i++) {
            celdaTexto(x, columna(i) + 1, columnas.get(i).titulo(), S_ENCABEZADO);
        }
        x.append("</row>");

        for (int f = 0; f < filas.size(); f++) {
            int numero = f + 2;
            Map<String, Object> fila = filas.get(f);
            x.append("<row r=\"").append(numero).append("\">");
            for (int i = 0; i < columnas.size(); i++) {
                ColumnaInformeResponse col = columnas.get(i);
                celdaValor(x, columna(i) + numero, fila.get(col.clave()), col.tipo());
            }
            x.append("</row>");
        }

        if (conTotales) {
            int numero = ultimaFilaDatos + 1;
            int etiqueta = ReglasInforme.columnaEtiquetaTotal(columnas);
            x.append("<row r=\"").append(numero).append("\">");
            for (int i = 0; i < columnas.size(); i++) {
                ColumnaInformeResponse col = columnas.get(i);
                String ref = columna(i) + numero;
                if (col.sumable()) {
                    Object total = informe.totales().get(col.clave());
                    x.append("<c r=\"").append(ref).append("\" s=\"").append(estiloTotal(col.tipo())).append("\">")
                            .append("<f>SUBTOTAL(9,").append(columna(i)).append("2:").append(columna(i))
                            .append(ultimaFilaDatos).append(")</f>")
                            .append("<v>").append(total == null ? "0" : numeroPlano(total)).append("</v></c>");
                } else if (i == etiqueta) {
                    celdaTexto(x, ref, "Total", S_TOTAL_TEXTO);
                } else {
                    x.append("<c r=\"").append(ref).append("\" s=\"").append(S_TOTAL_TEXTO).append("\"/>");
                }
            }
            x.append("</row>");
        }
        x.append("</sheetData>");
        x.append("<autoFilter ref=\"A1:").append(ultimaColumna).append(ultimaFilaDatos).append("\"/>");
        x.append("<pageMargins left=\"0.4\" right=\"0.4\" top=\"0.5\" bottom=\"0.5\" header=\"0.3\" footer=\"0.3\"/>");
        x.append("<pageSetup orientation=\"landscape\" fitToHeight=\"0\"/>");
        x.append("</worksheet>");
        return x.toString();
    }

    private static String hojaParametros(InformeResponse informe) {
        StringBuilder x = new StringBuilder(2048);
        x.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
                .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
                .append("<cols><col min=\"1\" max=\"1\" width=\"42\" customWidth=\"1\"/>")
                .append("<col min=\"2\" max=\"2\" width=\"80\" customWidth=\"1\"/></cols><sheetData>");
        int fila = 1;
        x.append("<row r=\"").append(fila).append("\">");
        celdaTexto(x, "A" + fila, informe.titulo(), S_TITULO);
        x.append("</row>");
        fila++;
        x.append("<row r=\"").append(fila).append("\">");
        celdaTexto(x, "A" + fila, "Universidad Francisco de Paula Santander · SIGEA", S_VALOR_PARAMETRO);
        x.append("</row>");
        fila += 2;
        fila = par(x, fila, "Descripción", informe.descripcion());
        for (FiltroAplicadoResponse filtro : informe.filtros()) {
            fila = par(x, fila, filtro.etiqueta(), filtro.valor());
        }
        fila = par(x, fila, "Generado el", ReglasInforme.formatearMomento(informe.generadoEn()));
        par(x, fila, "Registros", Integer.toString(informe.totalFilas()));
        x.append("</sheetData></worksheet>");
        return x.toString();
    }

    private static int par(StringBuilder x, int fila, String etiqueta, String valor) {
        x.append("<row r=\"").append(fila).append("\">");
        celdaTexto(x, "A" + fila, etiqueta, S_ETIQUETA);
        celdaTexto(x, "B" + fila, valor == null ? "" : valor, S_VALOR_PARAMETRO);
        x.append("</row>");
        return fila + 1;
    }

    // ──────────────────────────────────────────────────────────────────────────────
    // Celdas
    // ──────────────────────────────────────────────────────────────────────────────

    private static void celdaValor(StringBuilder x, String ref, Object valor, TipoDatoInforme tipo) {
        if (valor == null) {
            x.append("<c r=\"").append(ref).append("\" s=\"").append(estilo(tipo)).append("\"/>");
            return;
        }
        switch (tipo) {
            case TEXTO -> celdaTexto(x, ref, valor.toString(), S_TEXTO);
            case ENTERO, DECIMAL, MONEDA, PORCENTAJE -> celdaNumero(x, ref, numeroPlano(valor), estilo(tipo));
            case FECHA -> {
                if (valor instanceof LocalDate d) {
                    celdaNumero(x, ref, Long.toString(ChronoUnit.DAYS.between(ORIGEN_EXCEL, d)), S_FECHA);
                } else {
                    celdaTexto(x, ref, valor.toString(), S_TEXTO);
                }
            }
            case HORA -> {
                if (valor instanceof LocalTime t) {
                    celdaNumero(x, ref, fraccionDia(t), S_HORA);
                } else {
                    celdaTexto(x, ref, valor.toString(), S_TEXTO);
                }
            }
            case FECHA_HORA -> {
                if (valor instanceof LocalDateTime t) {
                    long dias = ChronoUnit.DAYS.between(ORIGEN_EXCEL, t.toLocalDate());
                    double serial = dias + t.toLocalTime().toNanoOfDay() / 86_400_000_000_000d;
                    celdaNumero(x, ref, Double.toString(serial), S_FECHA_HORA);
                } else {
                    celdaTexto(x, ref, valor.toString(), S_TEXTO);
                }
            }
            default -> celdaTexto(x, ref, valor.toString(), S_TEXTO);
        }
    }

    private static void celdaNumero(StringBuilder x, String ref, String numero, int estilo) {
        x.append("<c r=\"").append(ref).append("\" s=\"").append(estilo).append("\"><v>").append(numero)
                .append("</v></c>");
    }

    private static void celdaTexto(StringBuilder x, String ref, String texto, int estilo) {
        String limpio = textoXml(texto);
        if (limpio.length() > MAXIMO_CARACTERES_CELDA) {
            throw new IllegalArgumentException("El valor de la celda " + ref + " supera los "
                    + MAXIMO_CARACTERES_CELDA + " caracteres que admite Excel.");
        }
        x.append("<c r=\"").append(ref).append("\" s=\"").append(estilo).append("\" t=\"inlineStr\"><is><t");
        if (!limpio.equals(limpio.strip()) || limpio.contains("\n")) {
            x.append(" xml:space=\"preserve\"");
        }
        x.append('>');
        escapar(x, limpio);
        x.append("</t></is></c>");
    }

    /** Fracción del día como número de Excel (doble precisión, como lo guarda Excel). */
    private static String fraccionDia(LocalTime t) {
        return Double.toString(t.toNanoOfDay() / 86_400_000_000_000d);
    }

    private static String numeroPlano(Object valor) {
        if (valor instanceof BigDecimal b) {
            return b.toPlainString();
        }
        return valor.toString();
    }

    private static int estilo(TipoDatoInforme tipo) {
        return switch (tipo) {
            case TEXTO -> S_TEXTO;
            case ENTERO -> S_ENTERO;
            case DECIMAL -> S_DECIMAL;
            case MONEDA -> S_MONEDA;
            case PORCENTAJE -> S_PORCENTAJE;
            case FECHA -> S_FECHA;
            case HORA -> S_HORA;
            case FECHA_HORA -> S_FECHA_HORA;
        };
    }

    private static int estiloTotal(TipoDatoInforme tipo) {
        return switch (tipo) {
            case ENTERO -> S_TOTAL_ENTERO;
            case MONEDA -> S_TOTAL_MONEDA;
            default -> S_TOTAL_DECIMAL;
        };
    }

    /** Ancho aproximado (en caracteres) según el contenido más largo de la columna. */
    private static double anchoColumna(ColumnaInformeResponse col, List<Map<String, Object>> filas) {
        int maximo = col.titulo().length();
        for (Map<String, Object> fila : filas) {
            Object v = fila.get(col.clave());
            if (v != null) {
                String texto = ReglasInforme.formatear(v, col.tipo());
                for (String linea : texto.split("\n", -1)) {
                    maximo = Math.max(maximo, linea.length());
                }
            }
        }
        return Math.max(ANCHO_MINIMO, Math.min(ANCHO_MAXIMO, maximo + 2.0));
    }

    /** Letra de la columna (0 → A, 25 → Z, 26 → AA). */
    static String columna(int indice) {
        StringBuilder s = new StringBuilder();
        int n = indice + 1;
        while (n > 0) {
            int resto = (n - 1) % 26;
            s.insert(0, (char) ('A' + resto));
            n = (n - 1) / 26;
        }
        return s.toString();
    }

    /**
     * Quita los caracteres que XML 1.0 no admite (controles salvo tabulador y salto de línea) y deja los saltos de
     * línea como {@code \n}.
     */
    static String textoXml(String texto) {
        StringBuilder s = new StringBuilder(texto.length());
        texto.replace("\r\n", "\n").codePoints().forEach(cp -> {
            boolean valido = cp == 0x9 || cp == 0xA || cp == 0xD || (cp >= 0x20 && cp <= 0xD7FF)
                    || (cp >= 0xE000 && cp <= 0xFFFD) || (cp >= 0x10000 && cp <= 0x10FFFF);
            if (valido) {
                s.appendCodePoint(cp == 0xD ? 0xA : cp);
            }
        });
        return s.toString();
    }

    private static void escapar(StringBuilder x, String texto) {
        for (int i = 0; i < texto.length(); i++) {
            char ch = texto.charAt(i);
            switch (ch) {
                case '&' -> x.append("&amp;");
                case '<' -> x.append("&lt;");
                case '>' -> x.append("&gt;");
                case '"' -> x.append("&quot;");
                default -> x.append(ch);
            }
        }
    }

    private static String escapar(String texto) {
        StringBuilder x = new StringBuilder(texto.length() + 16);
        escapar(x, textoXml(texto));
        return x.toString();
    }

    // ──────────────────────────────────────────────────────────────────────────────
    // Partes fijas del paquete
    // ──────────────────────────────────────────────────────────────────────────────

    private static void entrada(ZipOutputStream zip, String nombre, String contenido) throws IOException {
        zip.putNextEntry(new ZipEntry(nombre));
        zip.write(contenido.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String tiposContenido() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet2.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>"
                + "<Override PartName=\"/docProps/core.xml\" ContentType=\"application/vnd.openxmlformats-package.core-properties+xml\"/>"
                + "<Override PartName=\"/docProps/app.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.extended-properties+xml\"/>"
                + "</Types>";
    }

    private static String relacionesRaiz() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties\" Target=\"docProps/core.xml\"/>"
                + "<Relationship Id=\"rId3\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties\" Target=\"docProps/app.xml\"/>"
                + "</Relationships>";
    }

    private static String propiedades(InformeResponse informe) {
        String fecha = informe.generadoEn().withNano(0) + "Z";
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" "
                + "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:dcterms=\"http://purl.org/dc/terms/\" "
                + "xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">"
                + "<dc:title>" + escapar(informe.titulo()) + "</dc:title>"
                + "<dc:creator>SIGEA</dc:creator>"
                + "<dcterms:created xsi:type=\"dcterms:W3CDTF\">" + fecha + "</dcterms:created>"
                + "</cp:coreProperties>";
    }

    private static String aplicacion() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<Properties xmlns=\"http://schemas.openxmlformats.org/officeDocument/2006/extended-properties\">"
                + "<Application>SIGEA</Application></Properties>";
    }

    private static String libro(InformeResponse informe) {
        int ultimaFila = informe.filas().size() + 1;
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<bookViews><workbookView activeTab=\"0\"/></bookViews>"
                + "<sheets><sheet name=\"" + HOJA_INFORME + "\" sheetId=\"1\" r:id=\"rId1\"/>"
                + "<sheet name=\"" + HOJA_PARAMETROS + "\" sheetId=\"2\" r:id=\"rId2\"/></sheets>"
                + "<definedNames><definedName name=\"_xlnm._FilterDatabase\" localSheetId=\"0\" hidden=\"1\">"
                + HOJA_INFORME + "!$A$1:$" + columna(informe.columnas().size() - 1) + "$" + ultimaFila
                + "</definedName></definedNames>"
                + "<calcPr calcId=\"191029\" fullCalcOnLoad=\"1\"/>"
                + "</workbook>";
    }

    private static String relacionesLibro() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet2.xml\"/>"
                + "<Relationship Id=\"rId3\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
                + "</Relationships>";
    }

    private static String estilos() {
        String centro = "<alignment horizontal=\"center\" vertical=\"center\" wrapText=\"1\"/>";
        String arriba = "<alignment vertical=\"top\" wrapText=\"1\"/>";
        String arribaNum = "<alignment vertical=\"top\"/>";
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<numFmts count=\"5\">"
                + "<numFmt numFmtId=\"165\" formatCode=\"&quot;$&quot;\\ #,##0.00\"/>"
                + "<numFmt numFmtId=\"166\" formatCode=\"0.00&quot; %&quot;\"/>"
                + "<numFmt numFmtId=\"167\" formatCode=\"dd/mm/yyyy\"/>"
                + "<numFmt numFmtId=\"168\" formatCode=\"dd/mm/yyyy\\ hh:mm\"/>"
                + "<numFmt numFmtId=\"169\" formatCode=\"hh:mm\"/>"
                + "</numFmts>"
                + "<fonts count=\"4\">"
                + "<font><sz val=\"11\"/><name val=\"Calibri\"/><family val=\"2\"/></font>"
                + "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/><family val=\"2\"/></font>"
                + "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/><family val=\"2\"/></font>"
                + "<font><b/><sz val=\"14\"/><color rgb=\"FFAA1916\"/><name val=\"Calibri\"/><family val=\"2\"/></font>"
                + "</fonts>"
                + "<fills count=\"4\">"
                + "<fill><patternFill patternType=\"none\"/></fill>"
                + "<fill><patternFill patternType=\"gray125\"/></fill>"
                + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFAA1916\"/><bgColor indexed=\"64\"/></patternFill></fill>"
                + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFEDEDED\"/><bgColor indexed=\"64\"/></patternFill></fill>"
                + "</fills>"
                + "<borders count=\"2\">"
                + "<border><left/><right/><top/><bottom/><diagonal/></border>"
                + "<border><left style=\"thin\"><color rgb=\"FFBFBFBF\"/></left><right style=\"thin\"><color rgb=\"FFBFBFBF\"/></right>"
                + "<top style=\"thin\"><color rgb=\"FFBFBFBF\"/></top><bottom style=\"thin\"><color rgb=\"FFBFBFBF\"/></bottom><diagonal/></border>"
                + "</borders>"
                + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                + "<cellXfs count=\"17\">"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
                // 1 encabezado
                + "<xf numFmtId=\"0\" fontId=\"2\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\">" + centro + "</xf>"
                // 2 texto
                + "<xf numFmtId=\"49\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\" applyAlignment=\"1\">" + arriba + "</xf>"
                // 3 entero
                + "<xf numFmtId=\"3\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\" applyAlignment=\"1\">" + arribaNum + "</xf>"
                // 4 decimal (formato General: sin ceros de relleno)
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\" applyAlignment=\"1\">" + arribaNum + "</xf>"
                // 5 moneda
                + "<xf numFmtId=\"165\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\" applyAlignment=\"1\">" + arribaNum + "</xf>"
                // 6 porcentaje (0 a 100)
                + "<xf numFmtId=\"166\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\" applyAlignment=\"1\">" + arribaNum + "</xf>"
                // 7 fecha
                + "<xf numFmtId=\"167\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\" applyAlignment=\"1\">" + arribaNum + "</xf>"
                // 8 fecha y hora
                + "<xf numFmtId=\"168\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\" applyAlignment=\"1\">" + arribaNum + "</xf>"
                // 9 hora
                + "<xf numFmtId=\"169\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\" applyAlignment=\"1\">" + arribaNum + "</xf>"
                // 10 título
                + "<xf numFmtId=\"0\" fontId=\"3\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>"
                // 11 etiqueta de parámetro
                + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyAlignment=\"1\">" + arriba + "</xf>"
                // 12 total texto
                + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>"
                // 13 total entero
                + "<xf numFmtId=\"3\" fontId=\"1\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>"
                // 14 total decimal
                + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>"
                // 15 total moneda
                + "<xf numFmtId=\"165\" fontId=\"1\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>"
                // 16 valor de parámetro (texto con ajuste)
                + "<xf numFmtId=\"49\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\" applyAlignment=\"1\">" + arriba + "</xf>"
                + "</cellXfs>"
                + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>"
                + "</styleSheet>";
    }
}
