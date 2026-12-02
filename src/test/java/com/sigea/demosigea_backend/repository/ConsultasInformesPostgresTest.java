package com.sigea.demosigea_backend.repository;

import com.sigea.demosigea_backend.model.TipoInforme;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ejecuta las consultas reales de los informes (HU-30) en PostgreSQL: los 10 tipos con varias combinaciones de
 * filtros. Comprueba que el SQL generado sea válido, que devuelva una columna por cada columna del catálogo y que los
 * indicadores por evento den lo mismo que el SQL del dashboard (HU-29).
 * <p>
 * Necesita una base con el esquema y los changesets aplicados (por ejemplo, la local después de arrancar el backend).
 * Solo corre si está definida la variable {@code SIGEA_TEST_DB_URL}; en el resto de casos (CI sin base de datos) se
 * omite. Ejemplo en PowerShell:
 * </p>
 * <pre>
 * $env:SIGEA_TEST_DB_URL="jdbc:postgresql://localhost:5432/sigea_bd_a9m2"
 * $env:SIGEA_TEST_DB_USER="postgres"
 * $env:SIGEA_TEST_DB_PASSWORD="postgres"
 * .\mvnw.cmd test -Dtest=ConsultasInformesPostgresTest
 * </pre>
 * Solo lee: no modifica la base.
 */
@EnabledIfEnvironmentVariable(named = "SIGEA_TEST_DB_URL", matches = ".+")
class ConsultasInformesPostgresTest {

    private static final Pattern PARAMETRO = Pattern.compile("(?<![:\\w]):([a-zA-Z]\\w*)");

    private static Connection conectar() throws SQLException {
        Connection conexion = DriverManager.getConnection(System.getenv("SIGEA_TEST_DB_URL"),
                System.getenv().getOrDefault("SIGEA_TEST_DB_USER", "postgres"),
                System.getenv().getOrDefault("SIGEA_TEST_DB_PASSWORD", "postgres"));
        conexion.setReadOnly(true);
        return conexion;
    }

    /** Pasa los parámetros con nombre a JDBC ({@code ?}) en el orden en que aparecen. */
    private static PreparedStatement preparar(Connection conexion, String sql, Map<String, Object> parametros)
            throws SQLException {
        List<Object> valores = new ArrayList<>();
        Matcher m = PARAMETRO.matcher(sql);
        StringBuilder jdbc = new StringBuilder();
        while (m.find()) {
            assertTrue(parametros.containsKey(m.group(1)), "parámetro sin valor: " + m.group(1));
            valores.add(parametros.get(m.group(1)));
            m.appendReplacement(jdbc, "?");
        }
        m.appendTail(jdbc);
        PreparedStatement sentencia = conexion.prepareStatement(jdbc.toString());
        for (int i = 0; i < valores.size(); i++) {
            sentencia.setObject(i + 1, valores.get(i));
        }
        return sentencia;
    }

    private static Long primerEvento(Connection conexion) throws SQLException {
        try (PreparedStatement s = conexion.prepareStatement("SELECT MIN(evento_id) FROM eventos");
             ResultSet r = s.executeQuery()) {
            r.next();
            long id = r.getLong(1);
            return r.wasNull() ? 1L : id;
        }
    }

    @Test
    @DisplayName("Los 10 tipos con todas las combinaciones de filtros se ejecutan y devuelven las columnas del catálogo")
    void todasLasConsultas() throws SQLException {
        try (Connection conexion = conectar()) {
            Long evento = primerEvento(conexion);
            LocalDate desde = LocalDate.of(2020, 1, 1);
            LocalDate hasta = LocalDate.of(2030, 12, 31);
            for (TipoInforme tipo : TipoInforme.values()) {
                String actividad = tipo.isAdmiteTipoActividad() ? "Taller" : null;
                List<ConsultasInformes.Criterios> combinaciones = List.of(
                        new ConsultasInformes.Criterios(tipo, null, null, null, null, null, null),
                        new ConsultasInformes.Criterios(tipo, evento, null, null, null, null, null),
                        new ConsultasInformes.Criterios(tipo, null, null, null, desde, hasta, null),
                        new ConsultasInformes.Criterios(tipo, null, null, null, desde, null, null),
                        new ConsultasInformes.Criterios(tipo, null, null, null, null, hasta, null),
                        new ConsultasInformes.Criterios(tipo, null, "2026-2", 1L, null, null, null),
                        new ConsultasInformes.Criterios(tipo, evento, "2026-2", 1L, desde, hasta, actividad));
                for (ConsultasInformes.Criterios criterios : combinaciones) {
                    ConsultasInformes.Consulta consulta = ConsultasInformes.construir(criterios, 20_001);
                    try (PreparedStatement s = preparar(conexion, consulta.sql(), consulta.parametros());
                         ResultSet r = s.executeQuery()) {
                        assertEquals(ConsultasInformes.columnas(tipo).size(), r.getMetaData().getColumnCount(),
                                tipo + " " + criterios);
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("Indicadores por evento: las mismas cifras que el SQL del dashboard (HU-29) para cada evento")
    void indicadoresIgualesAlDashboard() throws SQLException {
        try (Connection conexion = conectar()) {
            ConsultasInformes.Consulta informe = ConsultasInformes.construir(
                    new ConsultasInformes.Criterios(TipoInforme.INDICADORES, null, null, null, null, null, null), 20_001);
            List<Object[]> filas = new ArrayList<>();
            try (PreparedStatement s = preparar(conexion, informe.sql(), informe.parametros());
                 ResultSet r = s.executeQuery()) {
                while (r.next()) {
                    filas.add(new Object[]{r.getString(1), r.getBigDecimal(6)});
                }
            }
            List<Long> eventos = new ArrayList<>();
            try (PreparedStatement s = conexion.prepareStatement("SELECT evento_id FROM eventos ORDER BY fecha_inicio, evento_id");
                 ResultSet r = s.executeQuery()) {
                while (r.next()) {
                    eventos.add(r.getLong(1));
                }
            }
            assertEquals(eventos.size() * 16, filas.size());
            for (int e = 0; e < eventos.size(); e++) {
                try (PreparedStatement s = preparar(conexion, ConsultasIndicadoresEvento.CALCULO,
                        Map.of("eventoId", eventos.get(e)));
                     ResultSet r = s.executeQuery()) {
                    for (int i = 0; i < 16; i++) {
                        assertTrue(r.next());
                        BigDecimal esperado = r.getBigDecimal(4);
                        BigDecimal obtenido = (BigDecimal) filas.get(e * 16 + i)[1];
                        assertTrue(esperado == null ? obtenido == null : esperado.compareTo(obtenido) == 0,
                                "evento " + eventos.get(e) + ", indicador " + (i + 1));
                    }
                }
            }
        }
    }
}
