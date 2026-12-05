package com.sigea.demosigea_backend.util;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * Conversión de fechas guardadas con la hora del servidor a la hora de Colombia.
 * <p>
 * Las fechas que se registran con {@code LocalDateTime.now()} quedan en la zona del servidor. En Railway esa zona es
 * UTC, así que una asistencia tomada a las 14:04 en Cúcuta se guardaba como 19:04. Se convierten al mostrarlas, igual
 * que la fecha de la auditoría (HU-03), para que los registros que ya existen también se vean bien y no haya que
 * cambiar la zona de toda la aplicación.
 * </p>
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
public final class ZonaHoraria {

    /** Zona en la que se muestran las fechas a los usuarios. */
    public static final ZoneId COLOMBIA = ZoneId.of("America/Bogota");

    private ZonaHoraria() {
    }

    /**
     * Pasa una fecha guardada con la hora del servidor a la hora de Colombia.
     *
     * @param fechaServidor fecha en la zona del servidor; puede ser null.
     * @return la misma fecha en hora de Colombia, o null.
     */
    public static LocalDateTime aColombia(LocalDateTime fechaServidor) {
        return aColombia(fechaServidor, ZoneId.systemDefault());
    }

    /**
     * Pasa una fecha de la zona indicada a la hora de Colombia.
     *
     * @param fecha        fecha sin zona; puede ser null.
     * @param zonaServidor zona en la que se guardó la fecha.
     * @return la misma fecha en hora de Colombia, o null.
     */
    public static LocalDateTime aColombia(LocalDateTime fecha, ZoneId zonaServidor) {
        if (fecha == null) {
            return null;
        }
        return fecha.atZone(zonaServidor).withZoneSameInstant(COLOMBIA).toLocalDateTime();
    }

    /**
     * Expresión de PostgreSQL que pasa una columna {@code TIMESTAMP} guardada con la hora del servidor a la hora de
     * Colombia. Se usa en los informes, que leen la base con SQL nativo.
     *
     * @param columna columna o expresión {@code TIMESTAMP} (sin zona).
     * @return expresión SQL con la fecha en hora de Colombia.
     */
    public static String sqlAColombia(String columna) {
        return sqlAColombia(columna, ZoneId.systemDefault());
    }

    /**
     * Igual que {@link #sqlAColombia(String)}, con la zona del servidor explícita (para las pruebas).
     *
     * @param columna      columna o expresión {@code TIMESTAMP} (sin zona).
     * @param zonaServidor zona en la que se guardó la fecha.
     * @return expresión SQL con la fecha en hora de Colombia.
     */
    public static String sqlAColombia(String columna, ZoneId zonaServidor) {
        return "((" + columna + ") AT TIME ZONE " + zonaParaPostgres(zonaServidor) + " AT TIME ZONE '"
                + COLOMBIA.getId() + "')";
    }

    /**
     * Zona escrita como la entiende PostgreSQL. Las zonas con nombre (America/Bogota, Etc/UTC) van como texto; los
     * desfases fijos van como {@code INTERVAL}, porque PostgreSQL lee al revés el signo de textos como "+05:00".
     */
    private static String zonaParaPostgres(ZoneId zona) {
        ZoneId normalizada = zona.normalized();
        if (normalizada instanceof ZoneOffset desfase) {
            if (desfase.getTotalSeconds() == 0) {
                return "'UTC'";
            }
            return "INTERVAL '" + desfase.getId() + "'";
        }
        String id = normalizada.getId();
        if (!id.matches("[A-Za-z0-9_+\\-/]+")) {
            throw new IllegalStateException("Zona horaria del servidor no soportada: " + id);
        }
        return "'" + id + "'";
    }
}
