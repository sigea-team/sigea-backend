package com.sigea.demosigea_backend.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * HU-24: la hora de registro de la asistencia se muestra en hora de Colombia aunque el servidor esté en UTC.
 */
class ZonaHorariaTest {

    @Test
    @DisplayName("Una asistencia guardada a las 19:04 UTC se muestra a las 14:04 de Colombia")
    void utcAColombia() {
        LocalDateTime servidor = LocalDateTime.of(2026, 12, 2, 19, 4);

        assertEquals(LocalDateTime.of(2026, 12, 2, 14, 4), ZonaHoraria.aColombia(servidor, ZoneId.of("UTC")));
    }

    @Test
    @DisplayName("Pasada la medianoche UTC la fecha vuelve al día anterior en Colombia")
    void cambiaDeDia() {
        LocalDateTime servidor = LocalDateTime.of(2026, 12, 3, 2, 30);

        assertEquals(LocalDateTime.of(2026, 12, 2, 21, 30), ZonaHoraria.aColombia(servidor, ZoneId.of("Etc/UTC")));
    }

    @Test
    @DisplayName("Si el servidor ya está en hora de Colombia no se cambia nada")
    void servidorEnColombia() {
        LocalDateTime servidor = LocalDateTime.of(2026, 12, 2, 14, 4);

        assertEquals(servidor, ZonaHoraria.aColombia(servidor, ZoneId.of("America/Bogota")));
    }

    @Test
    @DisplayName("Sin zona explícita usa la del servidor")
    void usaZonaDelServidor() {
        LocalDateTime servidor = LocalDateTime.of(2026, 10, 21, 1, 30);
        LocalDateTime esperado = servidor.atZone(ZoneId.systemDefault())
                .withZoneSameInstant(ZoneId.of("America/Bogota")).toLocalDateTime();

        assertEquals(esperado, ZonaHoraria.aColombia(servidor));
    }

    @Test
    @DisplayName("Una fecha nula se mantiene nula")
    void nulo() {
        assertNull(ZonaHoraria.aColombia(null));
    }

    @Test
    @DisplayName("La expresión SQL convierte desde la zona del servidor a la de Colombia")
    void expresionSql() {
        assertEquals("((s.fecha_hora_registro) AT TIME ZONE 'UTC' AT TIME ZONE 'America/Bogota')",
                ZonaHoraria.sqlAColombia("s.fecha_hora_registro", ZoneOffset.UTC));
        assertEquals("((s.fecha_hora_registro) AT TIME ZONE 'UTC' AT TIME ZONE 'America/Bogota')",
                ZonaHoraria.sqlAColombia("s.fecha_hora_registro", ZoneId.of("Etc/UTC")));
        assertEquals("((s.fecha_hora_registro) AT TIME ZONE INTERVAL '-05:00' AT TIME ZONE 'America/Bogota')",
                ZonaHoraria.sqlAColombia("s.fecha_hora_registro", ZoneOffset.ofHours(-5)));
    }
}
