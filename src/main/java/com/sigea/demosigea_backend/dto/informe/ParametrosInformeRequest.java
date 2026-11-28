package com.sigea.demosigea_backend.dto.informe;

import com.sigea.demosigea_backend.model.TipoInforme;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * Parámetros y filtros de un informe parametrizable (HU-30, Criterio 1). Solo {@code tipo} es obligatorio; los
 * demás filtros que lleguen vacíos no se aplican.
 *
 * @param tipo          tipo de información del informe.
 * @param eventoId      evento; sin evento, el informe abarca todos los eventos que cumplan los demás filtros.
 * @param semestre      semestre académico de los eventos (AAAA-1 o AAAA-2).
 * @param tipoEventoId  tipo de evento.
 * @param fechaDesde    inicio del rango, inclusive; se aplica a la fecha de referencia del tipo.
 * @param fechaHasta    fin del rango, inclusive.
 * @param tipoActividad nombre del tipo de actividad (solo informes de asistencia y de actividades).
 * @param columnas      claves de las columnas a incluir, en el orden del catálogo; vacío = todas.
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
@Schema(description = "Parámetros y filtros del informe")
public record ParametrosInformeRequest(
        @Schema(description = "Tipo de información", example = "INSCRIPCIONES", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "Seleccione el tipo de información del informe.")
        TipoInforme tipo,

        @Schema(description = "ID del evento; vacío = todos los eventos", example = "5")
        @Positive(message = "El evento no es válido.")
        Long eventoId,

        @Schema(description = "Semestre de los eventos", example = "2026-2")
        @Size(max = 10, message = "El semestre debe tener el formato AAAA-1 o AAAA-2.")
        String semestre,

        @Schema(description = "ID del tipo de evento", example = "2")
        @Positive(message = "El tipo de evento no es válido.")
        Long tipoEventoId,

        @Schema(description = "Inicio del rango de fechas (yyyy-MM-dd), inclusive", example = "2026-11-01")
        LocalDate fechaDesde,

        @Schema(description = "Fin del rango de fechas (yyyy-MM-dd), inclusive", example = "2026-11-30")
        LocalDate fechaHasta,

        @Schema(description = "Nombre del tipo de actividad (asistencia y actividades)", example = "Taller")
        @Size(max = 100, message = "El tipo de actividad no puede superar 100 caracteres.")
        String tipoActividad,

        @Schema(description = "Claves de las columnas a incluir; vacío = todas", example = "[\"participante\", \"categoria\"]")
        @Size(max = 30, message = "Se pueden elegir máximo 30 columnas.")
        List<@NotBlank(message = "Las columnas no pueden estar vacías.") String> columnas
) {

    /** Solo el tipo; los demás filtros vacíos. */
    public static ParametrosInformeRequest de(TipoInforme tipo) {
        return new ParametrosInformeRequest(tipo, null, null, null, null, null, null, null);
    }
}
