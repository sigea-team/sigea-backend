package com.sigea.demosigea_backend.dto.informe;

import com.sigea.demosigea_backend.model.TipoInforme;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Informe generado con los parámetros indicados (HU-30, Criterios 1 y 2). Es lo mismo que se exporta a PDF o Excel.
 *
 * @param tipo        tipo de información.
 * @param titulo      título del informe.
 * @param descripcion qué contiene.
 * @param hayDatos    false si los filtros no arrojan resultados (Criterio 2).
 * @param mensaje     aviso cuando no hay datos; null si los hay.
 * @param generadoEn  momento en que se consultó la información.
 * @param filtros     filtros aplicados, legibles.
 * @param columnas    columnas incluidas, en orden.
 * @param totalFilas  cantidad de registros.
 * @param filas       registros; cada uno con un valor por clave de columna (null si no tiene).
 * @param totales     total de cada columna sumable incluida; vacío si no hay datos o ninguna columna se suma.
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
@Schema(description = "Informe generado")
public record InformeResponse(
        TipoInforme tipo,
        @Schema(example = "Inscripciones al evento") String titulo,
        String descripcion,
        @Schema(example = "true") boolean hayDatos,
        @Schema(example = "No hay inscripciones registradas para los filtros seleccionados.") String mensaje,
        LocalDateTime generadoEn,
        List<FiltroAplicadoResponse> filtros,
        List<ColumnaInformeResponse> columnas,
        @Schema(example = "120") int totalFilas,
        List<Map<String, Object>> filas,
        Map<String, Object> totales
) {
}
