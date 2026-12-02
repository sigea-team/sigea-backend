package com.sigea.demosigea_backend.service;

import com.sigea.demosigea_backend.dto.memoria.IndicadorResponse;
import com.sigea.demosigea_backend.dto.memoria.MemoriaHistoricaResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Inflater;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de {@link GeneradorPdfMemoriaHistorica} (HU-28, RF53).
 */
class GeneradorPdfMemoriaHistoricaTest {

    private static final Charset WIN_ANSI = Charset.forName("windows-1252");
    private static final LocalDateTime GENERADO = LocalDateTime.of(2026, 12, 2, 15, 30);

    private final GeneradorPdfMemoriaHistorica generador = new GeneradorPdfMemoriaHistorica();

    static final String CONTENIDO = """
            {"version":1,
             "evento":{"id":1,"nombre":"Congreso de Ingeniería","objetivo":"Divulgar investigación","tipoEvento":"Congreso",
                       "modalidad":"presencial","fechaInicio":"2026-11-18","fechaFin":"2026-11-20","semestre":"2026-2",
                       "estado":"cerrado","eventoBaseId":null,"eventoBaseNombre":null},
             "comiteOrganizador":[{"personaId":3,"nombre":"Ana Ruiz","correo":"ana@ufps.edu.co","rol":"coordinador_general",
                                   "activo":true,"fechaAsignacion":"2026-08-01","fechaRetiro":null}],
             "lineasTematicas":[{"id":1,"nombre":"Inteligencia artificial"}],
             "tiposActividad":[{"id":1,"nombre":"Taller"}],
             "presupuesto":{"rubros":[{"id":1,"nombre":"Refrigerios","cantidad":100,"valorUnitarioProyectado":5000,
                                       "totalProyectado":500000,"activo":true,"ejecutado":450000}],
                            "totalProyectado":500000,"aprobado":{"valor":480000,"fechaAprobacion":"2026-09-01"},
                            "totalEjecutado":450000},
             "convocatorias":[{"id":1,"titulo":"Convocatoria ponencias","propuestas":[
                 {"id":5,"titulo":"Visión por computador","estado":"ajustes","lineaTematica":"Inteligencia artificial",
                  "autores":[{"nombre":"Luis Ñáñez"}],"puntuacionPonderada":4.25,"clasificacion":"aprobada_con_ajustes",
                  "versionDefinitiva":2}]}],
             "conferencistas":[{"personaId":9,"nombre":"Carla Díaz","tipoParticipacion":"conferencista","tema":"IA"}],
             "agenda":{"actividades":[{"id":7,"nombre":"Taller de Python","tipoActividad":"Taller","fecha":"2026-11-19",
                       "horaInicio":"14:00:00","horaFin":"16:00:00","sala":"Aula 201","ponente":"Carla Díaz",
                       "estado":"programada","inscritos":30,"asistentes":25}]},
             "participantes":[{"inscripcionId":1,"nombre":"María Pérez","tipoDocumento":"CC","numeroDocumento":"1090123456",
                               "correo":"maria@ufps.edu.co","categoria":"estudiante","actividadesInscritas":2,
                               "actividadesAsistidas":1}],
             "asistencia":{"registros":25,"personasConAsistencia":25,"porQr":20,"manuales":5},
             "encuestas":[{"id":2,"titulo":"Satisfacción general","actividad":null,"anonima":true,"respuestas":12,
                           "preguntas":[{"texto":"¿Qué tan satisfecho quedó?","tipo":"escala","escalaMinima":1,
                                         "escalaMaxima":5,"respuestas":12,"promedio":4.5},
                                        {"texto":"Comentarios","tipo":"texto","textos":["Muy bueno"]}]}],
             "certificados":{"detalle":[{"id":4,"nombre":"María Pérez","numeroDocumento":"1090123456",
                             "tipo":"asistente","actividad":null,"fechaGeneracion":"2026-11-25T10:15:00"}]},
             "indicadores":[],
             "pendientesAlCierre":[{"codigo":"EVALUACIONES","cantidad":1,"descripcion":"Evaluaciones sin finalizar"}]}
            """;

    static MemoriaHistoricaResponse memoria(String contenido, List<IndicadorResponse> indicadores) {
        return new MemoriaHistoricaResponse(10L, 1L, "Congreso de Ingeniería", "2026-2",
                LocalDateTime.of(2026, 11, 27, 9, 0), 2L, "Jimmy Velandia", "Acta de cierre del congreso", null, false,
                indicadores, contenido);
    }

    private static List<String> paginas(byte[] pdf) {
        String crudo = new String(pdf, StandardCharsets.ISO_8859_1);
        Matcher m = Pattern.compile("/Length (\\d+) >>\nstream\n").matcher(crudo);
        List<String> paginas = new ArrayList<>();
        while (m.find()) {
            int largo = Integer.parseInt(m.group(1));
            byte[] datos = new byte[largo];
            System.arraycopy(pdf, m.end(), datos, 0, largo);
            Inflater inflater = new Inflater();
            inflater.setInput(datos);
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            try {
                while (!inflater.finished()) {
                    int n = inflater.inflate(buffer);
                    if (n == 0 && inflater.needsInput()) {
                        break;
                    }
                    salida.write(buffer, 0, n);
                }
            } catch (Exception e) {
                throw new IllegalStateException(e);
            } finally {
                inflater.end();
            }
            paginas.add(new String(salida.toByteArray(), WIN_ANSI));
        }
        return paginas;
    }

