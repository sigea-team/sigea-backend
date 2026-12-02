package com.sigea.demosigea_backend.controller;

import com.sigea.demosigea_backend.dto.informe.ArchivoInforme;
import com.sigea.demosigea_backend.dto.informe.ColumnaInformeResponse;
import com.sigea.demosigea_backend.dto.informe.FiltroAplicadoResponse;
import com.sigea.demosigea_backend.dto.informe.InformeResponse;
import com.sigea.demosigea_backend.dto.informe.ParametrosInformeRequest;
import com.sigea.demosigea_backend.dto.informe.TipoInformeResponse;
import com.sigea.demosigea_backend.exception.GlobalExceptionHandler;
import com.sigea.demosigea_backend.exception.InformeException;
import com.sigea.demosigea_backend.model.FormatoInforme;
import com.sigea.demosigea_backend.model.TipoDatoInforme;
import com.sigea.demosigea_backend.model.TipoInforme;
import com.sigea.demosigea_backend.service.InformeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class InformeControllerTest {

    private static final String URL = "/api/v1/informes";
    private static final String CUERPO = "{\"tipo\":\"INSCRIPCIONES\",\"eventoId\":5,"
            + "\"fechaDesde\":\"2026-11-01\",\"fechaHasta\":\"2026-11-30\"}";
    private static final ParametrosInformeRequest PARAMETROS = new ParametrosInformeRequest(TipoInforme.INSCRIPCIONES,
            5L, null, null, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), null, null);

    private MockMvc mockMvc;

    @Mock
    private InformeService informeService;

    @InjectMocks
    private InformeController controller;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("Catálogo de tipos de información con sus columnas")
    void tipos() throws Exception {
        when(informeService.listarTipos()).thenReturn(List.of(new TipoInformeResponse(TipoInforme.INSCRIPCIONES,
                "Inscripciones al evento", "desc", "Fecha de inscripción", false,
                List.of(new ColumnaInformeResponse("participante", "Participante", TipoDatoInforme.TEXTO, false)))));

        mockMvc.perform(get(URL + "/tipos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].codigo").value("INSCRIPCIONES"))
                .andExpect(jsonPath("$[0].columnas[0].clave").value("participante"));
    }

    @Test
    @DisplayName("Criterio 1: genera el informe con los parámetros, sin caché")
    void generar() throws Exception {
        when(informeService.generar(eq(PARAMETROS))).thenReturn(new InformeResponse(TipoInforme.INSCRIPCIONES,
                "Inscripciones al evento", "desc", true, null, LocalDateTime.of(2026, 11, 28, 11, 14),
                List.of(new FiltroAplicadoResponse("eventoId", "Evento", "Congreso (2026-2)")),
                List.of(new ColumnaInformeResponse("participante", "Participante", TipoDatoInforme.TEXTO, false)),
                1, List.of(Map.of("participante", "Ana Pérez")), Map.of()));

        mockMvc.perform(post(URL + "/generar").contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.hayDatos").value(true))
                .andExpect(jsonPath("$.totalFilas").value(1))
                .andExpect(jsonPath("$.filas[0].participante").value("Ana Pérez"))
                .andExpect(jsonPath("$.filtros[0].valor").value("Congreso (2026-2)"));
    }

    @Test
    @DisplayName("Criterio 2: sin datos responde 200 con hayDatos=false y el mensaje")
    void generarSinDatos() throws Exception {
        when(informeService.generar(any())).thenReturn(new InformeResponse(TipoInforme.INSCRIPCIONES,
                "Inscripciones al evento", "desc", false, "No hay inscripciones registradas para los filtros seleccionados.",
                LocalDateTime.of(2026, 11, 28, 11, 14), List.of(), List.of(), 0, List.of(), Map.of()));

        mockMvc.perform(post(URL + "/generar").contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hayDatos").value(false))
                .andExpect(jsonPath("$.mensaje").value("No hay inscripciones registradas para los filtros seleccionados."));
    }

    @Test
    @DisplayName("Sin tipo de información: 400 sin llamar al servicio")
    void generarSinTipo() throws Exception {
        mockMvc.perform(post(URL + "/generar").contentType(MediaType.APPLICATION_JSON).content("{\"eventoId\":5}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(URL + "/generar").contentType(MediaType.APPLICATION_JSON).content("{\"tipo\":\"OTRO\"}"))
                .andExpect(status().isBadRequest());
        verify(informeService, never()).generar(any());
    }

    @Test
    @DisplayName("Criterio 3: exporta el archivo con su tipo y nombre, sin caché")
    void exportar() throws Exception {
        byte[] pdf = "%PDF-1.4 prueba".getBytes();
        when(informeService.exportar(eq(PARAMETROS), eq(FormatoInforme.PDF))).thenReturn(new ArchivoInforme(
                "informe-inscripciones-congreso-2026-2-20261128-1114.pdf", "application/pdf", pdf));

        mockMvc.perform(post(URL + "/exportar").param("formato", "PDF")
                        .contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"informe-inscripciones-congreso-2026-2-20261128-1114.pdf\""))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().bytes(pdf));
    }

    @Test
    @DisplayName("Formato desconocido o ausente: 400 SOLICITUD_INVALIDA sin generar nada")
    void formatoInvalido() throws Exception {
        mockMvc.perform(post(URL + "/exportar").param("formato", "docx")
                        .contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));
        mockMvc.perform(post(URL + "/exportar").contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isBadRequest());
        verify(informeService, never()).exportar(any(), any());
    }

    @Test
    @DisplayName("Criterio 2 al exportar: 409 INFORME_SIN_DATOS")
    void exportarSinDatos() throws Exception {
        when(informeService.exportar(any(), eq(FormatoInforme.EXCEL))).thenThrow(new InformeException(
                InformeException.SIN_DATOS, HttpStatus.CONFLICT, "No hay inscripciones. No se generó el archivo."));

        mockMvc.perform(post(URL + "/exportar").param("formato", "excel")
                        .contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("INFORME_SIN_DATOS"));
    }

    @Test
    @DisplayName("Criterio 4: la falla técnica responde 500 EXPORTACION_INFORME_FALLIDA con el mensaje para reintentar")
    void exportarFalla() throws Exception {
        when(informeService.exportar(any(), eq(FormatoInforme.PDF))).thenThrow(new InformeException(
                InformeException.EXPORTACION_FALLIDA, HttpStatus.INTERNAL_SERVER_ERROR,
                "No se pudo generar el archivo PDF del informe por un problema técnico. Intente exportarlo de nuevo."));

        mockMvc.perform(post(URL + "/exportar").param("formato", "pdf")
                        .contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.codigo").value("EXPORTACION_INFORME_FALLIDA"))
                .andExpect(jsonPath("$.message").value(
                        "No se pudo generar el archivo PDF del informe por un problema técnico. Intente exportarlo de nuevo."));
    }

    @Test
    @DisplayName("Solo administrador u organizador (REPORTES_VER o EVENTOS_EDITAR)")
    void permisos() throws Exception {
        for (Method m : List.of(
                InformeController.class.getMethod("listarTipos"),
                InformeController.class.getMethod("generar", ParametrosInformeRequest.class),
                InformeController.class.getMethod("exportar", String.class, ParametrosInformeRequest.class))) {
            assertEquals("hasAnyAuthority('REPORTES_VER', 'EVENTOS_EDITAR', 'ROLE_ADMIN', 'ADMIN')",
                    m.getAnnotation(PreAuthorize.class).value(), m.getName());
        }
    }
}
