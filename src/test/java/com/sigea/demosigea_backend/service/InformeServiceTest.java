package com.sigea.demosigea_backend.service;

import com.sigea.demosigea_backend.dto.informe.ArchivoInforme;
import com.sigea.demosigea_backend.dto.informe.InformeResponse;
import com.sigea.demosigea_backend.dto.informe.ParametrosInformeRequest;
import com.sigea.demosigea_backend.dto.informe.TipoInformeResponse;
import com.sigea.demosigea_backend.exception.InformeException;
import com.sigea.demosigea_backend.exception.RecursoNoEncontradoException;
import com.sigea.demosigea_backend.model.Evento;
import com.sigea.demosigea_backend.model.FormatoInforme;
import com.sigea.demosigea_backend.model.TipoEvento;
import com.sigea.demosigea_backend.model.TipoInforme;
import com.sigea.demosigea_backend.model.TipoOperacionAuditoria;
import com.sigea.demosigea_backend.repository.ConsultasInformes;
import com.sigea.demosigea_backend.repository.EventoRepository;
import com.sigea.demosigea_backend.repository.InformeRepository;
import com.sigea.demosigea_backend.repository.TipoEventoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas de {@link InformeService} (HU-30).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class InformeServiceTest {

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");

    @Mock private InformeRepository informeRepository;
    @Mock private EventoRepository eventoRepository;
    @Mock private TipoEventoRepository tipoEventoRepository;
    @Mock private GeneradorPdfInforme generadorPdf;
    @Mock private GeneradorExcelInforme generadorExcel;
    @Mock private AuditoriaService auditoriaService;

    private InformeService servicio;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-28T16:14:00Z"), BOGOTA);
        servicio = new InformeService(informeRepository, eventoRepository, tipoEventoRepository, generadorPdf,
                generadorExcel, auditoriaService, clock);
        when(eventoRepository.findById(5L)).thenReturn(Optional.of(
                Evento.builder().id(5L).nombre("Congreso de Ingeniería").semestre("2026-2").build()));
        when(tipoEventoRepository.findById(2L)).thenReturn(Optional.of(
                TipoEvento.builder().id(2L).nombre("Congreso").build()));
    }

    private static ParametrosInformeRequest gastosDelEvento() {
        return new ParametrosInformeRequest(TipoInforme.GASTOS, 5L, null, null, LocalDate.of(2026, 11, 1),
                LocalDate.of(2026, 11, 30), null, null);
    }

    private static List<Object[]> gastos() {
        List<Object[]> filas = new ArrayList<>();
        filas.add(new Object[]{"Congreso de Ingeniería", "2026-2", "Refrigerios", "Día 1", Date.valueOf("2026-11-10"),
                new BigDecimal("400000.00"), "Sí", "Ana Pérez"});
        filas.add(new Object[]{"Congreso de Ingeniería", "2026-2", "Refrigerios", "Día 2", Date.valueOf("2026-11-11"),
                new BigDecimal("350000.25"), "No", null});
        return filas;
    }

    @Test
    @DisplayName("Catálogo: un tipo por cada tipo de información, con sus columnas")
    void listarTipos() {
        List<TipoInformeResponse> tipos = servicio.listarTipos();

        assertEquals(TipoInforme.values().length, tipos.size());
        assertEquals(TipoInforme.INSCRIPCIONES, tipos.get(0).codigo());
        assertTrue(tipos.stream().allMatch(t -> !t.columnas().isEmpty()));
        assertTrue(tipos.stream().filter(TipoInformeResponse::admiteTipoActividad)
                .allMatch(t -> t.codigo() == TipoInforme.ASISTENCIA || t.codigo() == TipoInforme.ACTIVIDADES));
    }

    @Test
    @DisplayName("Criterio 1: consulta con los filtros indicados y arma el informe")
    void generar() {
        when(informeRepository.consultar(any())).thenReturn(gastos());

        InformeResponse informe = servicio.generar(gastosDelEvento());

        ArgumentCaptor<ConsultasInformes.Consulta> consulta = ArgumentCaptor.forClass(ConsultasInformes.Consulta.class);
        verify(informeRepository).consultar(consulta.capture());
        assertEquals(5L, consulta.getValue().parametros().get("eventoId"));
        assertEquals(LocalDate.of(2026, 11, 1), consulta.getValue().parametros().get("fechaDesde"));
        assertTrue(consulta.getValue().sql().endsWith("LIMIT " + (InformeService.MAXIMO_FILAS + 1)));

        assertTrue(informe.hayDatos());
        assertEquals(2, informe.totalFilas());
        assertEquals(LocalDateTime.of(2026, 11, 28, 11, 14), informe.generadoEn());
        assertEquals("Congreso de Ingeniería (2026-2)", informe.filtros().get(1).valor());
        assertEquals(0, new BigDecimal("750000.25").compareTo((BigDecimal) informe.totales().get("valor")));
    }

    @Test
    @DisplayName("Criterio 2: sin resultados responde hayDatos=false y un mensaje, sin error")
    void generarSinDatos() {
        when(informeRepository.consultar(any())).thenReturn(List.of());

        InformeResponse informe = servicio.generar(gastosDelEvento());

        assertFalse(informe.hayDatos());
        assertTrue(informe.mensaje().startsWith("No hay gastos registrados para los filtros seleccionados."));
        assertTrue(informe.filas().isEmpty());
    }

    @Test
    @DisplayName("Evento o tipo de evento inexistente: 404 sin consultar")
    void eventoInexistente() {
        when(eventoRepository.findById(9L)).thenReturn(Optional.empty());
        when(tipoEventoRepository.findById(8L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.generar(
                new ParametrosInformeRequest(TipoInforme.GASTOS, 9L, null, null, null, null, null, null)));
        assertThrows(RecursoNoEncontradoException.class, () -> servicio.generar(
                new ParametrosInformeRequest(TipoInforme.GASTOS, null, null, 8L, null, null, null, null)));
        verify(informeRepository, never()).consultar(any());
    }

    @Test
    @DisplayName("Filtro por tipo de evento: aparece con su nombre")
    void tipoEvento() {
        when(informeRepository.consultar(any())).thenReturn(gastos());

        InformeResponse informe = servicio.generar(
                new ParametrosInformeRequest(TipoInforme.GASTOS, null, null, 2L, null, null, null, null));

        assertTrue(informe.filtros().stream().anyMatch(f -> "tipoEventoId".equals(f.parametro())
                && "Congreso".equals(f.valor())));
    }

    @Test
    @DisplayName("Más registros del máximo: pide acotar los filtros en lugar de entregar una parte")
    void demasiadoGrande() {
        List<Object[]> muchas = new ArrayList<>();
        for (int i = 0; i <= InformeService.MAXIMO_FILAS; i++) {
            muchas.add(new Object[0]);
        }
        when(informeRepository.consultar(any())).thenReturn(muchas);

        InformeException e = assertThrows(InformeException.class, () -> servicio.generar(gastosDelEvento()));

        assertEquals(InformeException.DEMASIADO_GRANDE, e.getCodigo());
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, e.getStatus());
        assertTrue(e.getMessage().contains("20.000"));
    }

    @Test
    @DisplayName("Criterio 3: exporta a PDF con el nombre del archivo y queda en la auditoría")
    void exportarPdf() {
        when(informeRepository.consultar(any())).thenReturn(gastos());
        when(generadorPdf.generar(any())).thenReturn(new byte[]{1, 2, 3});

        ArchivoInforme archivo = servicio.exportar(gastosDelEvento(), FormatoInforme.PDF);

        assertEquals("informe-gastos-congreso-de-ingenieria-2026-2-20261128-1114.pdf", archivo.nombre());
        assertEquals("application/pdf", archivo.tipoContenido());
        assertArrayEquals(new byte[]{1, 2, 3}, archivo.contenido());
        verify(generadorExcel, never()).generar(any());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> detalle = ArgumentCaptor.forClass(Map.class);
        verify(auditoriaService).registrar(eq(TipoOperacionAuditoria.INFORME_EXPORTADO), eq("informes"), eq(5L),
                detalle.capture());
        assertEquals("GASTOS", detalle.getValue().get("tipo"));
        assertEquals("PDF", detalle.getValue().get("formato"));
        assertEquals(2, detalle.getValue().get("registros"));
        assertEquals("Del 01/11/2026 al 30/11/2026", detalle.getValue().get("fechas"));
    }

    @Test
    @DisplayName("Criterio 3: exporta a Excel")
    void exportarExcel() {
        when(informeRepository.consultar(any())).thenReturn(gastos());
        when(generadorExcel.generar(any())).thenReturn(new byte[]{9});

        ArchivoInforme archivo = servicio.exportar(gastosDelEvento(), FormatoInforme.EXCEL);

        assertTrue(archivo.nombre().endsWith(".xlsx"));
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", archivo.tipoContenido());
        verify(generadorPdf, never()).generar(any());
    }

    @Test
    @DisplayName("Criterio 2: exportar un informe sin datos responde INFORME_SIN_DATOS y no genera archivo")
    void exportarSinDatos() {
        when(informeRepository.consultar(any())).thenReturn(List.of());

        InformeException e = assertThrows(InformeException.class,
                () -> servicio.exportar(gastosDelEvento(), FormatoInforme.PDF));

        assertEquals(InformeException.SIN_DATOS, e.getCodigo());
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
        verify(generadorPdf, never()).generar(any());
        verify(auditoriaService, never()).registrar(any(), anyString(), any(), anyMap());
    }

    @Test
    @DisplayName("Criterio 4: si el generador falla responde EXPORTACION_INFORME_FALLIDA (reintentable) y no audita")
    void exportarFallaGenerador() {
        when(informeRepository.consultar(any())).thenReturn(gastos());
        when(generadorExcel.generar(any())).thenThrow(new IllegalStateException("disco lleno"));

        InformeException e = assertThrows(InformeException.class,
                () -> servicio.exportar(gastosDelEvento(), FormatoInforme.EXCEL));

        assertEquals(InformeException.EXPORTACION_FALLIDA, e.getCodigo());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, e.getStatus());
        assertTrue(e.isReintentable());
        assertTrue(e.getMessage().contains("Intente exportarlo de nuevo"));
        verify(auditoriaService, never()).registrar(any(), anyString(), any(), anyMap());
    }

    @Test
    @DisplayName("Criterio 4: si la base de datos falla durante la exportación también se puede reintentar")
    void exportarFallaBaseDatos() {
        when(informeRepository.consultar(any())).thenThrow(new DataAccessResourceFailureException("conexión perdida"));

        InformeException e = assertThrows(InformeException.class,
                () -> servicio.exportar(gastosDelEvento(), FormatoInforme.PDF));

        assertEquals(InformeException.EXPORTACION_FALLIDA, e.getCodigo());
    }

    @Test
    @DisplayName("Criterio 4: si falla el registro en la auditoría no se entrega el archivo y se puede reintentar")
    void exportarFallaAuditoria() {
        when(informeRepository.consultar(any())).thenReturn(gastos());
        when(generadorPdf.generar(any())).thenReturn(new byte[]{1});
        doThrow(new DataAccessResourceFailureException("auditoría caída"))
                .when(auditoriaService).registrar(any(), anyString(), any(), anyMap());

        InformeException e = assertThrows(InformeException.class,
                () -> servicio.exportar(gastosDelEvento(), FormatoInforme.PDF));

        assertEquals(InformeException.EXPORTACION_FALLIDA, e.getCodigo());
        assertTrue(e.isReintentable());
    }

    @Test
    @DisplayName("Una consulta con columnas distintas al catálogo: 500 al generar y exportación fallida al exportar")
    void consultaInvalida() {
        when(informeRepository.consultar(any())).thenReturn(List.<Object[]>of(new Object[]{"solo una"}));

        InformeException alGenerar = assertThrows(InformeException.class, () -> servicio.generar(gastosDelEvento()));
        InformeException alExportar = assertThrows(InformeException.class,
                () -> servicio.exportar(gastosDelEvento(), FormatoInforme.EXCEL));

        assertEquals(InformeException.CONSULTA_INVALIDA, alGenerar.getCodigo());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, alGenerar.getStatus());
        assertEquals(InformeException.EXPORTACION_FALLIDA, alExportar.getCodigo());
        verify(generadorExcel, never()).generar(any());
    }

    @Test
    @DisplayName("Criterio 4: un archivo vacío cuenta como falla")
    void exportarArchivoVacio() {
        when(informeRepository.consultar(any())).thenReturn(gastos());
        when(generadorPdf.generar(any())).thenReturn(new byte[0]);

        InformeException e = assertThrows(InformeException.class,
                () -> servicio.exportar(gastosDelEvento(), FormatoInforme.PDF));

        assertEquals(InformeException.EXPORTACION_FALLIDA, e.getCodigo());
    }

    @Test
    @DisplayName("Generar es de solo lectura; ambas operaciones ven una sola foto de la base de datos")
    void transacciones() throws Exception {
        Transactional generar = InformeService.class.getMethod("generar", ParametrosInformeRequest.class)
                .getAnnotation(Transactional.class);
        Transactional exportar = InformeService.class
                .getMethod("exportar", ParametrosInformeRequest.class, FormatoInforme.class)
                .getAnnotation(Transactional.class);

        assertTrue(generar.readOnly());
        assertEquals(Isolation.REPEATABLE_READ, generar.isolation());
        assertFalse(exportar.readOnly(), "la auditoría escribe");
        assertEquals(Isolation.REPEATABLE_READ, exportar.isolation());
    }
}
