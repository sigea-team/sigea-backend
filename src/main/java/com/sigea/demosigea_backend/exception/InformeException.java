package com.sigea.demosigea_backend.exception;

import org.springframework.http.HttpStatus;

/**
 * Informe no generado o no exportado (HU-30).
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
public class InformeException extends RuntimeException {

    /** 409, Criterio 2: se pidió exportar un informe cuyos filtros no arrojan resultados. */
    public static final String SIN_DATOS = "INFORME_SIN_DATOS";
    /** 422: el informe supera el máximo de registros; hay que acotar los filtros. */
    public static final String DEMASIADO_GRANDE = "INFORME_DEMASIADO_GRANDE";
    /**
     * Criterio 4: el archivo no se pudo generar por un motivo técnico. Nada queda guardado, así que se puede volver a
     * intentar con los mismos parámetros.
     */
    public static final String EXPORTACION_FALLIDA = "EXPORTACION_INFORME_FALLIDA";
    /**
     * 500: la consulta de un tipo devolvió columnas distintas a las de su catálogo. Es un defecto del sistema (no del
     * usuario); al exportar se informa como {@link #EXPORTACION_FALLIDA}.
     */
    public static final String CONSULTA_INVALIDA = "INFORME_CONSULTA_INVALIDA";

    private final String codigo;
    private final HttpStatus status;

    public InformeException(String codigo, HttpStatus status, String mensaje) {
        super(mensaje);
        this.codigo = codigo;
        this.status = status;
    }

    public InformeException(String codigo, HttpStatus status, String mensaje, Throwable causa) {
        super(mensaje, causa);
        this.codigo = codigo;
        this.status = status;
    }

    public String getCodigo() {
        return codigo;
    }

    public HttpStatus getStatus() {
        return status;
    }

    /** Si el cliente puede volver a intentar la misma operación (Criterio 4). */
    public boolean isReintentable() {
        return EXPORTACION_FALLIDA.equals(codigo);
    }
}
