package com.sigea.demosigea_backend.controller;

import com.sigea.demosigea_backend.dto.auth.ErrorResponse;
import com.sigea.demosigea_backend.dto.informe.ArchivoInforme;
import com.sigea.demosigea_backend.dto.informe.InformeResponse;
import com.sigea.demosigea_backend.dto.informe.ParametrosInformeRequest;
import com.sigea.demosigea_backend.dto.informe.TipoInformeResponse;
import com.sigea.demosigea_backend.model.FormatoInforme;
import com.sigea.demosigea_backend.service.InformeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Informes parametrizables y exportación a PDF y Excel (HU-30, RF52, RF53, CU-26).
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 * @see InformeService
 */
@RestController
@RequestMapping("/api/v1/informes")
@Tag(name = "Informes", description = "HU-30: informes parametrizables y exportación a PDF y Excel")
@SecurityRequirement(name = "bearerAuth")
public class InformeController {

    /** Administrador/organizador: quien ve reportes o edita eventos (igual que el dashboard de HU-29). */
    static final String PERMISO_INFORMES = "hasAnyAuthority('REPORTES_VER', 'EVENTOS_EDITAR', 'ROLE_ADMIN', 'ADMIN')";

    private final InformeService informeService;

    public InformeController(InformeService informeService) {
        this.informeService = informeService;
    }

    @Operation(summary = "Tipos de información de los informes",
            description = "Cada tipo con su descripción, la fecha a la que se aplica el rango, si admite el filtro de "
                    + "tipo de actividad y sus columnas (clave, título, tipo de dato y si se suma).")
    @ApiResponse(responseCode = "200", description = "Tipos de informe",
            content = @Content(array = @ArraySchema(schema = @Schema(implementation = TipoInformeResponse.class))))
    @GetMapping("/tipos")
    @PreAuthorize(PERMISO_INFORMES)
    public ResponseEntity<List<TipoInformeResponse>> listarTipos() {
        return ResponseEntity.ok(informeService.listarTipos());
    }

    @Operation(summary = "Generar un informe",
            description = "Criterio 1: construye el informe con el tipo de información y los filtros indicados "
                    + "(evento, semestre, tipo de evento, rango de fechas, tipo de actividad y columnas). Criterio 2: "
                    + "si los filtros no arrojan resultados responde 200 con hayDatos=false y un mensaje.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Informe generado",
                    content = @Content(schema = @Schema(implementation = InformeResponse.class))),
            @ApiResponse(responseCode = "400", description = "Parámetros inválidos (SOLICITUD_INVALIDA)",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Acceso denegado"),
            @ApiResponse(responseCode = "404", description = "Evento o tipo de evento no encontrado",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "422", description = "INFORME_DEMASIADO_GRANDE: hay que acotar los filtros",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/generar")
    @PreAuthorize(PERMISO_INFORMES)
    public ResponseEntity<InformeResponse> generar(@Valid @RequestBody ParametrosInformeRequest parametros) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(informeService.generar(parametros));
    }

    @Operation(summary = "Exportar un informe a PDF o Excel",
            description = "Criterio 3: genera el archivo con los mismos parámetros del informe, sin recortar valores. "
                    + "El nombre del archivo va en Content-Disposition. Criterio 4: si falla por un motivo técnico "
                    + "responde EXPORTACION_INFORME_FALLIDA y se puede reintentar con los mismos parámetros. Queda en "
                    + "la auditoría (INFORME_EXPORTADO).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Archivo del informe",
                    content = {@Content(mediaType = "application/pdf"),
                            @Content(mediaType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")}),
            @ApiResponse(responseCode = "400", description = "Formato o parámetros inválidos",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Evento o tipo de evento no encontrado",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INFORME_SIN_DATOS: los filtros no arrojan resultados",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "422", description = "INFORME_DEMASIADO_GRANDE",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "EXPORTACION_INFORME_FALLIDA: reintentar",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/exportar")
    @PreAuthorize(PERMISO_INFORMES)
    public ResponseEntity<byte[]> exportar(
            @Parameter(description = "pdf o excel", example = "pdf", required = true)
            @RequestParam(required = false) String formato,
            @Valid @RequestBody ParametrosInformeRequest parametros) {
        ArchivoInforme archivo = informeService.exportar(parametros, FormatoInforme.desde(formato));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(archivo.tipoContenido()))
                .contentLength(archivo.contenido().length)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(archivo.nombre()).build().toString())
                .body(archivo.contenido());
    }
}
