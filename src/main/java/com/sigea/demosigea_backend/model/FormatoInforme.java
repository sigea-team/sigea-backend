package com.sigea.demosigea_backend.model;

import com.sigea.demosigea_backend.exception.SolicitudInvalidaException;

import java.util.Locale;

/**
 * Formato de exportación de un informe (HU-30, RF53).
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
public enum FormatoInforme {

    PDF("PDF", "pdf", "application/pdf"),
    EXCEL("Excel", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final String nombre;
    private final String extension;
    private final String tipoContenido;

    FormatoInforme(String nombre, String extension, String tipoContenido) {
        this.nombre = nombre;
        this.extension = extension;
        this.tipoContenido = tipoContenido;
    }

    /**
     * Convierte el parámetro {@code formato} de la petición. Acepta {@code pdf}, {@code excel} o {@code xlsx}, sin
     * importar mayúsculas.
     *
     * @param valor valor recibido.
     * @return formato.
     * @throws SolicitudInvalidaException si falta o no es uno de los anteriores.
     */
    public static FormatoInforme desde(String valor) {
        String v = valor == null ? "" : valor.trim().toLowerCase(Locale.ROOT);
        return switch (v) {
            case "pdf" -> PDF;
            case "excel", "xlsx" -> EXCEL;
            default -> throw new SolicitudInvalidaException("El formato de exportación debe ser pdf o excel.");
        };
    }

    /** Nombre para mostrar. */
    public String getNombre() {
        return nombre;
    }

    /** Extensión del archivo, sin punto. */
    public String getExtension() {
        return extension;
    }

    /** Tipo MIME del archivo. */
    public String getTipoContenido() {
        return tipoContenido;
    }
}
