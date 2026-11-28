package com.sigea.demosigea_backend.dto.informe;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Filtro con el que se construyó el informe, para mostrarlo en pantalla y en el encabezado del archivo (HU-30).
 *
 * @param parametro parámetro de la petición.
 * @param etiqueta  nombre para mostrar.
 * @param valor     valor legible.
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
@Schema(description = "Filtro aplicado al informe")
public record FiltroAplicadoResponse(
        @Schema(example = "eventoId") String parametro,
        @Schema(example = "Evento") String etiqueta,
        @Schema(example = "Congreso de Ingeniería de Sistemas (2026-2)") String valor
) {
}
