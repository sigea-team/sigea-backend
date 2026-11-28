package com.sigea.demosigea_backend.repository;

import com.sigea.demosigea_backend.model.TipoInforme;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de {@link ConsultasInformes} (HU-30). Las consultas se probaron contra PostgreSQL 16 con el esquema y los
 * changesets del proyecto; aquí se revisa cómo se arman.
 */
class ConsultasInformesTest {

    private static final Pattern PARAMETRO = Pattern.compile("(?<![:\\w]):([a-zA-Z]\\w*)");

    private static ConsultasInformes.Criterios criterios(TipoInforme tipo) {
        return new ConsultasInformes.Criterios(tipo, null, null, null, null, null, null);
    }

    @Test
    @DisplayName("Sin filtros no hay parámetros ni marcas pendientes, y todos los tipos tienen columnas")
    void sinFiltros() {
        for (TipoInforme tipo : TipoInforme.values()) {
            ConsultasInformes.Consulta c = ConsultasInformes.construir(criterios(tipo), 101);
            assertTrue(c.parametros().isEmpty(), tipo.name());
            assertFalse(c.sql().contains("/*FILTROS*/"), tipo.name());
            assertFalse(c.sql().contains("/*FILTRO_FECHA*/"), tipo.name());
            assertFalse(PARAMETRO.matcher(c.sql()).find(), tipo + " no debe tener parámetros sin valor");
            assertTrue(c.sql().endsWith("LIMIT 101"), tipo.name());
            assertFalse(ConsultasInformes.columnas(tipo).isEmpty());
        }
    }

    @Test
    @DisplayName("Cada parámetro del SQL tiene valor y cada valor se usa (todos los filtros)")
    void parametrosCompletos() {
        for (TipoInforme tipo : TipoInforme.values()) {
            ConsultasInformes.Criterios c = new ConsultasInformes.Criterios(tipo, 5L, "2026-2", 2L,
                    LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30),
                    tipo.isAdmiteTipoActividad() ? "Taller" : null);
            ConsultasInformes.Consulta consulta = ConsultasInformes.construir(c, 10);
            Matcher m = PARAMETRO.matcher(consulta.sql());
            Set<String> usados = new HashSet<>();
            while (m.find()) {
                usados.add(m.group(1));
            }
            assertEquals(consulta.parametros().keySet(), usados, tipo.name());
        }
    }

    @Test
    @DisplayName("Rango sobre fecha y hora: desde el inicio del primer día hasta antes del día siguiente al último")
    void rangoMomento() {
        ConsultasInformes.Consulta c = ConsultasInformes.construir(new ConsultasInformes.Criterios(
                TipoInforme.INSCRIPCIONES, null, null, null, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 5),
                null), 10);

        Map<String, Object> p = c.parametros();
        assertEquals(LocalDateTime.of(2026, 11, 1, 0, 0), p.get("momentoDesde"));
        assertEquals(LocalDateTime.of(2026, 11, 6, 0, 0), p.get("momentoHasta"));
        assertTrue(c.sql().contains("i.fecha_inscripcion >= :momentoDesde"));
        assertTrue(c.sql().contains("i.fecha_inscripcion < :momentoHasta"));
    }

    @Test
    @DisplayName("Presupuesto: el rango limita los gastos sumados, no los rubros")
    void rangoPresupuestoEnSubconsulta() {
        ConsultasInformes.Consulta c = ConsultasInformes.construir(new ConsultasInformes.Criterios(
                TipoInforme.PRESUPUESTO, 5L, null, null, LocalDate.of(2026, 11, 1), null, null), 10);

        assertTrue(c.sql().contains("WHERE gx.rubro_id = r.rubro_id AND gx.fecha_gasto >= :fechaDesde"));
        assertTrue(c.sql().contains("WHERE 1 = 1 AND e.evento_id = :eventoId"));
    }

    @Test
    @DisplayName("Indicadores: usa el SQL del dashboard con el evento de cada fila y filtra eventos por cruce de fechas")
    void indicadores() {
        ConsultasInformes.Consulta c = ConsultasInformes.construir(new ConsultasInformes.Criterios(
                TipoInforme.INDICADORES, null, null, null, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30), null), 10);

        assertTrue(c.sql().contains("k.ev_id"));
        assertFalse(c.sql().contains(":eventoId"));
        assertTrue(c.sql().contains("e.fecha_fin >= :fechaDesde"));
        assertTrue(c.sql().contains("e.fecha_inicio <= :fechaHasta"));
    }

    @Test
    @DisplayName("Tipo de actividad: sin distinguir mayúsculas, y solo en los tipos que lo admiten")
    void tipoActividad() {
        ConsultasInformes.Consulta c = ConsultasInformes.construir(new ConsultasInformes.Criterios(
                TipoInforme.ASISTENCIA, null, null, null, null, null, "Taller"), 10);
        assertTrue(c.sql().contains("LOWER(TRIM(ta.nombre)) = LOWER(:tipoActividad)"));
        assertEquals("Taller", c.parametros().get("tipoActividad"));

        assertThrows(IllegalArgumentException.class, () -> ConsultasInformes.construir(new ConsultasInformes.Criterios(
                TipoInforme.GASTOS, null, null, null, null, null, "Taller"), 10));
    }

    @Test
    @DisplayName("Los valores de los filtros nunca van dentro del SQL")
    void sinValoresEnElSql() {
        ConsultasInformes.Consulta c = ConsultasInformes.construir(new ConsultasInformes.Criterios(
                TipoInforme.ACTIVIDADES, 5L, "2026-2'; DROP TABLE eventos; --", null, null, null, "x' OR '1'='1"), 10);
        assertFalse(c.sql().contains("DROP TABLE"));
        assertFalse(c.sql().contains("'1'='1"));
    }
}