    private static String texto(List<String> paginas) {
        StringBuilder s = new StringBuilder();
        for (String pagina : paginas) {
            Matcher m = Pattern.compile("\\((.*?)(?<!\\\\)\\) Tj").matcher(pagina);
            while (m.find()) {
                s.append(m.group(1).replace("\\(", "(").replace("\\)", ")").replace("\\\\", "\\")).append('\n');
            }
        }
        return s.toString();
    }

    @Test
    @DisplayName("RF53: PDF válido con todas las secciones de la memoria y «Página X de Y»")
    void estructuraYSecciones() {
        byte[] pdf = generador.generar(memoria(CONTENIDO, List.of(new IndicadorResponse("TASA_ASISTENCIA",
                "Tasa de asistencia de los inscritos", new BigDecimal("82.50"), "%", GENERADO))), GENERADO);

        String crudo = new String(pdf, StandardCharsets.ISO_8859_1);
        assertTrue(crudo.startsWith("%PDF-1.4"));
        assertTrue(crudo.endsWith("%%EOF\n"));
        List<String> paginas = paginas(pdf);
        String t = texto(paginas);
        for (String esperado : List.of("Memoria histórica: Congreso de Ingeniería", "Datos del evento",
                "Indicadores al cierre", "Comité organizador", "Presupuesto", "Propuestas (1)",
                "Conferencistas y ponentes", "Agenda", "Participantes y asistencia", "Encuestas de satisfacción",
                "Certificados", "Pendientes confirmados al cierre")) {
            assertTrue(t.contains(esperado), "falta: " + esperado);
        }
        assertTrue(t.contains("18/11/2026 al 20/11/2026"));
        assertTrue(t.contains("27/11/2026 09:00 por Jimmy Velandia"));
        assertTrue(t.contains("82,5 %"));
        assertTrue(t.contains("$ 480.000"));
        assertTrue(t.contains("Coordinador general"));
        assertTrue(t.contains("Aprobada con ajustes"));
        assertTrue(t.contains("Luis Ñáñez"));
        assertTrue(t.contains("14:00–16:00"));
        assertTrue(t.contains("25 de 30"));
        assertTrue(t.contains("Promedio 4,5 (escala 1–5)"));
        assertTrue(t.contains("«Muy bueno»"));
        assertTrue(t.contains("25/11/2026 10:15"));
        assertTrue(t.contains("Página 1 de " + paginas.size()));
    }

    @Test
    @DisplayName("Sin indicadores en la respuesta usa los del contenido y las secciones vacías dicen que no hay datos")
    void contenidoVacio() {
        String t = texto(paginas(generador.generar(memoria("{}", List.of()), GENERADO)));

        assertTrue(t.contains("No se calcularon indicadores."));
        assertTrue(t.contains("El evento no recibió propuestas."));
        assertTrue(t.contains("El evento no tuvo actividades."));
        assertTrue(t.contains("El evento no tuvo inscritos."));
        assertTrue(t.contains("El evento no tuvo encuestas."));
        assertTrue(t.contains("No se generaron certificados para este evento."));
        assertFalse(t.contains("Pendientes confirmados al cierre"));
    }

    @Test
    @DisplayName("Muchos participantes: la tabla sigue en varias páginas y repite el encabezado")
    void variasPaginas() {
        StringBuilder participantes = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            if (i > 0) {
                participantes.append(',');
            }
            participantes.append("{\"inscripcionId\":").append(i).append(",\"nombre\":\"Participante ").append(i)
                    .append("\",\"correo\":\"p").append(i).append("@ufps.edu.co\",\"actividadesInscritas\":1,")
                    .append("\"actividadesAsistidas\":1}");
        }
        List<String> paginas = paginas(generador.generar(
                memoria("{\"participantes\":[" + participantes + "]}", List.of()), GENERADO));

        assertTrue(paginas.size() > 3);
        String ultima = texto(List.of(paginas.get(paginas.size() - 1)));
        assertTrue(ultima.contains("(continuación)"));
        assertTrue(texto(paginas).contains("Participante 199"));
        long encabezados = texto(paginas).lines().filter("Actividades asistidas"::equals).count();
        assertTrue(encabezados >= 3, "el encabezado de la tabla se repite en cada página");
        assertTrue(ultima.contains("Página " + paginas.size() + " de " + paginas.size()));
    }

    @Test
    @DisplayName("Nombre del archivo sin tildes ni espacios, con la fecha de generación")
    void nombreArchivo() {
        assertEquals("memoria-historica-congreso-de-ingenieria-2026-20261202-1530.pdf",
                GeneradorPdfMemoriaHistorica.nombreArchivo("Congreso de Ingeniería 2026", GENERADO));
        assertEquals("memoria-historica-evento-20261202-1530.pdf",
                GeneradorPdfMemoriaHistorica.nombreArchivo("¿?", GENERADO));
    }

    @Test
    @DisplayName("Formato de los indicadores igual al de la pantalla")
    void valorIndicador() {
        assertEquals("82,5 %", GeneradorPdfMemoriaHistorica.valorIndicador(new BigDecimal("82.50"), "%"));
        assertEquals("$ 1.250.000", GeneradorPdfMemoriaHistorica.valorIndicador(new BigDecimal("1250000"), "COP"));
        assertEquals("120", GeneradorPdfMemoriaHistorica.valorIndicador(new BigDecimal("120"), "personas"));
        assertEquals("No disponible", GeneradorPdfMemoriaHistorica.valorIndicador(null, "%"));
    }
}
