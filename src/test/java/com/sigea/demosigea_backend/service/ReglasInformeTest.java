package com.sigea.demosigea_backend.service;

import com.sigea.demosigea_backend.dto.informe.ColumnaInformeResponse;
import com.sigea.demosigea_backend.dto.informe.FiltroAplicadoResponse;
import com.sigea.demosigea_backend.dto.informe.InformeResponse;
import com.sigea.demosigea_backend.dto.informe.ParametrosInformeRequest;
import com.sigea.demosigea_backend.exception.InformeException;
import com.sigea.demosigea_backend.exception.SolicitudInvalidaException;
import com.sigea.demosigea_backend.model.FormatoInforme;
import com.sigea.demosigea_backend.model.TipoDatoInforme;
import com.sigea.demosigea_backend.model.TipoInforme;
import com.sigea.demosigea_backend.repository.ConsultasInformes;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de {@link ReglasInforme} (HU-30).
 */
class ReglasInformeTest {

    private static ParametrosInformeRequest parametros(TipoInforme tipo, String semestre, LocalDate desde,
                                                       LocalDate hasta, String tipoActividad, List<String> columnas) {
        return new ParametrosInformeRequest(tipo, 5L, semestre, null, desde, hasta, tipoActividad, columnas);
    }

    @Test
    @DisplayName("Criterio 1: normaliza los filtros y, sin columnas elegidas, incluye todas")
    void validarNormaliza() {
        ReglasInforme.Validados v = ReglasInforme.validar(parametros(TipoInforme.ACTIVIDADES, " 2026-2 ",
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), "  Taller   de   IA ", null));

