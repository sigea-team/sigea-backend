package com.sigea.demosigea_backend.service;

import com.sigea.demosigea_backend.service.GeneradorPdfCertificado.Fuente;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Inflater;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de {@link GeneradorPdfInforme} (HU-30, Criterio 3).
 */
class GeneradorPdfInformeTest {

    private static final Charset WIN_ANSI = Charset.forName("windows-1252");

    private final GeneradorPdfInforme generador = new GeneradorPdfInforme();

    /** Texto de cada página (contenido descomprimido, con los paréntesis de los Tj). */
    private static List<String> paginas(byte[] pdf) throws Exception {
        String crudo = new String(pdf, StandardCharsets.ISO_8859_1);
        Matcher m = Pattern.compile("/Length (\\d+) >>\nstream\n").matcher(crudo);
        List<String> paginas = new ArrayList<>();
        while (m.find()) {
            int inicio = m.end();
            int largo = Integer.parseInt(m.group(1));
            byte[] datos = new byte[largo];
            System.arraycopy(pdf, inicio, datos, 0, largo);
            Inflater inflater = new Inflater();
            inflater.setInput(datos);
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            while (!inflater.finished()) {
                int n = inflater.inflate(buffer);
                if (n == 0 && inflater.needsInput()) {
                    break;
                }
                salida.write(buffer, 0, n);
            }
            inflater.end();
            paginas.add(new String(salida.toByteArray(), WIN_ANSI));
        }
        return paginas;
    }

    /** Concatena el texto de los operadores Tj de la página. */
    private static String texto(String pagina) {
        StringBuilder s = new StringBuilder();
        Matcher m = Pattern.compile("\\((.*?)(?<!\\\\)\\) Tj").matcher(pagina);
        while (m.find()) {
            s.append(m.group(1).replace("\\(", "(").replace("\\)", ")").replace("\\\\", "\\")).append('\n');
        }
        return s.toString();
    }

    @Test
    @DisplayName("Criterio 3: PDF válido con encabezado, filtros, tabla, totales y pie")
    void estructura() throws Exception {
        byte[] pdf = generador.generar(InformesDePrueba.informe(List.of(
                InformesDePrueba.fila("Ana María Pérez", 2, "1500.50"),
                InformesDePrueba.fila("Luis Ñáñez", 3, "500"))));

        String crudo = new String(pdf, StandardCharsets.ISO_8859_1);
        assertTrue(crudo.startsWith("%PDF-1.4"));
        assertTrue(crudo.endsWith("%%EOF\n"));
        assertTrue(crudo.contains("/Count 1 "));
        String t = texto(paginas(pdf).get(0));
        for (String esperado : List.of("Asistencia a actividades", "Evento: ", "Congreso de Ingeniería (2026-2)",
                "Participante", "Ana María Pérez", "Luis Ñáñez", "10/11/2026", "08:00", "10/11/2026 08:05",
                "$ 1.500,50", "87,50 %", "Total", "$ 2.000,50", "Página 1 de 1")) {
            assertTrue(t.contains(esperado), esperado);
        }
    }

    @Test
    @DisplayName("Criterio 3: muchas filas ocupan varias páginas, con encabezados repetidos y todas las filas")
    void variasPaginas() throws Exception {
        byte[] pdf = generador.generar(InformesDePrueba.informe(150));
        List<String> paginas = paginas(pdf);

        assertTrue(paginas.size() > 1);
        assertTrue(new String(pdf, StandardCharsets.ISO_8859_1).contains("/Count " + paginas.size() + " "));
        StringBuilder todo = new StringBuilder();
        for (int i = 0; i < paginas.size(); i++) {
            String t = texto(paginas.get(i));
            assertTrue(t.contains("Participante\n"), "encabezado en la página " + (i + 1));
            assertTrue(t.contains("Página " + (i + 1) + " de " + paginas.size()));
            todo.append(t);
        }
        for (int i = 0; i < 150; i++) {
            assertTrue(todo.toString().contains("Participante " + i + "\n"), "fila " + i);
        }
    }

    @Test
    @DisplayName("Criterio 3: un texto muy largo no se recorta; si no cabe en una página continúa en la siguiente")
    void textoLargoCompleto() throws Exception {
        StringBuilder largo = new StringBuilder();
        for (int i = 0; i < 1500; i++) {
            largo.append("palabra").append(i).append(' ');
        }
        String unaPalabra = "x".repeat(400);
        byte[] pdf = generador.generar(InformesDePrueba.informe(List.of(
                InformesDePrueba.fila(largo.toString().trim(), 1, "1"),
                InformesDePrueba.fila(unaPalabra, 1, "1"))));

        StringBuilder todo = new StringBuilder();
        for (String p : paginas(pdf)) {
            todo.append(texto(p));
        }
        String t = todo.toString();
        for (int i = 0; i < 1500; i++) {
            assertTrue(t.contains("palabra" + i + " ") || t.contains("palabra" + i + "\n"), "palabra" + i);
        }
        assertTrue(t.replace("\n", "").contains(unaPalabra));
        assertTrue(paginas(pdf).size() > 1);
    }

    @Test
    @DisplayName("Partir líneas no pierde caracteres")
    void partirSinPerdida() {
        String texto = "Una línea normal\ncon salto y " + "y".repeat(200) + " fin";
        List<String> lineas = GeneradorPdfInforme.partir(texto, Fuente.NORMAL, 7.5f, 60);
        assertEquals(texto.replaceAll("\\s+", ""), String.join("", lineas).replaceAll("\\s+", ""));
        for (String linea : lineas) {
            assertTrue(GeneradorPdfCertificado.ancho(linea, Fuente.NORMAL, 7.5f) <= 60 || linea.length() == 1, linea);
        }
    }

    @Test
    @DisplayName("Caracteres fuera de Windows-1252: sin tilde si se puede, si no «?»")
    void preparar() {
        assertEquals("Zoë Orsi € ?\nb", GeneradorPdfInforme.preparar("Zoë Őrsi € 😀\r\nb\u0007"));
        assertEquals("a b", GeneradorPdfInforme.preparar("a\tb"));
    }

    @Test
    @DisplayName("Las columnas siempre suman el ancho útil, aun con muchas columnas")
    void anchos() {
        GeneradorPdfInforme.Tabla tabla = GeneradorPdfInforme.disponer(new String[]{"A", "B"},
                List.<String[]>of(new String[]{"x", "y"}), null);
        float suma = 0;
        for (float a : GeneradorPdfInforme.anchos(tabla)) {
            suma += a;
        }
        assertEquals(GeneradorPdfInforme.ANCHO - 72, suma, 0.5f);

        String[] muchos = new String[40];
        String[] valores = new String[40];
        for (int i = 0; i < 40; i++) {
            muchos[i] = "Encabezado " + i;
            valores[i] = "correo.largo." + i + "@universidad.example.edu.co";
        }
        GeneradorPdfInforme.Tabla ancha = GeneradorPdfInforme.disponer(muchos, List.<String[]>of(valores), null);
        suma = 0;
        for (float a : GeneradorPdfInforme.anchos(ancha)) {
            suma += a;
        }
        assertEquals(GeneradorPdfInforme.ANCHO - 72, suma, 0.5f);
        assertEquals(GeneradorPdfInforme.TAMANO_MINIMO, ancha.tamano(), 0.001f);
    }
}
