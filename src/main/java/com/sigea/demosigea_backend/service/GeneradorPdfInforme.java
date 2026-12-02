package com.sigea.demosigea_backend.service;

import com.sigea.demosigea_backend.dto.informe.ColumnaInformeResponse;
import com.sigea.demosigea_backend.dto.informe.FiltroAplicadoResponse;
import com.sigea.demosigea_backend.dto.informe.InformeResponse;
import com.sigea.demosigea_backend.service.GeneradorPdfCertificado.Fuente;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.Deflater;

/**
 * Exporta un informe a PDF (HU-30, RF53, Criterio 3): carta horizontal con el encabezado institucional, el título,
 * la descripción, los filtros aplicados, la fecha de generación y la tabla de registros, con los encabezados de la
 * tabla repetidos en cada página, la fila de totales al final y «Página X de Y» en el pie.
 * <p>
 * <b>Sin pérdida de información:</b> ningún valor se recorta. Cada celda se parte en tantas líneas como necesite
 * (las palabras más anchas que la columna se cortan entre caracteres y siguen en la línea siguiente) y una fila más
 * alta que la página continúa en la siguiente. Los anchos de columna se reparten según el contenido; si no caben,
 * la letra se reduce hasta {@value #TAMANO_MINIMO} pt. Para informes muy anchos conviene elegir menos columnas.
 * </p>
 * <p>
 * Escribe el PDF directamente, como {@link GeneradorPdfCertificado} (de quien toma las medidas de Helvetica): usa
 * las fuentes estándar con codificación WinAnsi (Windows-1252), que cubre el español. Un carácter fuera de ese
 * juego se escribe sin su tilde si la tiene (ő → o) y, si no, como {@code ?}; el archivo de Excel sí conserva todos
 * los caracteres.
 * </p>
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
@Component
public class GeneradorPdfInforme {

    static final float ANCHO = 792f;
    static final float ALTO = 612f;
    private static final float MARGEN = 36f;
    private static final float ANCHO_UTIL = ANCHO - 2 * MARGEN;
    /** Límite inferior del cuerpo; debajo va el pie. */
    private static final float Y_PIE = MARGEN;
    private static final float Y_TEXTO_PIE = 20f;

    static final float TAMANO_TABLA = 7.5f;
    static final float TAMANO_MINIMO = 5.5f;
    private static final float INTERLINEADO = 1.22f;
    private static final float RELLENO_X = 3f;
    private static final float RELLENO_Y = 2.6f;
    private static final float ANCHO_MINIMO_COLUMNA = 24f;
    /** Ancho mínimo que se reserva para palabras largas (correos, códigos); lo que no quepa continúa abajo. */
    private static final float MAXIMO_MINIMO_COLUMNA = 64f;
    private static final float ANCHO_NATURAL_MAXIMO = 240f;

    private static final String COLOR_INSTITUCIONAL = "0.667 0.098 0.086";
    private static final String COLOR_TEXTO = "0.13 0.13 0.13";
    private static final String COLOR_SECUNDARIO = "0.38 0.38 0.38";
    private static final String BLANCO = "1 1 1";
    private static final String GRIS_CEBRA = "0.965 0.965 0.965";
    private static final String GRIS_TOTAL = "0.90 0.90 0.90";
    private static final String GRIS_LINEA = "0.80 0.80 0.80";

    private static final Charset WIN_ANSI = Charset.forName("windows-1252");
    private static final DateTimeFormatter FECHA_PDF = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    /**
     * Genera el PDF.
     *
     * @param informe informe con datos.
     * @return bytes del PDF.
     */
    public byte[] generar(InformeResponse informe) {
        List<ColumnaInformeResponse> columnas = informe.columnas();
        int n = columnas.size();
        String[] encabezados = new String[n];
        boolean[] derecha = new boolean[n];
        for (int i = 0; i < n; i++) {
            encabezados[i] = preparar(columnas.get(i).titulo());
            derecha[i] = columnas.get(i).tipo().esNumerico();
        }
        List<String[]> filas = new ArrayList<>(informe.filas().size());
        for (Map<String, Object> fila : informe.filas()) {
            String[] celdas = new String[n];
            for (int i = 0; i < n; i++) {
                ColumnaInformeResponse col = columnas.get(i);
                celdas[i] = preparar(ReglasInforme.formatear(fila.get(col.clave()), col.tipo()));
            }
            filas.add(celdas);
        }
        String[] totales = null;
        if (!informe.filas().isEmpty() && columnas.stream().anyMatch(ColumnaInformeResponse::sumable)) {
            totales = new String[n];
            for (int i = 0; i < n; i++) {
                ColumnaInformeResponse col = columnas.get(i);
                totales[i] = col.sumable()
                        ? preparar(ReglasInforme.formatear(informe.totales().get(col.clave()), col.tipo())) : "";
            }
            int etiqueta = ReglasInforme.columnaEtiquetaTotal(columnas);
            if (etiqueta >= 0) {
                totales[etiqueta] = "Total";
            }
        }

        Tabla tabla = disponer(encabezados, filas, totales);
        Paginador paginador = new Paginador(informe, tabla, encabezados, derecha);
        paginador.encabezadoPrimeraPagina();
        for (int f = 0; f < filas.size(); f++) {
            paginador.fila(filas.get(f), f % 2 == 1 ? GRIS_CEBRA : null, Fuente.NORMAL, COLOR_TEXTO);
        }
        if (totales != null) {
            paginador.fila(totales, GRIS_TOTAL, Fuente.NEGRITA, COLOR_TEXTO);
        }
        return armarDocumento(informe, paginador.cerrar());
    }

    // ──────────────────────────────────────────────────────────────────────────────
    // Disposición de la tabla
    // ──────────────────────────────────────────────────────────────────────────────

    /** Tamaño de letra y ancho de cada columna. */
    record Tabla(float tamano, float[] anchos) {
        float interlineado() {
            return tamano * INTERLINEADO;
        }
    }

    /**
     * Elige el tamaño de letra más grande con el que las columnas caben y reparte el ancho. Los anchos del texto son
     * proporcionales al tamaño de letra, así que se miden una vez (a 1 pt) y se escalan.
     */
    static Tabla disponer(String[] encabezados, List<String[]> filas, String[] totales) {
        int n = encabezados.length;
        float[] natural = new float[n];
        float[] palabraEncabezado = new float[n];
        float[] palabraCeldas = new float[n];
        for (int i = 0; i < n; i++) {
            natural[i] = anchoMayorLinea(encabezados[i], Fuente.NEGRITA, 1);
            palabraEncabezado[i] = palabraMasAncha(encabezados[i], Fuente.NEGRITA, 1);
            for (String[] fila : filas) {
                natural[i] = Math.max(natural[i], anchoMayorLinea(fila[i], Fuente.NORMAL, 1));
                palabraCeldas[i] = Math.max(palabraCeldas[i], palabraMasAncha(fila[i], Fuente.NORMAL, 1));
            }
            if (totales != null) {
                natural[i] = Math.max(natural[i], anchoMayorLinea(totales[i], Fuente.NEGRITA, 1));
                palabraCeldas[i] = Math.max(palabraCeldas[i], palabraMasAncha(totales[i], Fuente.NEGRITA, 1));
            }
        }
        for (float tamano = TAMANO_TABLA; tamano >= TAMANO_MINIMO - 0.001f; tamano -= 0.5f) {
            float[] anchos = repartir(natural, palabraEncabezado, palabraCeldas, tamano, false);
            if (anchos != null) {
                return new Tabla(tamano, anchos);
            }
        }
        return new Tabla(TAMANO_MINIMO, repartir(natural, palabraEncabezado, palabraCeldas, TAMANO_MINIMO, true));
    }

    private static float[] repartir(float[] natural1, float[] palabraEncabezado1, float[] palabraCeldas1,
                                    float tamano, boolean forzar) {
        int n = natural1.length;
        float[] natural = new float[n];
        float[] minimo = new float[n];
        for (int i = 0; i < n; i++) {
            float min = Math.max(palabraEncabezado1[i] * tamano,
                    Math.min(palabraCeldas1[i] * tamano, MAXIMO_MINIMO_COLUMNA));
            minimo[i] = Math.max(ANCHO_MINIMO_COLUMNA, min + 2 * RELLENO_X);
            natural[i] = Math.max(minimo[i], Math.min(ANCHO_NATURAL_MAXIMO, natural1[i] * tamano) + 2 * RELLENO_X);
        }
        float sumaNatural = suma(natural);
        float sumaMinimo = suma(minimo);
        float[] anchos = new float[n];
        if (sumaNatural <= ANCHO_UTIL) {
            for (int i = 0; i < n; i++) {
                anchos[i] = natural[i] * ANCHO_UTIL / sumaNatural;
            }
            return anchos;
        }
        if (sumaMinimo <= ANCHO_UTIL) {
            float resto = ANCHO_UTIL - sumaMinimo;
            float demanda = sumaNatural - sumaMinimo;
            for (int i = 0; i < n; i++) {
                anchos[i] = minimo[i] + (demanda <= 0 ? 0 : resto * (natural[i] - minimo[i]) / demanda);
            }
            return anchos;
        }
        if (!forzar) {
            return null;
        }
        // Demasiadas columnas aun con la letra mínima: se reparten proporcionalmente y las palabras se cortan.
        for (int i = 0; i < n; i++) {
            anchos[i] = minimo[i] * ANCHO_UTIL / sumaMinimo;
        }
        return anchos;
    }

    private static float suma(float[] valores) {
        float s = 0;
        for (float v : valores) {
            s += v;
        }
        return s;
    }

    private static float anchoMayorLinea(String texto, Fuente fuente, float tamano) {
        float maximo = 0;
        for (String linea : texto.split("\n", -1)) {
            maximo = Math.max(maximo, GeneradorPdfCertificado.ancho(linea, fuente, tamano));
        }
        return maximo;
    }

    private static float palabraMasAncha(String texto, Fuente fuente, float tamano) {
        float maximo = 0;
        for (String palabra : texto.split("\\s+")) {
            maximo = Math.max(maximo, GeneradorPdfCertificado.ancho(palabra, fuente, tamano));
        }
        return maximo;
    }

    /**
     * Parte el texto en líneas que caben en el ancho, sin perder caracteres: respeta los saltos de línea, corta por
     * espacios y, si una palabra sola no cabe, la corta entre caracteres. Siempre devuelve al menos una línea.
     */
    static List<String> partir(String texto, Fuente fuente, float tamano, float ancho) {
        List<String> lineas = new ArrayList<>();
        for (String parrafo : texto.split("\n", -1)) {
            String[] palabras = parrafo.trim().split(" +");
            StringBuilder actual = new StringBuilder();
            for (String palabra : palabras) {
                if (palabra.isEmpty()) {
                    continue;
                }
                String candidata = actual.isEmpty() ? palabra : actual + " " + palabra;
                if (GeneradorPdfCertificado.ancho(candidata, fuente, tamano) <= ancho) {
                    actual.setLength(0);
                    actual.append(candidata);
                    continue;
                }
                if (!actual.isEmpty()) {
                    lineas.add(actual.toString());
                    actual.setLength(0);
                }
                String resto = palabra;
                while (GeneradorPdfCertificado.ancho(resto, fuente, tamano) > ancho && resto.length() > 1) {
                    int corte = cabe(resto, fuente, tamano, ancho);
                    lineas.add(resto.substring(0, corte));
                    resto = resto.substring(corte);
                }
                actual.append(resto);
            }
            lineas.add(actual.toString());
        }
        return lineas;
    }

    /** Cuántos caracteres del inicio caben en el ancho (al menos uno, sin partir pares sustitutos). */
    private static int cabe(String texto, Fuente fuente, float tamano, float ancho) {
        int fin = 1;
        while (fin < texto.length()
                && GeneradorPdfCertificado.ancho(texto.substring(0, fin + 1), fuente, tamano) <= ancho) {
            fin++;
        }
        if (Character.isHighSurrogate(texto.charAt(fin - 1)) && fin < texto.length()) {
            fin++;
        }
        return fin;
    }

    // ──────────────────────────────────────────────────────────────────────────────
    // Páginas
    // ──────────────────────────────────────────────────────────────────────────────

    /** Va llenando las páginas: encabezado, filas (partidas entre páginas si hace falta) y pie. */
    private static final class Paginador {
        private final InformeResponse informe;
        private final Tabla tabla;
        private final String[] encabezados;
        private final boolean[] derecha;
        private final List<Contenido> paginas = new ArrayList<>();
        private Contenido actual;
        private float y;
        private boolean paginaConFilas;

        Paginador(InformeResponse informe, Tabla tabla, String[] encabezados, boolean[] derecha) {
            this.informe = informe;
            this.tabla = tabla;
            this.encabezados = encabezados;
            this.derecha = derecha;
        }

        void encabezadoPrimeraPagina() {
            actual = new Contenido();
            paginas.add(actual);
            float yy = ALTO - MARGEN - 8;
            actual.texto("Universidad Francisco de Paula Santander · SIGEA", Fuente.NEGRITA, 8, MARGEN, yy,
                    COLOR_INSTITUCIONAL);
            yy -= 20;
            for (String linea : partir(preparar(informe.titulo()), Fuente.NEGRITA, 15, ANCHO_UTIL)) {
                actual.texto(linea, Fuente.NEGRITA, 15, MARGEN, yy, COLOR_TEXTO);
                yy -= 18;
            }
            yy += 4;
            if (informe.descripcion() != null) {
                for (String linea : partir(preparar(informe.descripcion()), Fuente.NORMAL, 8.5f, ANCHO_UTIL)) {
                    actual.texto(linea, Fuente.NORMAL, 8.5f, MARGEN, yy, COLOR_SECUNDARIO);
                    yy -= 11;
                }
            }
            yy -= 4;
            for (FiltroAplicadoResponse filtro : informe.filtros()) {
                String etiqueta = preparar(filtro.etiqueta()) + ": ";
                float anchoEtiqueta = GeneradorPdfCertificado.ancho(etiqueta, Fuente.NEGRITA, 8);
                List<String> valor = partir(preparar(filtro.valor() == null ? "" : filtro.valor()), Fuente.NORMAL, 8,
                        Math.max(80, ANCHO_UTIL - anchoEtiqueta));
                actual.texto(etiqueta, Fuente.NEGRITA, 8, MARGEN, yy, COLOR_TEXTO);
                for (String linea : valor) {
                    actual.texto(linea, Fuente.NORMAL, 8, MARGEN + anchoEtiqueta, yy, COLOR_TEXTO);
                    yy -= 10.5f;
                }
            }
            actual.texto(preparar("Generado el " + ReglasInforme.formatearMomento(informe.generadoEn()) + " · "
                    + informe.totalFilas() + (informe.totalFilas() == 1 ? " registro" : " registros")),
                    Fuente.NORMAL, 8, MARGEN, yy, COLOR_SECUNDARIO);
            yy -= 6;
            actual.linea(MARGEN, yy, ANCHO - MARGEN, yy, 0.8f, COLOR_INSTITUCIONAL);
            y = yy - 8;
            encabezadoTabla();
        }

        private void paginaSiguiente() {
            actual = new Contenido();
            paginas.add(actual);
            float yy = ALTO - MARGEN - 8;
            actual.texto(preparar(informe.titulo() + " (continuación)"), Fuente.NEGRITA, 9, MARGEN, yy,
                    COLOR_INSTITUCIONAL);
            y = yy - 10;
            encabezadoTabla();
        }

        private void encabezadoTabla() {
            List<List<String>> lineas = lineas(encabezados, Fuente.NEGRITA);
            float alto = alto(maximo(lineas));
            dibujar(lineas, 0, maximo(lineas), alto, COLOR_INSTITUCIONAL, Fuente.NEGRITA, BLANCO);
            y -= alto;
            paginaConFilas = false;
        }

        void fila(String[] celdas, String fondo, Fuente fuente, String color) {
            List<List<String>> lineas = lineas(celdas, fuente);
            int total = maximo(lineas);
            int desde = 0;
            while (desde < total) {
                int pendientes = total - desde;
                float disponible = y - Y_PIE;
                if (alto(pendientes) <= disponible) {
                    dibujar(lineas, desde, total, alto(pendientes), fondo, fuente, color);
                    y -= alto(pendientes);
                    paginaConFilas = true;
                    return;
                }
                if (paginaConFilas && desde == 0 && alto(pendientes) <= cuerpoPaginaSiguiente()) {
                    paginaSiguiente();
                    continue;
                }
                int caben = (int) Math.floor((disponible - 2 * RELLENO_Y) / tabla.interlineado());
                if (caben < 1) {
                    paginaSiguiente();
                    continue;
                }
                dibujar(lineas, desde, desde + caben, alto(caben), fondo, fuente, color);
                desde += caben;
                paginaSiguiente();
            }
        }

        /** Alto disponible para filas en una página de continuación. */
        private float cuerpoPaginaSiguiente() {
            List<List<String>> lineas = lineas(encabezados, Fuente.NEGRITA);
            return (ALTO - MARGEN - 18) - alto(maximo(lineas)) - Y_PIE;
        }

        private List<List<String>> lineas(String[] celdas, Fuente fuente) {
            List<List<String>> lineas = new ArrayList<>(celdas.length);
            for (int i = 0; i < celdas.length; i++) {
                lineas.add(partir(celdas[i], fuente, tabla.tamano(), tabla.anchos()[i] - 2 * RELLENO_X));
            }
            return lineas;
        }

        private static int maximo(List<List<String>> lineas) {
            int m = 1;
            for (List<String> l : lineas) {
                m = Math.max(m, l.size());
            }
            return m;
        }

        private float alto(int lineas) {
            return lineas * tabla.interlineado() + 2 * RELLENO_Y;
        }

        /** Dibuja las líneas {@code [desde, hasta)} de cada celda en una franja de alto {@code alto} desde y. */
        private void dibujar(List<List<String>> lineas, int desde, int hasta, float alto, String fondo, Fuente fuente,
                             String color) {
            if (fondo != null) {
                actual.relleno(MARGEN, y - alto, ANCHO_UTIL, alto, fondo);
            }
            float x = MARGEN;
            float base = y - RELLENO_Y - tabla.tamano() * 0.93f;
            for (int i = 0; i < lineas.size(); i++) {
                float anchoCol = tabla.anchos()[i];
                List<String> celda = lineas.get(i);
                float yy = base;
                for (int k = desde; k < hasta && k < celda.size(); k++) {
                    String linea = celda.get(k);
                    float xx = derecha[i]
                            ? x + anchoCol - RELLENO_X - GeneradorPdfCertificado.ancho(linea, fuente, tabla.tamano())
                            : x + RELLENO_X;
                    actual.texto(linea, fuente, tabla.tamano(), xx, yy, color);
                    yy -= tabla.interlineado();
                }
                x += anchoCol;
            }
            actual.linea(MARGEN, y - alto, ANCHO - MARGEN, y - alto, 0.3f, GRIS_LINEA);
        }

        /** Agrega el pie a cada página y devuelve los contenidos. */
        List<byte[]> cerrar() {
            int total = paginas.size();
            String izquierda = preparar("SIGEA · " + informe.titulo() + " · Generado el "
                    + ReglasInforme.formatearMomento(informe.generadoEn()));
            List<byte[]> contenidos = new ArrayList<>(total);
            for (int i = 0; i < total; i++) {
                Contenido c = paginas.get(i);
                c.linea(MARGEN, Y_TEXTO_PIE + 9, ANCHO - MARGEN, Y_TEXTO_PIE + 9, 0.4f, GRIS_LINEA);
                String pagina = "Página " + (i + 1) + " de " + total;
                float anchoPagina = GeneradorPdfCertificado.ancho(pagina, Fuente.NORMAL, 7);
                float maximoIzquierda = ANCHO_UTIL - anchoPagina - 12;
                String textoIzquierda = izquierda;
                if (GeneradorPdfCertificado.ancho(textoIzquierda, Fuente.NORMAL, 7) > maximoIzquierda) {
                    // El título completo ya está en la primera página; el pie solo lo resume.
                    textoIzquierda = partir(textoIzquierda, Fuente.NORMAL, 7, maximoIzquierda).get(0) + "…";
                }
                c.texto(textoIzquierda, Fuente.NORMAL, 7, MARGEN, Y_TEXTO_PIE, COLOR_SECUNDARIO);
                c.texto(pagina, Fuente.NORMAL, 7, ANCHO - MARGEN - anchoPagina, Y_TEXTO_PIE, COLOR_SECUNDARIO);
                contenidos.add(c.bytes());
            }
            return contenidos;
        }
    }

    // ──────────────────────────────────────────────────────────────────────────────
    // Texto
    // ──────────────────────────────────────────────────────────────────────────────

    /**
     * Deja el texto en caracteres de Windows-1252: los demás se escriben sin su tilde si al quitarla quedan en el
     * juego y, si no, como {@code ?}. Los tabuladores pasan a espacio y los retornos de carro a salto de línea; los
     * demás caracteres de control se quitan.
     */
    static String preparar(String texto) {
        if (texto == null) {
            return "";
        }
        CharsetEncoder encoder = WIN_ANSI.newEncoder();
        StringBuilder s = new StringBuilder(texto.length());
        texto.replace("\r\n", "\n").codePoints().forEach(cp -> {
            if (cp == '\t') {
                s.append(' ');
                return;
            }
            if (cp == '\r' || cp == '\n') {
                s.append('\n');
                return;
            }
            if (Character.isISOControl(cp)) {
                return;
            }
            String caracter = new String(Character.toChars(cp));
            if (encoder.canEncode(caracter)) {
                s.append(caracter);
                return;
            }
            String base = Normalizer.normalize(caracter, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
            s.append(!base.isEmpty() && encoder.canEncode(base) ? base : "?");
        });
        return s.toString();
    }

    // ──────────────────────────────────────────────────────────────────────────────
    // PDF
    // ──────────────────────────────────────────────────────────────────────────────

    private static byte[] armarDocumento(InformeResponse informe, List<byte[]> contenidos) {
        return armarDocumento(informe.titulo(), informe.generadoEn(), contenidos);
    }

    /**
     * Arma el archivo PDF con las páginas ya dibujadas. También lo usa {@link GeneradorPdfMemoriaHistorica}.
     *
     * @param titulo     título del documento (propiedades del PDF).
     * @param generadoEn fecha de creación.
     * @param contenidos operadores de cada página.
     */
    static byte[] armarDocumento(String titulo, LocalDateTime generadoEn, List<byte[]> contenidos) {
        int paginas = contenidos.size();
        int total = 5 + 2 * paginas;
        int[] posiciones = new int[total + 1];
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ascii(salida, "%PDF-1.4\n");
        salida.write(new byte[]{'%', (byte) 0xE2, (byte) 0xE3, (byte) 0xCF, (byte) 0xD3, '\n'}, 0, 6);

        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < paginas; i++) {
            kids.append(6 + 2 * i).append(" 0 R ");
        }
        objeto(salida, posiciones, 1, "<< /Type /Catalog /Pages 2 0 R >>");
        objeto(salida, posiciones, 2, "<< /Type /Pages /Count " + paginas + " /Kids [" + kids.toString().trim() + "] >>");
        objeto(salida, posiciones, 3, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>");
        objeto(salida, posiciones, 4,
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>");
        objeto(salida, posiciones, 5, "<< /Title " + textoUnicode(titulo) + " /Producer (SIGEA) /Creator (SIGEA)"
                + " /CreationDate (D:" + FECHA_PDF.format(generadoEn) + ") >>");
        for (int i = 0; i < paginas; i++) {
            int pagina = 6 + 2 * i;
            objeto(salida, posiciones, pagina, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + numero(ANCHO) + " "
                    + numero(ALTO) + "] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents " + (pagina + 1)
                    + " 0 R >>");
            byte[] datos = comprimir(contenidos.get(i));
            posiciones[pagina + 1] = salida.size();
            ascii(salida, (pagina + 1) + " 0 obj\n<< /Filter /FlateDecode /Length " + datos.length + " >>\nstream\n");
            salida.write(datos, 0, datos.length);
            ascii(salida, "\nendstream\nendobj\n");
        }
        int inicioXref = salida.size();
        StringBuilder xref = new StringBuilder("xref\n0 ").append(total + 1).append("\n0000000000 65535 f \n");
        for (int i = 1; i <= total; i++) {
            xref.append(String.format(Locale.ROOT, "%010d 00000 n \n", posiciones[i]));
        }
        xref.append("trailer\n<< /Size ").append(total + 1).append(" /Root 1 0 R /Info 5 0 R >>\nstartxref\n")
                .append(inicioXref).append("\n%%EOF\n");
        ascii(salida, xref.toString());
        return salida.toByteArray();
    }

    private static void objeto(ByteArrayOutputStream salida, int[] posiciones, int numero, String cuerpo) {
        posiciones[numero] = salida.size();
        ascii(salida, numero + " 0 obj\n" + cuerpo + "\nendobj\n");
    }

    private static void ascii(ByteArrayOutputStream salida, String s) {
        byte[] b = s.getBytes(StandardCharsets.US_ASCII);
        salida.write(b, 0, b.length);
    }

    private static byte[] comprimir(byte[] datos) {
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION);
        try {
            deflater.setInput(datos);
            deflater.finish();
            ByteArrayOutputStream salida = new ByteArrayOutputStream(Math.max(64, datos.length / 4));
            byte[] buffer = new byte[8192];
            while (!deflater.finished()) {
                int n = deflater.deflate(buffer);
                salida.write(buffer, 0, n);
            }
            return salida.toByteArray();
        } finally {
            deflater.end();
        }
    }

    private static String textoUnicode(String texto) {
        StringBuilder hex = new StringBuilder("<FEFF");
        for (byte b : (texto == null ? "" : texto).getBytes(StandardCharsets.UTF_16BE)) {
            hex.append(String.format("%02X", b & 0xFF));
        }
        return hex.append('>').toString();
    }

    private static String numero(float valor) {
        if (valor == Math.rint(valor)) {
            return Integer.toString((int) valor);
        }
        return String.format(Locale.ROOT, "%.2f", valor);
    }

    /** Operadores de una página. También lo usa {@link GeneradorPdfMemoriaHistorica}. */
    static final class Contenido {
        private final ByteArrayOutputStream salida = new ByteArrayOutputStream(4096);

        void texto(String texto, Fuente fuente, float tamano, float x, float y, String color) {
            if (texto.isEmpty()) {
                return;
            }
            ascii(salida, color + " rg BT /" + (fuente == Fuente.NEGRITA ? "F2" : "F1") + " " + numero(tamano)
                    + " Tf 1 0 0 1 " + numero(x) + " " + numero(y) + " Tm (");
            for (byte b : GeneradorPdfCertificado.codificar(texto)) {
                if (b == '(' || b == ')' || b == '\\') {
                    salida.write('\\');
                }
                salida.write(b);
            }
            ascii(salida, ") Tj ET\n");
        }

        void linea(float x1, float y1, float x2, float y2, float grosor, String color) {
            ascii(salida, color + " RG " + numero(grosor) + " w " + numero(x1) + " " + numero(y1) + " m " + numero(x2)
                    + " " + numero(y2) + " l S\n");
        }

        void relleno(float x, float y, float ancho, float alto, String color) {
            ascii(salida, color + " rg " + numero(x) + " " + numero(y) + " " + numero(ancho) + " " + numero(alto)
                    + " re f\n");
        }

        byte[] bytes() {
            return salida.toByteArray();
        }
    }

    /** Solo para pruebas: copia defensiva de los anchos. */
    static float[] anchos(Tabla tabla) {
        return Arrays.copyOf(tabla.anchos(), tabla.anchos().length);
    }
}