        assertEquals("2026-2", v.criterios().semestre());
        assertEquals("Taller de IA", v.criterios().tipoActividad());
        assertEquals(Long.valueOf(5L), v.criterios().eventoId());
        assertEquals(ConsultasInformes.columnas(TipoInforme.ACTIVIDADES), v.columnas());
        assertEquals(v.columnas().size(), v.indices().length);
    }

    @Test
    @DisplayName("Columnas elegidas: en el orden del catálogo, sin repetir")
    void columnasElegidas() {
        ReglasInforme.Validados v = ReglasInforme.validar(parametros(TipoInforme.INSCRIPCIONES, null, null, null, null,
                List.of("correo", " participante ", "correo")));

        assertEquals(List.of("participante", "correo"), v.columnas().stream().map(ColumnaInformeResponse::clave).toList());
        assertEquals(2, v.indices()[0]);
        assertEquals(5, v.indices()[1]);
    }

    @Test
    @DisplayName("Rechaza tipo faltante, semestre inválido, rango invertido, columna desconocida y tipo de actividad que no aplica")
    void validaciones() {
        assertThrows(SolicitudInvalidaException.class, () -> ReglasInforme.validar(
                new ParametrosInformeRequest(null, null, null, null, null, null, null, null)));
        assertThrows(SolicitudInvalidaException.class, () -> ReglasInforme.validar(
                parametros(TipoInforme.INSCRIPCIONES, "2026-3", null, null, null, null)));
        assertThrows(SolicitudInvalidaException.class, () -> ReglasInforme.validar(parametros(TipoInforme.INSCRIPCIONES,
                null, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 11, 1), null, null)));
        SolicitudInvalidaException columna = assertThrows(SolicitudInvalidaException.class, () -> ReglasInforme.validar(
                parametros(TipoInforme.GASTOS, null, null, null, null, List.of("valor", "inventada"))));
        assertTrue(columna.getMessage().contains("inventada"));
        SolicitudInvalidaException actividad = assertThrows(SolicitudInvalidaException.class, () -> ReglasInforme.validar(
                parametros(TipoInforme.GASTOS, null, null, null, "Taller", null)));
        assertTrue(actividad.getMessage().contains("no aplica"));
    }

    @Test
    @DisplayName("El rango de un solo día es válido")
    void rangoDeUnDia() {
        LocalDate dia = LocalDate.of(2026, 11, 10);
        ReglasInforme.Validados v = ReglasInforme.validar(parametros(TipoInforme.GASTOS, null, dia, dia, null, null));
        assertEquals(dia, v.criterios().fechaDesde());
        assertEquals(dia, v.criterios().fechaHasta());
    }

    @Test
    @DisplayName("Convierte los tipos de java.sql y java.time que entrega la consulta nativa")
    void convertir() {
        assertEquals(3L, ReglasInforme.convertir(3, TipoDatoInforme.ENTERO));
        assertEquals(3L, ReglasInforme.convertir(new BigDecimal("3"), TipoDatoInforme.ENTERO));
        assertEquals(new BigDecimal("8.50"), ReglasInforme.convertir(new BigDecimal("8.50"), TipoDatoInforme.DECIMAL));
        assertEquals(new BigDecimal("7"), ReglasInforme.convertir(7L, TipoDatoInforme.MONEDA));
        assertEquals(LocalDate.of(2026, 11, 10), ReglasInforme.convertir(Date.valueOf("2026-11-10"), TipoDatoInforme.FECHA));
        assertEquals(LocalDate.of(2026, 11, 10), ReglasInforme.convertir("2026-11-10", TipoDatoInforme.FECHA));
        assertEquals(LocalTime.of(8, 0), ReglasInforme.convertir(Time.valueOf("08:00:00"), TipoDatoInforme.HORA));
        assertEquals(LocalDateTime.of(2026, 11, 10, 8, 5),
                ReglasInforme.convertir(Timestamp.valueOf("2026-11-10 08:05:00"), TipoDatoInforme.FECHA_HORA));
        assertEquals(LocalDateTime.of(2026, 11, 10, 8, 5),
                ReglasInforme.convertir(LocalDateTime.of(2026, 11, 10, 8, 5), TipoDatoInforme.FECHA_HORA));
        assertNull(ReglasInforme.convertir(null, TipoDatoInforme.TEXTO));
    }

    @Test
    @DisplayName("Criterio 2: sin filas, hayDatos=false, mensaje y sin totales")
    void armarSinDatos() {
        ReglasInforme.Validados v = ReglasInforme.validar(ParametrosInformeRequest.de(TipoInforme.GASTOS));
        InformeResponse informe = ReglasInforme.armar(v, List.of(), List.of(), LocalDateTime.of(2026, 11, 28, 11, 14));

        assertFalse(informe.hayDatos());
        assertEquals(0, informe.totalFilas());
        assertTrue(informe.mensaje().startsWith(TipoInforme.GASTOS.getMensajeSinDatos()));
        assertTrue(informe.totales().isEmpty());
    }

    @Test
    @DisplayName("Criterio 1: arma las filas con las columnas elegidas y suma las columnas sumables")
    void armarConDatos() {
        ReglasInforme.Validados v = ReglasInforme.validar(new ParametrosInformeRequest(TipoInforme.GASTOS, null, null,
                null, null, null, null, List.of("rubro", "valor", "fechaGasto")));
        List<Object[]> filas = new ArrayList<>();
        filas.add(new Object[]{"Congreso", "2026-2", "Refrigerios", "Día 1", Date.valueOf("2026-11-10"),
                new BigDecimal("400000.00"), "Sí", "Ana"});
        filas.add(new Object[]{"Congreso", "2026-2", "Refrigerios", "Día 2", Date.valueOf("2026-11-11"),
                new BigDecimal("350000.25"), "No", null});

        InformeResponse informe = ReglasInforme.armar(v, List.of(), filas, LocalDateTime.of(2026, 11, 28, 11, 14));

        assertTrue(informe.hayDatos());
        assertNull(informe.mensaje());
        assertEquals(2, informe.totalFilas());
        assertEquals(List.of("rubro", "fechaGasto", "valor"), List.copyOf(informe.filas().get(0).keySet()));
        assertEquals(LocalDate.of(2026, 11, 11), informe.filas().get(1).get("fechaGasto"));
        assertEquals(0, new BigDecimal("750000.25").compareTo((BigDecimal) informe.totales().get("valor")));
    }

    @Test
    @DisplayName("Una consulta con un número de columnas distinto al catálogo responde INFORME_CONSULTA_INVALIDA (500)")
    void columnasDescuadradas() {
        ReglasInforme.Validados v = ReglasInforme.validar(ParametrosInformeRequest.de(TipoInforme.GASTOS));
        List<Object[]> filas = List.<Object[]>of(new Object[]{"solo una"});
        InformeException e = assertThrows(InformeException.class,
                () -> ReglasInforme.armar(v, List.of(), filas, LocalDateTime.now()));
        assertEquals(InformeException.CONSULTA_INVALIDA, e.getCodigo());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, e.getStatus());
    }

    @Test
    @DisplayName("Totales: los enteros quedan como Long y los nulos no suman")
    void totales() {
        List<ColumnaInformeResponse> columnas = List.of(
                new ColumnaInformeResponse("n", "N", TipoDatoInforme.ENTERO, true),
                new ColumnaInformeResponse("t", "T", TipoDatoInforme.TEXTO, false));
        Map<String, Object> f1 = new java.util.HashMap<>(Map.of("n", 2L, "t", "a"));
        Map<String, Object> f2 = new java.util.HashMap<>();
        f2.put("n", null);
        f2.put("t", "b");

        Map<String, Object> totales = ReglasInforme.totales(columnas, List.of(f1, f2));

        assertEquals(Map.of("n", 2L), totales);
        assertEquals(1, ReglasInforme.columnaEtiquetaTotal(columnas));
    }

    @Test
    @DisplayName("Filtros legibles para la pantalla y el archivo")
    void filtrosAplicados() {
        ConsultasInformes.Criterios c = new ConsultasInformes.Criterios(TipoInforme.ASISTENCIA, 5L, "2026-2", 2L,
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), "Taller");

        List<FiltroAplicadoResponse> filtros = ReglasInforme.filtrosAplicados(c, "Congreso (2026-2)", "Congreso");

        assertEquals(List.of("tipo", "eventoId", "semestre", "tipoEventoId", "fechas", "tipoActividad"),
                filtros.stream().map(FiltroAplicadoResponse::parametro).toList());
        assertEquals("Del 01/11/2026 al 30/11/2026", filtros.get(4).valor());
        assertEquals("Rango de fechas (fecha de registro de la asistencia)", filtros.get(4).etiqueta());

        List<FiltroAplicadoResponse> sinFiltros = ReglasInforme.filtrosAplicados(
                new ConsultasInformes.Criterios(TipoInforme.GASTOS, null, null, null, null, null, null), null, null);
        assertEquals("Todos los eventos", sinFiltros.get(1).valor());
        assertEquals("Todas las fechas", sinFiltros.get(2).valor());
    }

    @Test
    @DisplayName("Formato colombiano para el PDF, sin recortar texto")
    void formatear() {
        assertEquals("1.234.567", ReglasInforme.formatear(1234567L, TipoDatoInforme.ENTERO));
        assertEquals("$ 1.234.567", ReglasInforme.formatear(new BigDecimal("1234567.00"), TipoDatoInforme.MONEDA));
        assertEquals("$ 8.500,50", ReglasInforme.formatear(new BigDecimal("8500.5"), TipoDatoInforme.MONEDA));
        assertEquals("-$ 1.000", ReglasInforme.formatear(new BigDecimal("-1000"), TipoDatoInforme.MONEDA));
        assertEquals("87,50 %", ReglasInforme.formatear(new BigDecimal("87.5"), TipoDatoInforme.PORCENTAJE));
        assertEquals("8,5", ReglasInforme.formatear(new BigDecimal("8.50"), TipoDatoInforme.DECIMAL));
        assertEquals("10/11/2026", ReglasInforme.formatear(LocalDate.of(2026, 11, 10), TipoDatoInforme.FECHA));
        assertEquals("08:05", ReglasInforme.formatear(LocalTime.of(8, 5), TipoDatoInforme.HORA));
        assertEquals("10/11/2026 08:05",
                ReglasInforme.formatear(LocalDateTime.of(2026, 11, 10, 8, 5), TipoDatoInforme.FECHA_HORA));
        assertEquals("", ReglasInforme.formatear(null, TipoDatoInforme.TEXTO));
        String largo = "x".repeat(5000);
        assertEquals(largo, ReglasInforme.formatear(largo, TipoDatoInforme.TEXTO));
    }

    @Test
    @DisplayName("Nombre del archivo sin tildes ni espacios")
    void nombreArchivo() {
        LocalDateTime momento = LocalDateTime.of(2026, 11, 28, 11, 14);
        assertEquals("informe-inscripciones-congreso-de-ingenieria-de-sistemas-2026-2-20261128-1114.pdf",
                ReglasInforme.nombreArchivo(TipoInforme.INSCRIPCIONES, "Congreso de Ingeniería de Sistemas (2026-2)",
                        momento, FormatoInforme.PDF));
        assertEquals("informe-gastos-todos-los-eventos-20261128-1114.xlsx",
                ReglasInforme.nombreArchivo(TipoInforme.GASTOS, null, momento, FormatoInforme.EXCEL));
        assertTrue(ReglasInforme.slug("a".repeat(100)).length() <= 60);
    }
}
