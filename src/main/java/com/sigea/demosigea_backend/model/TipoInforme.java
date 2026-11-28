package com.sigea.demosigea_backend.model;

/**
 * Tipo de información de un informe parametrizable (HU-30, RF52, CU-26).
 * <p>
 * Cada tipo sale de un módulo del sistema y tiene sus columnas y su fecha de referencia, que es la fecha a la que se
 * aplica el rango de fechas del informe ({@link #getCampoFecha()}). Las columnas y el SQL de cada tipo están en
 * {@code ConsultasInformes}.
 * </p>
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
public enum TipoInforme {

    INSCRIPCIONES("Inscripciones al evento",
            "Participantes inscritos en el evento, con su categoría y sus actividades inscritas y asistidas.",
            "Fecha de inscripción", false,
            "No hay inscripciones registradas para los filtros seleccionados."),
    ASISTENCIA("Asistencia a actividades",
            "Registros de asistencia de los participantes a las actividades (código QR o registro manual).",
            "Fecha de registro de la asistencia", true,
            "No hay asistencias registradas para los filtros seleccionados."),
    ACTIVIDADES("Programación de actividades",
            "Actividades del evento con su horario, sala, ponente y estado, e inscritos y asistentes de cada una.",
            "Fecha de la actividad", true,
            "No hay actividades registradas para los filtros seleccionados."),
    PROPUESTAS("Propuestas y resultados de evaluación",
            "Propuestas recibidas en las convocatorias, con sus autores, estado, avance de la evaluación, "
                    + "puntuación y clasificación.",
            "Fecha de envío de la propuesta", false,
            "No hay propuestas registradas para los filtros seleccionados."),
    EVALUACIONES("Asignaciones de evaluación",
            "Propuestas asignadas a cada evaluador, con el estado de la evaluación y los criterios calificados.",
            "Fecha de asignación", false,
            "No hay asignaciones de evaluación para los filtros seleccionados."),
    PRESUPUESTO("Presupuesto por rubro",
            "Rubros del presupuesto con el valor proyectado, el ejecutado, el saldo y el porcentaje de ejecución.",
            "Fecha de los gastos (el valor ejecutado solo suma los gastos del rango)", false,
            "No hay rubros presupuestales registrados para los filtros seleccionados."),
    GASTOS("Gastos ejecutados",
            "Gastos registrados contra los rubros del presupuesto, con su fecha, valor y soporte.",
            "Fecha del gasto", false,
            "No hay gastos registrados para los filtros seleccionados."),
    ENCUESTAS("Satisfacción por encuesta",
            "Encuestas de satisfacción publicadas o cerradas, con sus respuestas y la satisfacción promedio.",
            "Fecha de publicación de la encuesta", false,
            "No hay encuestas de satisfacción publicadas para los filtros seleccionados."),
    CERTIFICADOS("Certificados emitidos",
            "Certificados de participación emitidos, con el participante, el tipo, el porcentaje de asistencia "
                    + "y el código de verificación.",
            "Fecha de emisión del certificado", false,
            "No hay certificados emitidos para los filtros seleccionados."),
    INDICADORES("Indicadores por evento",
            "Indicadores de participación, propuestas, satisfacción y presupuesto de cada evento (mismo cálculo "
                    + "del dashboard).",
            "Fechas del evento (eventos que se cruzan con el rango)", false,
            "No hay eventos para los filtros seleccionados.");

    private final String titulo;
    private final String descripcion;
    private final String campoFecha;
    private final boolean admiteTipoActividad;
    private final String mensajeSinDatos;

    TipoInforme(String titulo, String descripcion, String campoFecha, boolean admiteTipoActividad,
                String mensajeSinDatos) {
        this.titulo = titulo;
        this.descripcion = descripcion;
        this.campoFecha = campoFecha;
        this.admiteTipoActividad = admiteTipoActividad;
        this.mensajeSinDatos = mensajeSinDatos;
    }

    /** Nombre para mostrar. */
    public String getTitulo() {
        return titulo;
    }

    /** Qué contiene el informe. */
    public String getDescripcion() {
        return descripcion;
    }

    /** Fecha a la que se aplica el rango de fechas. */
    public String getCampoFecha() {
        return campoFecha;
    }

    /** Si admite el filtro por tipo de actividad. */
    public boolean isAdmiteTipoActividad() {
        return admiteTipoActividad;
    }

    /** Mensaje del Criterio 2 cuando los filtros no arrojan resultados. */
    public String getMensajeSinDatos() {
        return mensajeSinDatos;
    }
}
