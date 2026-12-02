package com.sigea.demosigea_backend.dto.informe;

import com.sigea.demosigea_backend.model.TipoDatoInforme;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Columna de un informe (HU-30).
 *
 * @param clave   clave del valor en cada fila.
 * @param titulo  encabezado.
 * @param tipo    tipo de dato.
 * @param sumable si el informe trae el total de la columna.
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
@Schema(description = "Columna del informe")
public record ColumnaInformeResponse(
        @Schema(example = "participante") String clave,
        @Schema(example = "Participante") String titulo,
        @Schema(example = "TEXTO") TipoDatoInforme tipo,
        @Schema(example = "false") boolean sumable
) {
}
