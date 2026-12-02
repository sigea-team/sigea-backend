package com.sigea.demosigea_backend.dto.informe;

/**
 * Archivo exportado de un informe (HU-30, Criterio 3).
 *
 * @param nombre        nombre sugerido para la descarga.
 * @param tipoContenido tipo MIME.
 * @param contenido     bytes del archivo.
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
public record ArchivoInforme(String nombre, String tipoContenido, byte[] contenido) {
}
