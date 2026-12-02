package com.sigea.demosigea_backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.sigea.demosigea_backend.dto.memoria.IndicadorResponse;
import com.sigea.demosigea_backend.dto.memoria.MemoriaHistoricaResponse;
import com.sigea.demosigea_backend.service.GeneradorPdfCertificado.Fuente;
import com.sigea.demosigea_backend.service.GeneradorPdfInforme.Contenido;
import com.sigea.demosigea_backend.service.GeneradorPdfInforme.Tabla;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.sigea.demosigea_backend.service.GeneradorPdfInforme.ALTO;
import static com.sigea.demosigea_backend.service.GeneradorPdfInforme.ANCHO;
import static com.sigea.demosigea_backend.service.GeneradorPdfInforme.partir;
import static com.sigea.demosigea_backend.service.GeneradorPdfInforme.preparar;

/**
 * Documento PDF de la memoria histórica de un evento (HU-28, RF53, CU-32): la información consolidada en el cierre
 * formal, por secciones, en carta horizontal con «Página X de Y».
 * <p>
 * Se arma a partir de la foto guardada en {@code memorias_historicas.contenido} y de los indicadores del cierre, que
 * ya no cambian: descargarlo dos veces da el mismo contenido (solo cambia la fecha de generación del pie). Por eso no
 * se guarda el archivo ni se llena {@code archivo_url}: la memoria es inmutable y el PDF se genera al pedirlo.
 * </p>
 * <p>
 * Usa las mismas piezas que el PDF de los informes ({@link GeneradorPdfInforme}): tablas que reparten el ancho según el
 * contenido, encabezados repetidos al pasar de página y ningún texto recortado. Los caracteres fuera de
 * Windows-1252 pierden la tilde o salen como «?».
 * </p>
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
@Component
public class GeneradorPdfMemoriaHistorica {

    private static final float MARGEN = 36f;
    private static final float ANCHO_UTIL = ANCHO - 2 * MARGEN;
    private static final float Y_PIE = MARGEN;
    private static final float Y_TEXTO_PIE = 20f;
    private static final float RELLENO_X = 3f;
    private static final float RELLENO_Y = 2.6f;
    private static final float TAMANO_TEXTO = 8.5f;
    private static final float INTERLINEA_TEXTO = 11f;

    private static final String COLOR_INSTITUCIONAL = "0.667 0.098 0.086";
    private static final String COLOR_TEXTO = "0.13 0.13 0.13";
    private static final String COLOR_SECUNDARIO = "0.38 0.38 0.38";
    private static final String BLANCO = "1 1 1";
    private static final String GRIS_CEBRA = "0.965 0.965 0.965";
    private static final String GRIS_LINEA = "0.80 0.80 0.80";

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private static final Map<String, String> MODALIDADES = Map.of(
            "presencial", "Presencial", "virtual", "Virtual", "hibrida", "Híbrida", "hibrido", "Híbrida");
    private static final Map<String, String> ESTADOS_PROPUESTA = Map.of(
            "recibida", "Recibida", "en_evaluacion", "En evaluación", "aprobada", "Aprobada",
            "ajustes", "Aprobada con ajustes", "rechazada", "Rechazada");
    private static final Map<String, String> CLASIFICACIONES = Map.of(
            "aprobada", "Aceptada", "aprobada_con_ajustes", "Aceptada con modificaciones", "rechazada", "Rechazada");
    private static final Map<String, String> ESTADOS_ACTIVIDAD = Map.of(
            "programada", "Programada", "cancelada", "Cancelada", "por_programar", "Por programar");
    private static final Map<String, String> TIPOS_PREGUNTA = Map.of(
            "escala", "Escala", "opcion", "Opción", "texto", "Abierta");

    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * Genera el PDF de la memoria histórica.
     *
     * @param memoria    memoria consultada (con {@code contenido} en JSON).
     * @param generadoEn momento de la descarga, en hora de Colombia.
     * @return bytes del PDF.
     */
    public byte[] generar(MemoriaHistoricaResponse memoria, LocalDateTime generadoEn) {
        JsonNode c = leer(memoria.contenido());
        JsonNode evento = c.path("evento");
        String nombre = texto(evento, "nombre", memoria.nombre());
        String titulo = "Memoria histórica: " + (nombre == null ? "evento " + memoria.eventoId() : nombre);

        Documento d = new Documento(titulo, generadoEn);
        d.portada(titulo);

        // Resumen
        d.seccion("Datos del evento");
        List<String[]> datos = new ArrayList<>();
        datos.add(par("Tipo de evento", texto(evento, "tipoEvento", null)));
        datos.add(par("Fechas", rango(fecha(evento.path("fechaInicio")), fecha(evento.path("fechaFin")))));
        datos.add(par("Semestre", texto(evento, "semestre", memoria.semestre())));
        datos.add(par("Modalidad", etiqueta(MODALIDADES, texto(evento, "modalidad", null))));
        String base = texto(evento, "eventoBaseNombre", null);
        datos.add(par("Edición de", base != null ? base
                : evento.hasNonNull("eventoBaseId") ? "Evento " + evento.path("eventoBaseId").asText() : "Es el evento base"));
        datos.add(par("Cierre formal", (memoria.fechaConsolidacion() == null ? "—"
                : FECHA_HORA.format(memoria.fechaConsolidacion()))
                + (memoria.cerradaPor() != null ? " por " + memoria.cerradaPor() : "")));
        datos.add(par("Objetivo", texto(evento, "objetivo", null)));
        datos.add(par("Descripción", texto(evento, "descripcion", null)));
        d.datos(datos);
        if (memoria.resumen() != null && !memoria.resumen().isBlank()) {
            d.subtitulo("Resumen o acta de cierre");
            d.parrafo(memoria.resumen(), COLOR_TEXTO);
        }

        // Indicadores
        d.seccion("Indicadores al cierre");
        List<String[]> filasIndicadores = new ArrayList<>();
        List<IndicadorResponse> indicadores = memoria.indicadores();
        if (indicadores != null && !indicadores.isEmpty()) {
            for (IndicadorResponse i : indicadores) {
                filasIndicadores.add(new String[]{i.nombre(), valorIndicador(i.valor(), i.unidad()),
                        unidadVisible(i.unidad())});
            }
        } else {
            for (JsonNode i : c.path("indicadores")) {
                BigDecimal valor = i.hasNonNull("valor") ? i.path("valor").decimalValue() : null;
                String unidad = texto(i, "unidad", null);
                filasIndicadores.add(new String[]{texto(i, "nombre", "—"), valorIndicador(valor, unidad),
                        unidadVisible(unidad)});
            }
        }
        d.tabla(new String[]{"Indicador", "Valor", "Unidad"}, filasIndicadores, new boolean[]{false, true, false},
                "No se calcularon indicadores.");

        JsonNode pendientes = c.path("pendientesAlCierre");
        if (pendientes.isArray() && !pendientes.isEmpty()) {
            d.subtitulo("Pendientes confirmados al cierre");
            List<String[]> filas = new ArrayList<>();
            for (JsonNode p : pendientes) {
                filas.add(new String[]{texto(p, "descripcion", texto(p, "codigo", "—")), entero(p.path("cantidad"))});
            }
            d.tabla(new String[]{"Pendiente", "Cantidad"}, filas, new boolean[]{false, true}, null);
        }

        // Configuración
        d.seccion("Comité organizador");
        List<String[]> comite = new ArrayList<>();
        for (JsonNode m : c.path("comiteOrganizador")) {
            boolean activo = m.path("activo").asBoolean(true);
            String retiro = fecha(m.path("fechaRetiro"));
            comite.add(new String[]{texto(m, "nombre", "—"), humanizar(texto(m, "rol", null)),
                    texto(m, "correo", "—"), activo ? "Activo" : "Retirado" + (retiro.equals("—") ? "" : " " + retiro)});
        }
        d.tabla(new String[]{"Nombre", "Rol", "Correo", "Estado"}, comite, null,
                "No se registró comité organizador.");

        d.seccion("Líneas temáticas y tipos de actividad");
        d.datos(List.of(
                par("Líneas temáticas", nombres(c.path("lineasTematicas"), "Sin líneas temáticas")),
                par("Tipos de actividad", nombres(c.path("tiposActividad"), "Sin tipos de actividad"))));

        JsonNode presupuesto = c.path("presupuesto");
        d.seccion("Presupuesto");
        JsonNode aprobado = presupuesto.path("aprobado");
        d.datos(List.of(
                par("Proyectado", pesos(presupuesto.path("totalProyectado"))),
                par("Aprobado", aprobado.isObject() ? pesos(aprobado.path("valor"))
                        + (aprobado.hasNonNull("fechaAprobacion") ? " (" + fecha(aprobado.path("fechaAprobacion")) + ")" : "")
                        : "Sin presupuesto aprobado"),
                par("Ejecutado", pesos(presupuesto.path("totalEjecutado")))));
        List<String[]> rubros = new ArrayList<>();
        for (JsonNode r : presupuesto.path("rubros")) {
            rubros.add(new String[]{texto(r, "nombre", "—") + (r.path("activo").asBoolean(true) ? "" : " (inactivo)"),
                    entero(r.path("cantidad")), pesos(r.path("valorUnitarioProyectado")),
                    pesos(r.path("totalProyectado")), pesos(r.path("ejecutado"))});
        }
        d.tabla(new String[]{"Rubro", "Cantidad", "Valor unitario", "Proyectado", "Ejecutado"}, rubros,
                new boolean[]{false, true, true, true, true}, "No se registraron rubros.");

        // Propuestas y conferencistas
        List<String[]> propuestas = new ArrayList<>();
        for (JsonNode conv : c.path("convocatorias")) {
            String convocatoria = texto(conv, "titulo", "—");
            for (JsonNode p : conv.path("propuestas")) {
                String estado = etiqueta(ESTADOS_PROPUESTA, texto(p, "estado", null));
                String clasificacion = etiqueta(CLASIFICACIONES, texto(p, "clasificacion", null));
                StringBuilder resultado = new StringBuilder(estado);
                if (!clasificacion.equals("—") && !clasificacion.equals(estado)) {
                    resultado.append("\nClasificación: ").append(clasificacion);
                }
                if (p.hasNonNull("versionDefinitiva")) {
                    resultado.append("\nVersión definitiva ").append(p.path("versionDefinitiva").asText());
                }
                List<String> autores = new ArrayList<>();
                for (JsonNode a : p.path("autores")) {
                    autores.add(texto(a, "nombre", "—"));
                }
                propuestas.add(new String[]{texto(p, "titulo", "—"), texto(p, "lineaTematica", "Sin línea temática"),
                        autores.isEmpty() ? "—" : String.join(", ", autores), convocatoria,
                        decimal(p.path("puntuacionPonderada"), 2), resultado.toString()});
            }
        }
        d.seccion("Propuestas (" + propuestas.size() + ")");
        d.tabla(new String[]{"Propuesta", "Línea temática", "Autores", "Convocatoria", "Puntuación", "Resultado"},
                propuestas, new boolean[]{false, false, false, false, true, false}, "El evento no recibió propuestas.");

        d.seccion("Conferencistas y ponentes");
        List<String[]> conferencistas = new ArrayList<>();
        for (JsonNode p : c.path("conferencistas")) {
            conferencistas.add(new String[]{texto(p, "nombre", "—"), humanizar(texto(p, "tipoParticipacion", null)),
                    texto(p, "tema", "—")});
        }
        d.tabla(new String[]{"Nombre", "Participación", "Tema"}, conferencistas, null,
                "Sin conferencistas registrados.");

        // Agenda
        d.seccion("Agenda");
        List<String[]> agenda = new ArrayList<>();
        for (JsonNode a : c.path("agenda").path("actividades")) {
            String estado = texto(a, "estado", null);
            String asistencia = "programada".equals(estado)
                    ? entero(a.path("asistentes")) + " de " + entero(a.path("inscritos"))
                    : "—";
            String inicio = hora(a.path("horaInicio"));
            agenda.add(new String[]{fecha(a.path("fecha")),
                    inicio.equals("—") ? "—" : inicio + "–" + hora(a.path("horaFin")),
                    texto(a, "nombre", "—"), texto(a, "tipoActividad", "—"), texto(a, "sala", "—"),
                    texto(a, "ponente", "—"), etiqueta(ESTADOS_ACTIVIDAD, estado), asistencia});
        }
        d.tabla(new String[]{"Fecha", "Horario", "Actividad", "Tipo", "Sala", "Ponente", "Estado", "Asistentes"},
                agenda, new boolean[]{false, false, false, false, false, false, false, true},
                "El evento no tuvo actividades.");

        // Participantes y asistencia
        JsonNode participantes = c.path("participantes");
        JsonNode asistencia = c.path("asistencia");
        d.seccion("Participantes y asistencia");
        d.datos(List.of(
                par("Inscritos", Integer.toString(participantes.size())),
                par("Con asistencia", entero(asistencia.path("personasConAsistencia"))),
                par("Registros de asistencia", entero(asistencia.path("registros")) + " (con QR: "
                        + entero(asistencia.path("porQr")) + ", manuales: " + entero(asistencia.path("manuales")) + ")")));
        List<String[]> filasParticipantes = new ArrayList<>();
        for (JsonNode p : participantes) {
            String documento = String.join(" ", noVacios(texto(p, "tipoDocumento", null),
                    texto(p, "numeroDocumento", null)));
            filasParticipantes.add(new String[]{texto(p, "nombre", "—"), texto(p, "correo", "—"),
                    documento.isEmpty() ? "—" : documento, humanizar(texto(p, "categoria", null)),
                    entero(p.path("actividadesAsistidas")) + " de " + entero(p.path("actividadesInscritas"))});
        }
        d.tabla(new String[]{"Participante", "Correo", "Documento", "Categoría", "Actividades asistidas"},
                filasParticipantes, new boolean[]{false, false, false, false, true}, "El evento no tuvo inscritos.");

        // Encuestas
        d.seccion("Encuestas de satisfacción");
        JsonNode encuestas = c.path("encuestas");
        if (!encuestas.isArray() || encuestas.isEmpty()) {
            d.parrafo("El evento no tuvo encuestas.", COLOR_SECUNDARIO);
        }
        for (JsonNode e : encuestas) {
            d.subtitulo(texto(e, "titulo", "Encuesta"));
            d.parrafo((e.hasNonNull("actividad") ? "Actividad: " + e.path("actividad").asText()
                    : "Encuesta general del evento") + " · " + (e.path("anonima").asBoolean(false) ? "Anónima" : "Identificada")
                    + " · " + plural(e.path("respuestas").asLong(0), "respuesta"), COLOR_SECUNDARIO);
            List<String[]> preguntas = new ArrayList<>();
            for (JsonNode q : e.path("preguntas")) {
                preguntas.add(new String[]{texto(q, "texto", "—"), etiqueta(TIPOS_PREGUNTA, texto(q, "tipo", null)),
                        resultadoPregunta(q)});
            }
            d.tabla(new String[]{"Pregunta", "Tipo", "Resultado"}, preguntas, null, "Sin preguntas.");
        }

        // Certificados
        d.seccion("Certificados");
        List<String[]> certificados = new ArrayList<>();
        for (JsonNode ce : c.path("certificados").path("detalle")) {
            certificados.add(new String[]{texto(ce, "nombre", "—"), texto(ce, "numeroDocumento", "—"),
                    humanizar(texto(ce, "tipo", null)), texto(ce, "actividad", "Evento completo"),
                    fechaHora(ce.path("fechaGeneracion"))});
        }
        d.tabla(new String[]{"Persona", "Documento", "Tipo", "Actividad", "Generado"}, certificados, null,
                "No se generaron certificados para este evento.");

        return GeneradorPdfInforme.armarDocumento(titulo, generadoEn, d.cerrar());
    }

    /** Nombre del archivo: {@code memoria-historica-<evento>-<fecha>.pdf}, sin tildes ni espacios. */
    static String nombreArchivo(String evento, LocalDateTime generadoEn) {
        String base = java.text.Normalizer.normalize(evento == null ? "evento" : evento, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
        if (base.length() > 60) {
            base = base.substring(0, 60).replaceAll("-+$", "");
        }
        return "memoria-historica-" + (base.isEmpty() ? "evento" : base) + "-"
                + DateTimeFormatter.ofPattern("yyyyMMdd-HHmm").format(generadoEn) + ".pdf";
    }

    // ──────────────────────────────────────────────────────────────────────────────
    // Datos
    // ──────────────────────────────────────────────────────────────────────────────

    private JsonNode leer(String contenido) {
        if (contenido == null || contenido.isBlank()) {
            return MissingNode.getInstance();
        }
        try {
            return mapper.readTree(contenido);
        } catch (Exception e) {
            throw new IllegalStateException("La información consolidada de la memoria histórica no es un JSON válido", e);
        }
    }

    private static String[] par(String etiqueta, String valor) {
        return new String[]{etiqueta, valor == null || valor.isBlank() ? "—" : valor};
    }

    private static String texto(JsonNode nodo, String campo, String porDefecto) {
        JsonNode valor = nodo.path(campo);
        if (valor.isMissingNode() || valor.isNull()) {
            return porDefecto;
        }
        String s = valor.asText();
        return s.isBlank() ? porDefecto : s;
    }

    private static String etiqueta(Map<String, String> etiquetas, String valor) {
        if (valor == null) {
            return "—";
        }
        return etiquetas.getOrDefault(valor.toLowerCase(Locale.ROOT), humanizar(valor));
    }

    /** {@code coordinador_general} → «Coordinador general». */
    static String humanizar(String valor) {
        if (valor == null || valor.isBlank()) {
            return "—";
        }
        String s = valor.replace('_', ' ').trim();
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String nombres(JsonNode lista, String vacio) {
        List<String> nombres = new ArrayList<>();
        for (JsonNode n : lista) {
            String nombre = texto(n, "nombre", null);
            if (nombre != null) {
                nombres.add(nombre);
            }
        }
        return nombres.isEmpty() ? vacio : String.join(", ", nombres);
    }

    private static List<String> noVacios(String... valores) {
        List<String> lista = new ArrayList<>();
        for (String v : valores) {
            if (v != null && !v.isBlank()) {
                lista.add(v);
            }
        }
        return lista;
    }

    private static String fecha(JsonNode nodo) {
        if (nodo == null || !nodo.isTextual() || nodo.asText().length() < 10) {
            return "—";
        }
        try {
            return FECHA.format(LocalDate.parse(nodo.asText().substring(0, 10)));
        } catch (RuntimeException e) {
            return nodo.asText();
        }
    }

    private static String fechaHora(JsonNode nodo) {
        if (nodo == null || !nodo.isTextual()) {
            return "—";
        }
        try {
            return FECHA_HORA.format(LocalDateTime.parse(nodo.asText().trim().replace(' ', 'T')));
        } catch (RuntimeException e) {
            return fecha(nodo);
        }
    }

    private static String hora(JsonNode nodo) {
        if (nodo == null || !nodo.isTextual()) {
            return "—";
        }
        try {
            return HORA.format(LocalTime.parse(nodo.asText().trim()));
        } catch (RuntimeException e) {
            return nodo.asText();
        }
    }

    private static String rango(String inicio, String fin) {
        if ("—".equals(inicio)) {
            return "—";
        }
        return inicio.equals(fin) || "—".equals(fin) ? inicio : inicio + " al " + fin;
    }

    private static DecimalFormat formato(String patron) {
        DecimalFormatSymbols simbolos = new DecimalFormatSymbols(Locale.of("es", "CO"));
        simbolos.setGroupingSeparator('.');
        simbolos.setDecimalSeparator(',');
        DecimalFormat f = new DecimalFormat(patron, simbolos);
        f.setRoundingMode(RoundingMode.HALF_UP);
        return f;
    }

    private static String pesos(JsonNode nodo) {
        if (nodo == null || !nodo.isNumber() && !nodo.isTextual()) {
            return "—";
        }
        try {
            return pesos(new BigDecimal(nodo.asText()));
        } catch (NumberFormatException e) {
            return "—";
        }
    }

    static String pesos(BigDecimal valor) {
        return valor == null ? "—" : "$ " + formato("#,##0").format(valor);
    }

    private static String entero(JsonNode nodo) {
        if (nodo == null || !nodo.isNumber()) {
            return "0";
        }
        return formato("#,##0").format(nodo.decimalValue());
    }

    private static String decimal(JsonNode nodo, int decimales) {
        if (nodo == null || !nodo.isNumber()) {
            return "—";
        }
        return formato(decimales == 0 ? "#,##0" : "#,##0." + "#".repeat(decimales)).format(nodo.decimalValue());
    }

    /** Igual que el front: % con un decimal, COP en pesos y el resto con hasta dos decimales. */
    static String valorIndicador(BigDecimal valor, String unidad) {
        if (valor == null) {
            return "No disponible";
        }
        if ("%".equals(unidad)) {
            return formato("#,##0.#").format(valor) + " %";
        }
        if ("COP".equals(unidad)) {
            return pesos(valor);
        }
        return formato("#,##0.##").format(valor);
    }

    private static String unidadVisible(String unidad) {
        if (unidad == null || "%".equals(unidad)) {
            return "";
        }
        return "COP".equals(unidad) ? "pesos" : unidad;
    }

    private static String plural(long n, String palabra) {
        return n + " " + palabra + (n == 1 ? "" : "s");
    }

    private static String resultadoPregunta(JsonNode q) {
        String tipo = texto(q, "tipo", "");
        long respuestas = q.path("respuestas").asLong(0);
        switch (tipo) {
            case "escala" -> {
                return "Promedio " + decimal(q.path("promedio"), 2) + " (escala " + q.path("escalaMinima").asText("?")
                        + "–" + q.path("escalaMaxima").asText("?") + ") · " + plural(respuestas, "respuesta");
            }
            case "opcion" -> {
                List<String> opciones = new ArrayList<>();
                for (JsonNode o : q.path("opciones")) {
                    opciones.add(texto(o, "texto", "—") + ": " + o.path("respuestas").asLong(0));
                }
                return opciones.isEmpty() ? "Sin opciones" : String.join(" · ", opciones);
            }
            case "texto" -> {
                List<String> textos = new ArrayList<>();
                for (JsonNode t : q.path("textos")) {
                    textos.add("«" + t.asText() + "»");
                }
                return textos.isEmpty() ? "Sin respuestas abiertas." : String.join("\n", textos);
            }
            default -> {
                return plural(respuestas, "respuesta");
            }
        }
    }

    // ──────────────────────────────────────────────────────────────────────────────
    // Páginas
    // ──────────────────────────────────────────────────────────────────────────────

    /** Va llenando las páginas de arriba abajo: títulos, párrafos, pares etiqueta-valor y tablas. */
    private static final class Documento {
        private final String titulo;
        private final LocalDateTime generadoEn;
        private final List<Contenido> paginas = new ArrayList<>();
        private Contenido actual;
        private float y;

        Documento(String titulo, LocalDateTime generadoEn) {
            this.titulo = titulo;
            this.generadoEn = generadoEn;
        }

        void portada(String tituloDocumento) {
            actual = new Contenido();
            paginas.add(actual);
            float yy = ALTO - MARGEN - 8;
            actual.texto("Universidad Francisco de Paula Santander · SIGEA", Fuente.NEGRITA, 8, MARGEN, yy,
                    COLOR_INSTITUCIONAL);
            yy -= 20;
            for (String linea : partir(preparar(tituloDocumento), Fuente.NEGRITA, 15, ANCHO_UTIL)) {
                actual.texto(linea, Fuente.NEGRITA, 15, MARGEN, yy, COLOR_TEXTO);
                yy -= 18;
            }
            yy += 4;
            for (String linea : partir(preparar("Información consolidada en el cierre formal del evento. Documento de "
                    + "solo consulta: la memoria histórica no se puede modificar."), Fuente.NORMAL, TAMANO_TEXTO, ANCHO_UTIL)) {
                actual.texto(linea, Fuente.NORMAL, TAMANO_TEXTO, MARGEN, yy, COLOR_SECUNDARIO);
                yy -= INTERLINEA_TEXTO;
            }
            actual.texto(preparar("Generado el " + FECHA_HORA.format(generadoEn)), Fuente.NORMAL, 8, MARGEN, yy,
                    COLOR_SECUNDARIO);
            yy -= 6;
            actual.linea(MARGEN, yy, ANCHO - MARGEN, yy, 0.8f, COLOR_INSTITUCIONAL);
            y = yy - 6;
        }

        private void paginaSiguiente() {
            actual = new Contenido();
            paginas.add(actual);
            float yy = ALTO - MARGEN - 8;
            actual.texto(preparar(titulo + " (continuación)"), Fuente.NEGRITA, 9, MARGEN, yy, COLOR_INSTITUCIONAL);
            y = yy - 12;
        }

        /** Pasa de página si no quedan {@code alto} puntos. */
        private void reservar(float alto) {
            if (y - alto < Y_PIE) {
                paginaSiguiente();
            }
        }

        void seccion(String texto) {
            // El título no se queda solo al final de la página: se reserva espacio para algo de contenido.
            reservar(24 + 40);
            y -= 16;
            actual.texto(preparar(texto), Fuente.NEGRITA, 11, MARGEN, y, COLOR_INSTITUCIONAL);
            y -= 5;
            actual.linea(MARGEN, y, ANCHO - MARGEN, y, 0.5f, GRIS_LINEA);
            y -= 6;
        }

        void subtitulo(String texto) {
            List<String> lineas = partir(preparar(texto), Fuente.NEGRITA, 9, ANCHO_UTIL);
            reservar(lineas.size() * 11 + 6 + 30);
            y -= 6;
            for (String linea : lineas) {
                y -= 9;
                actual.texto(linea, Fuente.NEGRITA, 9, MARGEN, y, COLOR_TEXTO);
                y -= 2;
            }
            y -= 3;
        }

        void parrafo(String texto, String color) {
            for (String linea : partir(preparar(texto), Fuente.NORMAL, TAMANO_TEXTO, ANCHO_UTIL)) {
                reservar(INTERLINEA_TEXTO);
                y -= TAMANO_TEXTO;
                actual.texto(linea, Fuente.NORMAL, TAMANO_TEXTO, MARGEN, y, color);
                y -= INTERLINEA_TEXTO - TAMANO_TEXTO;
            }
            y -= 3;
        }

        /** Pares «Etiqueta: valor», con el valor partido en líneas a la derecha de la etiqueta. */
        void datos(List<String[]> pares) {
            float anchoEtiqueta = 0;
            for (String[] par : pares) {
                anchoEtiqueta = Math.max(anchoEtiqueta,
                        GeneradorPdfCertificado.ancho(preparar(par[0]) + ":", Fuente.NEGRITA, TAMANO_TEXTO));
            }
            anchoEtiqueta += 8;
            for (String[] par : pares) {
                List<String> valor = partir(preparar(par[1]), Fuente.NORMAL, TAMANO_TEXTO, ANCHO_UTIL - anchoEtiqueta);
                boolean primera = true;
                for (String linea : valor) {
                    reservar(INTERLINEA_TEXTO);
                    y -= TAMANO_TEXTO;
                    if (primera) {
                        actual.texto(preparar(par[0]) + ":", Fuente.NEGRITA, TAMANO_TEXTO, MARGEN, y, COLOR_TEXTO);
                        primera = false;
                    }
                    actual.texto(linea, Fuente.NORMAL, TAMANO_TEXTO, MARGEN + anchoEtiqueta, y, COLOR_TEXTO);
                    y -= INTERLINEA_TEXTO - TAMANO_TEXTO;
                }
            }
            y -= 4;
        }

        /**
         * Tabla con encabezado repetido en cada página. Una fila que no cabe pasa entera a la página siguiente; si ni
         * así cabe, se parte entre páginas. Sin filas, escribe {@code vacio}.
         */
        void tabla(String[] encabezados, List<String[]> filas, boolean[] derecha, String vacio) {
            if (filas.isEmpty()) {
                if (vacio != null) {
                    parrafo(vacio, COLOR_SECUNDARIO);
                }
                return;
            }
            String[] enc = new String[encabezados.length];
            for (int i = 0; i < enc.length; i++) {
                enc[i] = preparar(encabezados[i]);
            }
            List<String[]> celdas = new ArrayList<>(filas.size());
            for (String[] fila : filas) {
                String[] limpia = new String[fila.length];
                for (int i = 0; i < fila.length; i++) {
                    limpia[i] = preparar(fila[i] == null ? "—" : fila[i]);
                }
                celdas.add(limpia);
            }
            boolean[] alinear = derecha != null ? derecha : new boolean[enc.length];
            Tabla tabla = GeneradorPdfInforme.disponer(enc, celdas, null);
            TablaEnCurso t = new TablaEnCurso(tabla, enc, alinear);

            List<List<String>> lineasEncabezado = t.lineas(enc, Fuente.NEGRITA);
            float altoEncabezado = t.alto(maximo(lineasEncabezado));
            // El encabezado va con al menos la primera fila (o parte de ella).
            reservar(altoEncabezado + t.alto(1));
            t.encabezado();
            int f = 0;
            for (Iterator<String[]> it = celdas.iterator(); it.hasNext(); f++) {
                t.fila(it.next(), f % 2 == 1 ? GRIS_CEBRA : null);
            }
            y -= 6;
        }

        /** Estado de una tabla mientras se dibuja (para repetir el encabezado al cambiar de página). */
        private final class TablaEnCurso {
            private final Tabla tabla;
            private final String[] encabezados;
            private final boolean[] derecha;
            private boolean paginaConFilas;

            TablaEnCurso(Tabla tabla, String[] encabezados, boolean[] derecha) {
                this.tabla = tabla;
                this.encabezados = encabezados;
                this.derecha = derecha;
            }

            void encabezado() {
                List<List<String>> lineas = lineas(encabezados, Fuente.NEGRITA);
                float alto = alto(maximo(lineas));
                dibujar(lineas, 0, maximo(lineas), alto, COLOR_INSTITUCIONAL, Fuente.NEGRITA, BLANCO);
                y -= alto;
                paginaConFilas = false;
            }

            private void siguiente() {
                paginaSiguiente();
                encabezado();
            }

            void fila(String[] celdas, String fondo) {
                List<List<String>> lineas = lineas(celdas, Fuente.NORMAL);
                int total = maximo(lineas);
                int desde = 0;
                while (desde < total) {
                    int pendientes = total - desde;
                    float disponible = y - Y_PIE;
                    if (alto(pendientes) <= disponible) {
                        dibujar(lineas, desde, total, alto(pendientes), fondo, Fuente.NORMAL, COLOR_TEXTO);
                        y -= alto(pendientes);
                        paginaConFilas = true;
                        return;
                    }
                    if (paginaConFilas && desde == 0 && alto(pendientes) <= cuerpoPaginaSiguiente()) {
                        siguiente();
                        continue;
                    }
                    int caben = (int) Math.floor((disponible - 2 * RELLENO_Y) / tabla.interlineado());
                    if (caben < 1) {
                        siguiente();
                        continue;
                    }
                    dibujar(lineas, desde, desde + caben, alto(caben), fondo, Fuente.NORMAL, COLOR_TEXTO);
                    desde += caben;
                    siguiente();
                }
            }

            private float cuerpoPaginaSiguiente() {
                return (ALTO - MARGEN - 20) - alto(maximo(lineas(encabezados, Fuente.NEGRITA))) - Y_PIE;
            }

            List<List<String>> lineas(String[] celdas, Fuente fuente) {
                List<List<String>> lineas = new ArrayList<>(celdas.length);
                for (int i = 0; i < celdas.length; i++) {
                    lineas.add(partir(celdas[i], fuente, tabla.tamano(), tabla.anchos()[i] - 2 * RELLENO_X));
                }
                return lineas;
            }

            float alto(int lineas) {
                return lineas * tabla.interlineado() + 2 * RELLENO_Y;
            }

            private void dibujar(List<List<String>> lineas, int desde, int hasta, float alto, String fondo,
                                 Fuente fuente, String color) {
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
        }

        private static int maximo(List<List<String>> lineas) {
            int m = 1;
            for (List<String> l : lineas) {
                m = Math.max(m, l.size());
            }
            return m;
        }

        /** Agrega el pie a cada página y devuelve los contenidos. */
        List<byte[]> cerrar() {
            int total = paginas.size();
            String izquierda = preparar("SIGEA · " + titulo + " · Generado el " + FECHA_HORA.format(generadoEn));
            List<byte[]> contenidos = new ArrayList<>(total);
            for (int i = 0; i < total; i++) {
                Contenido c = paginas.get(i);
                c.linea(MARGEN, Y_TEXTO_PIE + 9, ANCHO - MARGEN, Y_TEXTO_PIE + 9, 0.4f, GRIS_LINEA);
                String pagina = "Página " + (i + 1) + " de " + total;
                float anchoPagina = GeneradorPdfCertificado.ancho(pagina, Fuente.NORMAL, 7);
                float maximoIzquierda = ANCHO_UTIL - anchoPagina - 12;
                String textoIzquierda = izquierda;
                if (GeneradorPdfCertificado.ancho(textoIzquierda, Fuente.NORMAL, 7) > maximoIzquierda) {
                    textoIzquierda = partir(textoIzquierda, Fuente.NORMAL, 7, maximoIzquierda).get(0) + "…";
                }
                c.texto(textoIzquierda, Fuente.NORMAL, 7, MARGEN, Y_TEXTO_PIE, COLOR_SECUNDARIO);
                c.texto(pagina, Fuente.NORMAL, 7, ANCHO - MARGEN - anchoPagina, Y_TEXTO_PIE, COLOR_SECUNDARIO);
                contenidos.add(c.bytes());
            }
            return contenidos;
        }
    }
}
