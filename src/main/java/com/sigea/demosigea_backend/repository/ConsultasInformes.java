package com.sigea.demosigea_backend.repository;

import com.sigea.demosigea_backend.dto.informe.ColumnaInformeResponse;
import com.sigea.demosigea_backend.model.TipoDatoInforme;
import com.sigea.demosigea_backend.model.TipoInforme;
import com.sigea.demosigea_backend.util.ZonaHoraria;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Columnas y SQL de cada tipo de informe parametrizable (HU-30, RF52).
 * <p>
 * Cada consulta devuelve una columna por cada {@link ColumnaInformeResponse} de su definición, en el mismo orden, y
 * se arma solo con los filtros que llegaron ({@link #construir}): así no se envían parámetros nulos, cuyo tipo
 * PostgreSQL no puede deducir. Los valores de los filtros siempre van como parámetros con nombre, nunca dentro del
 * texto del SQL.
 * </p>
 * <ul>
 *   <li>El evento, el semestre y el tipo de evento se filtran sobre {@code eventos e}, que está en todas las
 *       consultas.</li>
 *   <li>El rango de fechas se aplica a la fecha de referencia de cada tipo ({@link TipoInforme#getCampoFecha()}),
 *       inclusive en ambos extremos. En el presupuesto por rubro limita los gastos que se suman, no los rubros.</li>
 *   <li>Los conteos de inscritos y asistentes por actividad usan las mismas reglas del dashboard (HU-29): solo cuentan
 *       inscripciones al evento del mismo evento.</li>
 *   <li>Los indicadores por evento usan el SQL del dashboard y del cierre formal
 *       ({@link ConsultasIndicadoresEvento#CALCULO}), así que muestran las mismas cifras.</li>
 * </ul>
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
public final class ConsultasInformes {

    /** Dónde van las condiciones de evento, semestre, tipo de evento y tipo de actividad. */
    static final String MARCA_FILTROS = "/*FILTROS*/";
    /** Dónde van las condiciones del rango cuando no limitan las filas sino una subconsulta. */
    static final String MARCA_FILTRO_FECHA = "/*FILTRO_FECHA*/";

    /** Cómo se aplica el rango de fechas. */
    enum ModoFecha {
        /** Columna {@code DATE}: {@code fecha BETWEEN desde AND hasta}. */
        DIA,
        /** Columna {@code TIMESTAMP}: desde el inicio del primer día hasta antes del día siguiente al último. */
        MOMENTO,
        /** Eventos cuyas fechas se cruzan con el rango. */
        EVENTO
    }

    /**
     * Filtros ya validados.
     *
     * @param tipo          tipo de informe.
     * @param eventoId      evento o null.
     * @param semestre      semestre o null.
     * @param tipoEventoId  tipo de evento o null.
     * @param fechaDesde    inicio del rango o null.
     * @param fechaHasta    fin del rango o null.
     * @param tipoActividad nombre del tipo de actividad o null.
     */
    public record Criterios(TipoInforme tipo, Long eventoId, String semestre, Long tipoEventoId,
                            LocalDate fechaDesde, LocalDate fechaHasta, String tipoActividad) {
    }

    /**
     * Consulta lista para ejecutar.
     *
     * @param sql        SQL nativo.
     * @param parametros valores de los parámetros con nombre.
     */
    public record Consulta(String sql, Map<String, Object> parametros) {
    }

    private record Definicion(List<ColumnaInformeResponse> columnas, String sql, String orden, ModoFecha modoFecha,
                              String expresionFecha, String expresionTipoActividad) {
    }

    /**
     * Hora de registro de la asistencia en hora de Colombia: se guarda con la hora del servidor (UTC en Railway), así
     * que se convierte para mostrarla y para filtrar por días de Colombia.
     */
    private static final String REGISTRO_ASISTENCIA = ZonaHoraria.sqlAColombia("s.fecha_hora_registro");

    private static final String EVENTO = "e.nombre";
    private static final String SEMESTRE = "e.semestre";

    private static final String CATEGORIA = """
            CASE i.categoria_participante WHEN 'estudiante' THEN 'Estudiante' WHEN 'egresado' THEN 'Egresado'
                 WHEN 'docente' THEN 'Docente' WHEN 'particular' THEN 'Particular'
                 ELSE i.categoria_participante END""";

    private static final Map<TipoInforme, Definicion> DEFINICIONES = new EnumMap<>(TipoInforme.class);

    static {
        DEFINICIONES.put(TipoInforme.INSCRIPCIONES, new Definicion(
                columnas(texto("evento", "Evento"), texto("semestre", "Semestre"),
                        texto("participante", "Participante"), texto("tipoDocumento", "Tipo de documento"),
                        texto("numeroDocumento", "Número de documento"), texto("correo", "Correo"),
                        texto("categoria", "Categoría"), col("fechaInscripcion", "Fecha de inscripción", TipoDatoInforme.FECHA_HORA),
                        col("actividadesInscritas", "Actividades inscritas", TipoDatoInforme.ENTERO),
                        col("actividadesAsistidas", "Actividades asistidas", TipoDatoInforme.ENTERO)),
                """
                SELECT %s, %s, p.nombres || ' ' || p.apellidos, p.tipo_documento, p.numero_documento, p.correo,
                       %s, i.fecha_inscripcion,
                       (SELECT COUNT(*) FROM inscripciones_actividad ia WHERE ia.inscripcion_id = i.inscripcion_id),
                       (SELECT COUNT(*) FROM asistencias s WHERE s.inscripcion_id = i.inscripcion_id)
                FROM inscripciones_evento i
                JOIN eventos e ON e.evento_id = i.evento_id
                JOIN personas p ON p.persona_id = i.persona_id
                WHERE 1 = 1 /*FILTROS*/
                """.formatted(EVENTO, SEMESTRE, CATEGORIA),
                "e.fecha_inicio, e.evento_id, p.apellidos, p.nombres, i.inscripcion_id",
                ModoFecha.MOMENTO, "i.fecha_inscripcion", null));

        DEFINICIONES.put(TipoInforme.ASISTENCIA, new Definicion(
                columnas(texto("evento", "Evento"), texto("semestre", "Semestre"),
                        texto("actividad", "Actividad"), texto("tipoActividad", "Tipo de actividad"),
                        col("fechaActividad", "Fecha de la actividad", TipoDatoInforme.FECHA),
                        col("horaInicio", "Hora de inicio", TipoDatoInforme.HORA),
                        texto("participante", "Participante"), texto("tipoDocumento", "Tipo de documento"),
                        texto("numeroDocumento", "Número de documento"), texto("categoria", "Categoría"),
                        texto("metodo", "Método de registro"),
                        col("fechaRegistro", "Fecha y hora de registro", TipoDatoInforme.FECHA_HORA)),
                """
                SELECT %s, %s, a.nombre, ta.nombre, a.fecha, a.hora_inicio,
                       p.nombres || ' ' || p.apellidos, p.tipo_documento, p.numero_documento, %s,
                       CASE s.metodo_registro WHEN 'qr' THEN 'Código QR' WHEN 'manual' THEN 'Manual'
                            ELSE s.metodo_registro END,
                       %s
                FROM asistencias s
                JOIN inscripciones_evento i ON i.inscripcion_id = s.inscripcion_id
                JOIN eventos e ON e.evento_id = i.evento_id
                JOIN personas p ON p.persona_id = i.persona_id
                LEFT JOIN actividades a ON a.actividad_id = s.actividad_id
                LEFT JOIN tipos_actividad ta ON ta.tipo_actividad_id = a.tipo_actividad_id
                WHERE 1 = 1 /*FILTROS*/
                """.formatted(EVENTO, SEMESTRE, CATEGORIA, REGISTRO_ASISTENCIA),
                "e.fecha_inicio, e.evento_id, a.fecha NULLS LAST, a.hora_inicio NULLS LAST, a.nombre, "
                        + "p.apellidos, p.nombres, s.asistencia_id",
                ModoFecha.MOMENTO, REGISTRO_ASISTENCIA, "ta.nombre"));

        DEFINICIONES.put(TipoInforme.ACTIVIDADES, new Definicion(
                columnas(texto("evento", "Evento"), texto("semestre", "Semestre"),
                        texto("actividad", "Actividad"), texto("tipoActividad", "Tipo de actividad"),
                        texto("lineaTematica", "Línea temática"), col("fecha", "Fecha", TipoDatoInforme.FECHA),
                        col("horaInicio", "Hora de inicio", TipoDatoInforme.HORA),
                        col("horaFin", "Hora de fin", TipoDatoInforme.HORA),
                        col("duracionMinutos", "Duración (min)", TipoDatoInforme.ENTERO),
                        texto("sala", "Sala"), texto("ponente", "Ponente"), texto("modalidad", "Modalidad"),
                        texto("estado", "Estado"), sumable("inscritos", "Inscritos", TipoDatoInforme.ENTERO),
                        sumable("asistentes", "Asistentes", TipoDatoInforme.ENTERO),
                        col("tasaAsistencia", "Tasa de asistencia", TipoDatoInforme.PORCENTAJE)),
                """
                SELECT %s, %s, a.nombre, ta.nombre, lt.nombre, a.fecha, a.hora_inicio, a.hora_fin,
                       COALESCE(a.duracion_minutos,
                                CAST(EXTRACT(EPOCH FROM (a.hora_fin - a.hora_inicio)) / 60 AS INTEGER)),
                       sa.nombre, pp.nombres || ' ' || pp.apellidos,
                       CASE a.modalidad WHEN 'presencial' THEN 'Presencial' WHEN 'virtual' THEN 'Virtual'
                            WHEN 'hibrida' THEN 'Híbrida' ELSE a.modalidad END,
                       CASE a.estado WHEN 'programada' THEN 'Programada' WHEN 'por_programar' THEN 'Por programar'
                            WHEN 'cancelada' THEN 'Cancelada' ELSE a.estado END,
                       c.inscritos, c.asistentes,
                       CASE WHEN c.inscritos = 0 THEN NULL ELSE ROUND(100.0 * c.asistentes / c.inscritos, 2) END
                FROM actividades a
                JOIN eventos e ON e.evento_id = a.evento_id
                JOIN tipos_actividad ta ON ta.tipo_actividad_id = a.tipo_actividad_id
                LEFT JOIN lineas_tematicas lt ON lt.linea_tematica_id = a.linea_tematica_id
                LEFT JOIN salas sa ON sa.sala_id = a.sala_id
                LEFT JOIN personas pp ON pp.persona_id = a.ponente_id
                CROSS JOIN LATERAL (
                    SELECT (SELECT COUNT(*) FROM inscripciones_actividad ia
                            JOIN inscripciones_evento ie ON ie.inscripcion_id = ia.inscripcion_id
                                 AND ie.evento_id = a.evento_id
                            WHERE ia.actividad_id = a.actividad_id) AS inscritos,
                           (SELECT COUNT(*) FROM asistencias s
                            JOIN inscripciones_evento ie ON ie.inscripcion_id = s.inscripcion_id
                                 AND ie.evento_id = a.evento_id
                            WHERE s.actividad_id = a.actividad_id) AS asistentes
                ) c
                WHERE 1 = 1 /*FILTROS*/
                """.formatted(EVENTO, SEMESTRE),
                "e.fecha_inicio, e.evento_id, a.fecha NULLS LAST, a.hora_inicio NULLS LAST, a.nombre, a.actividad_id",
                ModoFecha.DIA, "a.fecha", "ta.nombre"));

        DEFINICIONES.put(TipoInforme.PROPUESTAS, new Definicion(
                columnas(texto("evento", "Evento"), texto("semestre", "Semestre"),
                        texto("convocatoria", "Convocatoria"), texto("propuesta", "Propuesta"),
                        texto("autores", "Autores"), texto("lineaTematica", "Línea temática"),
                        texto("estado", "Estado"), col("fechaEnvio", "Fecha de envío", TipoDatoInforme.FECHA_HORA),
                        col("evaluacionesAsignadas", "Evaluaciones asignadas", TipoDatoInforme.ENTERO),
                        col("evaluacionesCompletadas", "Evaluaciones completadas", TipoDatoInforme.ENTERO),
                        col("puntuacion", "Puntuación", TipoDatoInforme.DECIMAL),
                        texto("clasificacion", "Clasificación aplicada")),
                """
                SELECT %s, %s, c.titulo, pr.titulo,
                       (SELECT string_agg(pe.nombres || ' ' || pe.apellidos, '; ' ORDER BY pa.orden, pe.persona_id)
                        FROM propuestas_autores pa JOIN personas pe ON pe.persona_id = pa.persona_id
                        WHERE pa.propuesta_id = pr.propuesta_id),
                       lt.nombre,
                       CASE pr.estado WHEN 'recibida' THEN 'Recibida' WHEN 'en_evaluacion' THEN 'En evaluación'
                            WHEN 'aprobada' THEN 'Aprobada' WHEN 'ajustes' THEN 'Aprobada con ajustes'
                            WHEN 'rechazada' THEN 'Rechazada' ELSE pr.estado END,
                       pr.fecha_envio,
                       (SELECT COUNT(*) FROM asignaciones_evaluacion ae WHERE ae.propuesta_id = pr.propuesta_id),
                       (SELECT COUNT(*) FROM asignaciones_evaluacion ae
                        WHERE ae.propuesta_id = pr.propuesta_id AND ae.estado = 'completada'),
                       r.puntuacion_ponderada,
                       CASE WHEN r.fecha_clasificacion IS NULL THEN NULL
                            WHEN r.clasificacion = 'aprobada' THEN 'Aceptada'
                            WHEN r.clasificacion = 'aprobada_con_ajustes' THEN 'Aceptada con modificaciones'
                            WHEN r.clasificacion = 'rechazada' THEN 'Rechazada' ELSE r.clasificacion END
                FROM propuestas pr
                JOIN convocatorias c ON c.convocatoria_id = pr.convocatoria_id
                JOIN eventos e ON e.evento_id = c.evento_id
                LEFT JOIN lineas_tematicas lt ON lt.linea_tematica_id = pr.linea_tematica_id
                LEFT JOIN resultados_evaluacion r ON r.propuesta_id = pr.propuesta_id
                WHERE 1 = 1 /*FILTROS*/
                """.formatted(EVENTO, SEMESTRE),
                "e.fecha_inicio, e.evento_id, c.convocatoria_id, pr.fecha_envio, pr.propuesta_id",
                ModoFecha.MOMENTO, "pr.fecha_envio", null));

        DEFINICIONES.put(TipoInforme.EVALUACIONES, new Definicion(
                columnas(texto("evento", "Evento"), texto("semestre", "Semestre"),
                        texto("convocatoria", "Convocatoria"), texto("propuesta", "Propuesta"),
                        texto("evaluador", "Evaluador"), texto("areaExperticia", "Área de experticia"),
                        col("fechaAsignacion", "Fecha de asignación", TipoDatoInforme.FECHA_HORA),
                        texto("estado", "Estado"),
                        col("criteriosCalificados", "Criterios calificados", TipoDatoInforme.ENTERO),
                        col("criteriosRubrica", "Criterios de la rúbrica", TipoDatoInforme.ENTERO),
                        col("ultimaCalificacion", "Última calificación", TipoDatoInforme.FECHA_HORA)),
                """
                SELECT %s, %s, c.titulo, pr.titulo, pv.nombres || ' ' || pv.apellidos, ce.area_experticia,
                       ae.fecha_asignacion,
                       CASE ae.estado WHEN 'pendiente' THEN 'Pendiente' WHEN 'en_proceso' THEN 'En proceso'
                            WHEN 'completada' THEN 'Completada' ELSE ae.estado END,
                       (SELECT COUNT(*) FROM evaluaciones ev
                        JOIN criterios_rubrica cr ON cr.criterio_id = ev.criterio_id
                        JOIN rubricas_evaluacion ru ON ru.rubrica_id = cr.rubrica_id AND ru.activo = TRUE
                        WHERE ev.asignacion_id = ae.asignacion_id AND ev.calificacion IS NOT NULL),
                       (SELECT COUNT(*) FROM criterios_rubrica cr
                        JOIN rubricas_evaluacion ru ON ru.rubrica_id = cr.rubrica_id AND ru.activo = TRUE
                        WHERE ru.convocatoria_id = c.convocatoria_id),
                       (SELECT MAX(ev.fecha_evaluacion) FROM evaluaciones ev WHERE ev.asignacion_id = ae.asignacion_id)
                FROM asignaciones_evaluacion ae
                JOIN propuestas pr ON pr.propuesta_id = ae.propuesta_id
                JOIN convocatorias c ON c.convocatoria_id = pr.convocatoria_id
                JOIN eventos e ON e.evento_id = c.evento_id
                JOIN comites_evaluadores ce ON ce.comite_evaluador_id = ae.comite_evaluador_id
                JOIN personas pv ON pv.persona_id = ce.persona_id
                WHERE 1 = 1 /*FILTROS*/
                """.formatted(EVENTO, SEMESTRE),
                "e.fecha_inicio, e.evento_id, c.convocatoria_id, pr.propuesta_id, pv.apellidos, pv.nombres, "
                        + "ae.asignacion_id",
                ModoFecha.MOMENTO, "ae.fecha_asignacion", null));

        DEFINICIONES.put(TipoInforme.PRESUPUESTO, new Definicion(
                columnas(texto("evento", "Evento"), texto("semestre", "Semestre"),
                        texto("rubro", "Rubro"), texto("estado", "Estado"),
                        col("cantidad", "Cantidad", TipoDatoInforme.DECIMAL),
                        col("valorUnitario", "Valor unitario proyectado", TipoDatoInforme.MONEDA),
                        sumable("proyectado", "Valor proyectado", TipoDatoInforme.MONEDA),
                        sumable("gastos", "Gastos registrados", TipoDatoInforme.ENTERO),
                        sumable("ejecutado", "Valor ejecutado", TipoDatoInforme.MONEDA),
                        sumable("saldo", "Saldo", TipoDatoInforme.MONEDA),
                        col("ejecucion", "Ejecución", TipoDatoInforme.PORCENTAJE)),
                """
                SELECT %s, %s, r.nombre, CASE WHEN r.activo THEN 'Activo' ELSE 'Inactivo' END,
                       r.cantidad, r.valor_unitario_proyectado, r.cantidad * r.valor_unitario_proyectado,
                       g.gastos, g.ejecutado, r.cantidad * r.valor_unitario_proyectado - g.ejecutado,
                       CASE WHEN r.cantidad * r.valor_unitario_proyectado = 0 THEN NULL
                            ELSE ROUND(100.0 * g.ejecutado / (r.cantidad * r.valor_unitario_proyectado), 2) END
                FROM rubros_presupuestales r
                JOIN eventos e ON e.evento_id = r.evento_id
                CROSS JOIN LATERAL (
                    SELECT COUNT(*) AS gastos, COALESCE(SUM(gx.valor), 0) AS ejecutado
                    FROM gastos_ejecutados gx
                    WHERE gx.rubro_id = r.rubro_id /*FILTRO_FECHA*/
                ) g
                WHERE 1 = 1 /*FILTROS*/
                """.formatted(EVENTO, SEMESTRE),
                "e.fecha_inicio, e.evento_id, r.activo DESC, r.rubro_id",
                ModoFecha.DIA, "gx.fecha_gasto", null));

        DEFINICIONES.put(TipoInforme.GASTOS, new Definicion(
                columnas(texto("evento", "Evento"), texto("semestre", "Semestre"),
                        texto("rubro", "Rubro"), texto("descripcion", "Descripción"),
                        col("fechaGasto", "Fecha del gasto", TipoDatoInforme.FECHA),
                        sumable("valor", "Valor", TipoDatoInforme.MONEDA), texto("soporte", "Soporte adjunto"),
                        texto("registradoPor", "Registrado por")),
                """
                SELECT %s, %s, r.nombre, g.descripcion, g.fecha_gasto, g.valor,
                       CASE WHEN g.soporte_url IS NULL OR g.soporte_url = '' THEN 'No' ELSE 'Sí' END,
                       pu.nombres || ' ' || pu.apellidos
                FROM gastos_ejecutados g
                JOIN rubros_presupuestales r ON r.rubro_id = g.rubro_id
                JOIN eventos e ON e.evento_id = r.evento_id
                LEFT JOIN usuarios u ON u.usuario_id = g.registrado_por
                LEFT JOIN personas pu ON pu.persona_id = u.persona_id
                WHERE 1 = 1 /*FILTROS*/
                """.formatted(EVENTO, SEMESTRE),
                "e.fecha_inicio, e.evento_id, g.fecha_gasto, g.gasto_id",
                ModoFecha.DIA, "g.fecha_gasto", null));

        DEFINICIONES.put(TipoInforme.ENCUESTAS, new Definicion(
                columnas(texto("evento", "Evento"), texto("semestre", "Semestre"),
                        texto("encuesta", "Encuesta"), texto("alcance", "Alcance"), texto("estado", "Estado"),
                        texto("anonima", "Anónima"),
                        col("fechaPublicacion", "Fecha de publicación", TipoDatoInforme.FECHA_HORA),
                        col("fechaCierre", "Fecha de cierre", TipoDatoInforme.FECHA_HORA),
                        sumable("respuestas", "Respuestas", TipoDatoInforme.ENTERO),
                        col("satisfaccion", "Satisfacción promedio", TipoDatoInforme.PORCENTAJE)),
                """
                SELECT %s, %s, en.titulo, COALESCE('Actividad: ' || act.nombre, 'Evento completo'),
                       CASE en.estado WHEN 'publicada' THEN 'Publicada' WHEN 'cerrada' THEN 'Cerrada'
                            ELSE en.estado END,
                       CASE WHEN en.anonima THEN 'Sí' ELSE 'No' END,
                       en.fecha_publicacion, en.fecha_cierre,
                       (SELECT COUNT(*) FROM participaciones_encuesta pe WHERE pe.encuesta_id = en.encuesta_id),
                       (SELECT ROUND(AVG(100.0 * (rs.valor_escala - q.escala_minima)
                                         / (q.escala_maxima - q.escala_minima)), 2)
                        FROM respuestas_encuesta rs
                        JOIN preguntas_encuesta q ON q.pregunta_id = rs.pregunta_id
                        WHERE q.encuesta_id = en.encuesta_id AND rs.valor_escala IS NOT NULL
                          AND q.escala_maxima > q.escala_minima)
                FROM encuestas en
                JOIN eventos e ON e.evento_id = en.evento_id
                LEFT JOIN actividades act ON act.actividad_id = en.actividad_id
                WHERE en.estado <> 'borrador' /*FILTROS*/
                """.formatted(EVENTO, SEMESTRE),
                "e.fecha_inicio, e.evento_id, en.fecha_publicacion NULLS LAST, en.encuesta_id",
                ModoFecha.MOMENTO, "en.fecha_publicacion", null));

        DEFINICIONES.put(TipoInforme.CERTIFICADOS, new Definicion(
                columnas(texto("evento", "Evento"), texto("semestre", "Semestre"),
                        texto("participante", "Participante"), texto("tipoDocumento", "Tipo de documento"),
                        texto("numeroDocumento", "Número de documento"), texto("tipoCertificado", "Tipo de certificado"),
                        col("porcentajeAsistencia", "Asistencia", TipoDatoInforme.PORCENTAJE),
                        col("fechaEmision", "Fecha de emisión", TipoDatoInforme.FECHA_HORA),
                        texto("codigoVerificacion", "Código de verificación")),
                """
                SELECT %s, %s, COALESCE(ce.nombre_participante, p.nombres || ' ' || p.apellidos),
                       COALESCE(ce.tipo_documento, p.tipo_documento), COALESCE(ce.numero_documento, p.numero_documento),
                       CASE ce.tipo_certificado WHEN 'asistente' THEN 'Asistente' WHEN 'ponente' THEN 'Ponente'
                            WHEN 'conferencista' THEN 'Conferencista' WHEN 'evaluador' THEN 'Evaluador'
                            WHEN 'organizador' THEN 'Organizador' ELSE ce.tipo_certificado END,
                       ce.porcentaje_asistencia, ce.fecha_generacion, ce.codigo_verificacion
                FROM certificados ce
                JOIN eventos e ON e.evento_id = ce.evento_id
                JOIN personas p ON p.persona_id = ce.persona_id
                WHERE 1 = 1 /*FILTROS*/
                """.formatted(EVENTO, SEMESTRE),
                "e.fecha_inicio, e.evento_id, ce.tipo_certificado, p.apellidos, p.nombres, ce.certificado_id",
                ModoFecha.MOMENTO, "ce.fecha_generacion", null));

        DEFINICIONES.put(TipoInforme.INDICADORES, new Definicion(
                columnas(texto("evento", "Evento"), texto("semestre", "Semestre"),
                        col("fechaInicio", "Fecha de inicio", TipoDatoInforme.FECHA),
                        col("fechaFin", "Fecha de fin", TipoDatoInforme.FECHA),
                        texto("indicador", "Indicador"), col("valor", "Valor", TipoDatoInforme.DECIMAL),
                        texto("unidad", "Unidad")),
                // El SQL común recibe el evento con :eventoId; aquí se reemplaza por la columna del evento de cada
                // fila (alias k, que el SQL común no usa). sqlIndicadoresPorEvento() comprueba que se pueda.
                """
                SELECT %s, %s, e.fecha_inicio, e.fecha_fin, x.nombre, x.valor, x.unidad
                FROM eventos e
                CROSS JOIN LATERAL (SELECT e.evento_id AS ev_id) k
                CROSS JOIN LATERAL (%s) x
                WHERE 1 = 1 /*FILTROS*/
                """.formatted(EVENTO, SEMESTRE, sqlIndicadoresPorEvento()),
                "e.fecha_inicio, e.evento_id, x.orden",
                ModoFecha.EVENTO, null, null));
    }

    private ConsultasInformes() {
    }

    /** Columna con el evento de cada fila en el informe de indicadores. */
    static final String COLUMNA_EVENTO_INDICADORES = "k.ev_id";

    /**
     * SQL de los indicadores ({@link ConsultasIndicadoresEvento#CALCULO}) con el evento de cada fila en lugar del
     * parámetro {@code :eventoId}. El reemplazo de texto solo es válido si el parámetro siempre aparece como valor de
     * una comparación ({@code ... = :eventoId}); si alguien cambia el SQL común y lo usa de otra forma (por ejemplo
     * dentro de un {@code CAST} o como nombre), la clase falla al cargar en lugar de generar SQL inválido.
     */
    static String sqlIndicadoresPorEvento() {
        String sql = ConsultasIndicadoresEvento.CALCULO;
        Matcher usos = Pattern.compile(":eventoId\\b").matcher(sql);
        int cantidad = 0;
        while (usos.find()) {
            cantidad++;
            String antes = sql.substring(Math.max(0, usos.start() - 2), usos.start());
            if (!"= ".equals(antes)) {
                throw new IllegalStateException("ConsultasIndicadoresEvento.CALCULO usa :eventoId fuera de una "
                        + "comparación (posición " + usos.start() + "); revise el informe de indicadores (HU-30).");
            }
        }
        if (cantidad == 0) {
            throw new IllegalStateException("ConsultasIndicadoresEvento.CALCULO ya no usa :eventoId; revise el informe "
                    + "de indicadores (HU-30).");
        }
        return sql.replaceAll(":eventoId\\b", COLUMNA_EVENTO_INDICADORES);
    }

    /** Columnas de un tipo, en el orden en que las devuelve su consulta. */
    public static List<ColumnaInformeResponse> columnas(TipoInforme tipo) {
        return definicion(tipo).columnas();
    }

    /**
     * Arma la consulta del informe con los filtros que llegaron.
     *
     * @param c      filtros validados.
     * @param limite máximo de filas que devuelve.
     * @return SQL y parámetros.
     */
    public static Consulta construir(Criterios c, int limite) {
        Definicion d = definicion(c.tipo());
        List<String> condiciones = new ArrayList<>();
        Map<String, Object> parametros = new LinkedHashMap<>();

        if (c.eventoId() != null) {
            condiciones.add("e.evento_id = :eventoId");
            parametros.put("eventoId", c.eventoId());
        }
        if (c.semestre() != null) {
            condiciones.add("e.semestre = :semestre");
            parametros.put("semestre", c.semestre());
        }
        if (c.tipoEventoId() != null) {
            condiciones.add("e.tipo_evento_id = :tipoEventoId");
            parametros.put("tipoEventoId", c.tipoEventoId());
        }
        if (c.tipoActividad() != null) {
            if (d.expresionTipoActividad() == null) {
                throw new IllegalArgumentException("El informe " + c.tipo() + " no admite el tipo de actividad.");
            }
            condiciones.add("LOWER(TRIM(" + d.expresionTipoActividad() + ")) = LOWER(:tipoActividad)");
            parametros.put("tipoActividad", c.tipoActividad());
        }

        List<String> fechas = condicionesFecha(d, c, parametros);
        String sql = d.sql();
        if (sql.contains(MARCA_FILTRO_FECHA)) {
            sql = sql.replace(MARCA_FILTRO_FECHA, prefijoAnd(fechas));
        } else {
            condiciones.addAll(fechas);
        }
        sql = sql.replace(MARCA_FILTROS, prefijoAnd(condiciones));
        sql = sql.stripTrailing() + "\nORDER BY " + d.orden() + "\nLIMIT " + limite;
        return new Consulta(sql, Collections.unmodifiableMap(parametros));
    }

    private static List<String> condicionesFecha(Definicion d, Criterios c, Map<String, Object> parametros) {
        List<String> fechas = new ArrayList<>();
        switch (d.modoFecha()) {
            case DIA -> {
                if (c.fechaDesde() != null) {
                    fechas.add(d.expresionFecha() + " >= :fechaDesde");
                    parametros.put("fechaDesde", c.fechaDesde());
                }
                if (c.fechaHasta() != null) {
                    fechas.add(d.expresionFecha() + " <= :fechaHasta");
                    parametros.put("fechaHasta", c.fechaHasta());
                }
            }
            case MOMENTO -> {
                if (c.fechaDesde() != null) {
                    fechas.add(d.expresionFecha() + " >= :momentoDesde");
                    parametros.put("momentoDesde", c.fechaDesde().atStartOfDay());
                }
                if (c.fechaHasta() != null) {
                    fechas.add(d.expresionFecha() + " < :momentoHasta");
                    parametros.put("momentoHasta", c.fechaHasta().plusDays(1).atStartOfDay());
                }
            }
            case EVENTO -> {
                if (c.fechaDesde() != null) {
                    fechas.add("e.fecha_fin >= :fechaDesde");
                    parametros.put("fechaDesde", c.fechaDesde());
                }
                if (c.fechaHasta() != null) {
                    fechas.add("e.fecha_inicio <= :fechaHasta");
                    parametros.put("fechaHasta", c.fechaHasta());
                }
            }
            default -> throw new IllegalStateException("Modo de fecha no soportado: " + d.modoFecha());
        }
        return fechas;
    }

    private static String prefijoAnd(List<String> condiciones) {
        return condiciones.isEmpty() ? "" : "AND " + String.join(" AND ", condiciones);
    }

    private static Definicion definicion(TipoInforme tipo) {
        Definicion d = DEFINICIONES.get(tipo);
        if (d == null) {
            throw new IllegalArgumentException("Tipo de informe sin definición: " + tipo);
        }
        return d;
    }

    private static List<ColumnaInformeResponse> columnas(ColumnaInformeResponse... columnas) {
        return List.of(columnas);
    }

    private static ColumnaInformeResponse texto(String clave, String titulo) {
        return new ColumnaInformeResponse(clave, titulo, TipoDatoInforme.TEXTO, false);
    }

    private static ColumnaInformeResponse col(String clave, String titulo, TipoDatoInforme tipo) {
        return new ColumnaInformeResponse(clave, titulo, tipo, false);
    }

    private static ColumnaInformeResponse sumable(String clave, String titulo, TipoDatoInforme tipo) {
        return new ColumnaInformeResponse(clave, titulo, tipo, true);
    }
}
