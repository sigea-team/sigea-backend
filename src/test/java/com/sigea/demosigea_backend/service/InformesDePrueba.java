package com.sigea.demosigea_backend.service;

import com.sigea.demosigea_backend.dto.informe.ColumnaInformeResponse;
import com.sigea.demosigea_backend.dto.informe.FiltroAplicadoResponse;
import com.sigea.demosigea_backend.dto.informe.InformeResponse;
import com.sigea.demosigea_backend.model.TipoDatoInforme;
import com.sigea.demosigea_backend.model.TipoInforme;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Informes armados a mano para las pruebas de los generadores (HU-30). */
final class InformesDePrueba {

    static final LocalDateTime GENERADO = LocalDateTime.of(2026, 11, 28, 11, 14);

    static final List<ColumnaInformeResponse> COLUMNAS = List.of(
            new ColumnaInformeResponse("participante", "Participante", TipoDatoInforme.TEXTO, false),
            new ColumnaInformeResponse("fecha", "Fecha", TipoDatoInforme.FECHA, false),
            new ColumnaInformeResponse("hora", "Hora", TipoDatoInforme.HORA, false),
            new ColumnaInformeResponse("registro", "Registro", TipoDatoInforme.FECHA_HORA, false),
            new ColumnaInformeResponse("cantidad", "Cantidad", TipoDatoInforme.ENTERO, true),
            new ColumnaInformeResponse("valor", "Valor", TipoDatoInforme.MONEDA, true),
            new ColumnaInformeResponse("tasa", "Tasa", TipoDatoInforme.PORCENTAJE, false));

    private InformesDePrueba() {
    }

    static Map<String, Object> fila(String participante, long cantidad, String valor) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("participante", participante);
        f.put("fecha", LocalDate.of(2026, 11, 10));
        f.put("hora", LocalTime.of(8, 0));
        f.put("registro", LocalDateTime.of(2026, 11, 10, 8, 5));
        f.put("cantidad", cantidad);
        f.put("valor", new BigDecimal(valor));
        f.put("tasa", new BigDecimal("87.50"));
        return f;
    }

    static InformeResponse informe(List<Map<String, Object>> filas) {
        return new InformeResponse(TipoInforme.ASISTENCIA, "Asistencia a actividades", "Descripción del informe",
                !filas.isEmpty(), null, GENERADO,
                List.of(new FiltroAplicadoResponse("eventoId", "Evento", "Congreso de Ingeniería (2026-2)")),
                COLUMNAS, filas.size(), filas, ReglasInforme.totales(COLUMNAS, filas));
    }

    static InformeResponse informe(int filas) {
        List<Map<String, Object>> lista = new ArrayList<>();
        for (int i = 0; i < filas; i++) {
            lista.add(fila("Participante " + i, i, "1000"));
        }
        return informe(lista);
    }
}
