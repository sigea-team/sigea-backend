package com.sigea.demosigea_backend.dto.informe;

import com.sigea.demosigea_backend.model.TipoInforme;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * Tipo de información disponible para los informes, con sus columnas (HU-30). Sirve para armar el formulario de
 * parámetros.
 *
 * @param codigo              valor de {@code tipo} en la petición.
 * @param titulo              nombre para mostrar.
 * @param descripcion         qué contiene.
 * @param campoFecha          fecha a la que se aplica el rango de fechas.
 * @param admiteTipoActividad si acepta el filtro por tipo de actividad.
 * @param columnas            columnas disponibles, en orden.
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
@Schema(description = "Tipo de información de los informes")
public record TipoInformeResponse(
        TipoInforme codigo,
        String titulo,
        String descripcion,
        String campoFecha,
        boolean admiteTipoActividad,
        List<ColumnaInformeResponse> columnas
) {
}
