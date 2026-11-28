package com.sigea.demosigea_backend.model;

/**
 * Tipo de dato de una columna de informe (HU-30). Decide cómo se convierte el valor de la consulta, cómo se muestra
 * en el PDF y con qué formato de número o fecha queda la celda en Excel.
 * <ul>
 *   <li>{@link #TEXTO}: cadena.</li>
 *   <li>{@link #ENTERO}: conteos (llega como número sin decimales).</li>
 *   <li>{@link #DECIMAL}: número con decimales (puntuaciones, valores de indicadores).</li>
 *   <li>{@link #MONEDA}: pesos colombianos.</li>
 *   <li>{@link #PORCENTAJE}: valor de 0 a 100 (no de 0 a 1).</li>
 *   <li>{@link #FECHA}, {@link #HORA} y {@link #FECHA_HORA}: en JSON con formato ISO 8601.</li>
 * </ul>
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
public enum TipoDatoInforme {
    TEXTO,
    ENTERO,
    DECIMAL,
    MONEDA,
    PORCENTAJE,
    FECHA,
    HORA,
    FECHA_HORA;

    /** Si es un número (se alinea a la derecha y se puede sumar). */
    public boolean esNumerico() {
        return this == ENTERO || this == DECIMAL || this == MONEDA || this == PORCENTAJE;
    }
}
