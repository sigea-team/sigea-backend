package com.sigea.demosigea_backend.service;

import com.sigea.demosigea_backend.dto.informe.InformeResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de {@link GeneradorExcelInforme} (HU-30, Criterio 3).
 */
class GeneradorExcelInformeTest {

    private final GeneradorExcelInforme generador = new GeneradorExcelInforme();

    private static Map<String, byte[]> descomprimir(byte[] xlsx) throws Exception {
        Map<String, byte[]> partes = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(xlsx))) {
            ZipEntry entrada;
            while ((entrada = zip.getNextEntry()) != null) {
                ByteArrayOutputStream salida = new ByteArrayOutputStream();
                zip.transferTo(salida);
                partes.put(entrada.getName(), salida.toByteArray());
            }
        }
        return partes;
    }

    private static Document xml(byte[] contenido) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        return f.newDocumentBuilder().parse(new ByteArrayInputStream(contenido));
    }

    /** Celda por referencia (A1, B2...). */
    private static Element celda(Document hoja, String ref) {
        NodeList celdas = hoja.getElementsByTagNameNS("*", "c");
        for (int i = 0; i < celdas.getLength(); i++) {
            Element c = (Element) celdas.item(i);
            if (ref.equals(c.getAttribute("r"))) {
                return c;
            }
        }
        throw new AssertionError("No existe la celda " + ref);
    }

    private static String texto(Element c) {
        return c.getElementsByTagNameNS("*", "t").item(0).getTextContent();
    }

    private static String valor(Element c) {
        return c.getElementsByTagNameNS("*", "v").item(0).getTextContent();
    }

    @Test
    @DisplayName("Criterio 3: paquete .xlsx válido con las hojas Informe y Parámetros")
    void estructura() throws Exception {
        Map<String, byte[]> partes = descomprimir(generador.generar(InformesDePrueba.informe(3)));

        for (String parte : List.of("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml",
                "xl/_rels/workbook.xml.rels", "xl/styles.xml", "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml",
                "docProps/core.xml", "docProps/app.xml")) {
            assertTrue(partes.containsKey(parte), parte);
            xml(partes.get(parte)); // bien formado
        }
        String libro = new String(partes.get("xl/workbook.xml"), StandardCharsets.UTF_8);
        assertTrue(libro.contains("name=\"Informe\""));
        assertTrue(libro.contains("name=\"Parámetros\""));
    }

    @Test
    @DisplayName("Criterio 3: encabezados, valores con su tipo de Excel, totales con fórmula y autofiltro")
    void valores() throws Exception {
        InformeResponse informe = InformesDePrueba.informe(List.of(
                InformesDePrueba.fila("Ana María Pérez", 2, "1500.50"),
                InformesDePrueba.fila("Luis Ñáñez", 3, "500")));
        Document hoja = xml(descomprimir(generador.generar(informe)).get("xl/worksheets/sheet1.xml"));

        assertEquals("Participante", texto(celda(hoja, "A1")));
        assertEquals("Ana María Pérez", texto(celda(hoja, "A2")));
        assertEquals("46336", valor(celda(hoja, "B2")), "10/11/2026 como número de serie de Excel");
        assertEquals(1.0 / 3, Double.parseDouble(valor(celda(hoja, "C2"))), 1e-12, "08:00");
        assertEquals(46336 + 8.0 / 24 + 5.0 / 1440, Double.parseDouble(valor(celda(hoja, "D2"))), 1e-9);
        assertEquals("2", valor(celda(hoja, "E2")));
        assertEquals("1500.50", valor(celda(hoja, "F2")));
        assertEquals("87.50", valor(celda(hoja, "G2")));

        Element total = celda(hoja, "E4");
        assertEquals("SUBTOTAL(9,E2:E3)", total.getElementsByTagNameNS("*", "f").item(0).getTextContent());
        assertEquals("5", valor(total));
        assertEquals("2000.50", valor(celda(hoja, "F4")));
        assertEquals("Total", texto(celda(hoja, "A4")));
        assertEquals("A1:G3", ((Element) hoja.getElementsByTagNameNS("*", "autoFilter").item(0)).getAttribute("ref"));
    }

    @Test
    @DisplayName("Criterio 3: el texto llega completo, con caracteres especiales escapados y sin caracteres inválidos en XML")
    void textoCompleto() throws Exception {
        String largo = "palabra ".repeat(3000).trim();
        String especial = "Zoë Őrsi «x» & <y> \"z\" € 😀\r\nsegunda\u0007línea";
        InformeResponse informe = InformesDePrueba.informe(List.of(
                InformesDePrueba.fila(largo, 1, "1"), InformesDePrueba.fila(especial, 1, "1")));
        Document hoja = xml(descomprimir(generador.generar(informe)).get("xl/worksheets/sheet1.xml"));

        assertEquals(largo, texto(celda(hoja, "A2")));
        assertEquals("Zoë Őrsi «x» & <y> \"z\" € 😀\nsegundalínea", texto(celda(hoja, "A3")));
    }

    @Test
    @DisplayName("Un valor que no cabe en una celda de Excel hace fallar la exportación en lugar de recortarlo")
    void celdaDemasiadoLarga() {
        InformeResponse informe = InformesDePrueba.informe(List.of(
                InformesDePrueba.fila("x".repeat(GeneradorExcelInforme.MAXIMO_CARACTERES_CELDA + 1), 1, "1")));
        assertThrows(IllegalArgumentException.class, () -> generador.generar(informe));
    }

    @Test
    @DisplayName("La hoja Parámetros lleva los filtros y la fecha de generación")
    void parametros() throws Exception {
        String hoja = new String(descomprimir(generador.generar(InformesDePrueba.informe(1)))
                .get("xl/worksheets/sheet2.xml"), StandardCharsets.UTF_8);
        assertTrue(hoja.contains("Congreso de Ingeniería (2026-2)"));
        assertTrue(hoja.contains("28/11/2026 11:14"));
    }

    @Test
    @DisplayName("Letras de columna")
    void columnas() {
        assertEquals("A", GeneradorExcelInforme.columna(0));
        assertEquals("Z", GeneradorExcelInforme.columna(25));
        assertEquals("AA", GeneradorExcelInforme.columna(26));
        assertEquals("AZ", GeneradorExcelInforme.columna(51));
    }
}
