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
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Reglas de los informes parametrizables (HU-30), sin acceso a datos: validación de los parámetros, conversión de los
 * valores de la consulta, totales, filtros legibles, formato de los valores para el PDF y nombre del archivo.
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
final class ReglasInforme {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter SELLO_ARCHIVO = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm");
    private static final int MAXIMO_SLUG = 60;

    private ReglasInforme() {
    }

    /**
     * Parámetros validados.
     *
     * @param criterios filtros normalizados para la consulta.
     * @param indices   posición, en la consulta, de cada columna incluida.
     * @param columnas  columnas incluidas, en el orden del catálogo.
     */
    record Validados(ConsultasInformes.Criterios criterios, int[] indices, List<ColumnaInformeResponse> columnas) {
    }

    /**
     * Normaliza y valida los parámetros (Criterio 1).
     *
     * @throws SolicitudInvalidaException si falta el tipo, el semestre no tiene el formato AAAA-1 o AAAA-2, el rango
     *                                    está invertido, el tipo de actividad no aplica al tipo de informe o se pide
     *                                    una columna que no existe.
     */
    static Validados validar(ParametrosInformeRequest p) {
        if (p == null || p.tipo() == null) {
            throw new SolicitudInvalidaException("Seleccione el tipo de información del informe.");
        }
        TipoInforme tipo = p.tipo();
        String semestre = limpiar(p.semestre());
        ReglasFiltroPeriodo.validarSemestre(semestre);
        if (p.fechaDesde() != null && p.fechaHasta() != null && p.fechaDesde().isAfter(p.fechaHasta())) {
            throw new SolicitudInvalidaException("La fecha inicial del rango no puede ser posterior a la fecha final.");
        }
        String tipoActividad = limpiar(p.tipoActividad());
        if (tipoActividad != null) {
            tipoActividad = tipoActividad.replaceAll("\\s+", " ");
            if (!tipo.isAdmiteTipoActividad()) {
                throw new SolicitudInvalidaException("El filtro por tipo de actividad no aplica al informe de "
                        + minuscula(tipo.getTitulo()) + ".");
            }
        }

        List<ColumnaInformeResponse> disponibles = ConsultasInformes.columnas(tipo);
        Set<String> pedidas = new LinkedHashSet<>();
        if (p.columnas() != null) {
            for (String clave : p.columnas()) {
                String c = limpiar(clave);
                if (c != null) {
                    pedidas.add(c);
                }
            }
        }
        List<String> desconocidas = new ArrayList<>();
        for (String clave : pedidas) {
            if (disponibles.stream().noneMatch(col -> col.clave().equals(clave))) {
                desconocidas.add(clave);
            }
        }
        if (!desconocidas.isEmpty()) {
            throw new SolicitudInvalidaException("El informe de " + minuscula(tipo.getTitulo())
                    + " no tiene las columnas: " + String.join(", ", desconocidas) + ".");
        }
        List<ColumnaInformeResponse> columnas = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < disponibles.size(); i++) {
            ColumnaInformeResponse col = disponibles.get(i);
            if (pedidas.isEmpty() || pedidas.contains(col.clave())) {
                columnas.add(col);
                indices.add(i);
            }
        }
        ConsultasInformes.Criterios criterios = new ConsultasInformes.Criterios(tipo, p.eventoId(), semestre,
                p.tipoEventoId(), p.fechaDesde(), p.fechaHasta(), tipoActividad);
        return new Validados(criterios, indices.stream().mapToInt(Integer::intValue).toArray(),
                List.copyOf(columnas));
    }

    /**
     * Arma el informe con las filas de la consulta (Criterios 1 y 2).
     *
     * @param v          parámetros validados.
     * @param filtros    filtros legibles.
     * @param crudas     filas de la consulta (todas las columnas del tipo).
     * @param generadoEn momento de la consulta.
     */
    static InformeResponse armar(Validados v, List<FiltroAplicadoResponse> filtros, List<Object[]> crudas,
                                 LocalDateTime generadoEn) {
        TipoInforme tipo = v.criterios().tipo();
        int totalColumnas = ConsultasInformes.columnas(tipo).size();
        List<Map<String, Object>> filas = new ArrayList<>(crudas.size());
        for (Object[] cruda : crudas) {
            if (cruda.length != totalColumnas) {
                throw new InformeException(InformeException.CONSULTA_INVALIDA, HttpStatus.INTERNAL_SERVER_ERROR,
                        "No se pudo construir el informe de " + minuscula(tipo.getTitulo()) + " por un problema "
                                + "técnico (la consulta devolvió " + cruda.length + " columnas y se esperaban "
                                + totalColumnas + "). Informe al administrador del sistema.");
            }
            Map<String, Object> fila = new LinkedHashMap<>();
            for (int i = 0; i < v.columnas().size(); i++) {
                ColumnaInformeResponse col = v.columnas().get(i);
                fila.put(col.clave(), convertir(cruda[v.indices()[i]], col.tipo()));
            }
            filas.add(Collections.unmodifiableMap(fila));
        }
        boolean hayDatos = !filas.isEmpty();
        return new InformeResponse(tipo, tipo.getTitulo(), tipo.getDescripcion(), hayDatos,
                hayDatos ? null : tipo.getMensajeSinDatos() + " Pruebe con otro evento, otro rango de fechas u otros filtros.",
                generadoEn, List.copyOf(filtros), v.columnas(), filas.size(), Collections.unmodifiableList(filas),
                totales(v.columnas(), filas));
    }

    /** Total de cada columna sumable; vacío si no hay filas. Los valores nulos no suman. */
    static Map<String, Object> totales(List<ColumnaInformeResponse> columnas, List<Map<String, Object>> filas) {
        Map<String, Object> totales = new LinkedHashMap<>();
        if (filas.isEmpty()) {
            return totales;
        }
        for (ColumnaInformeResponse col : columnas) {
            if (!col.sumable()) {
                continue;
            }
            BigDecimal suma = BigDecimal.ZERO;
            for (Map<String, Object> fila : filas) {
                Object valor = fila.get(col.clave());
                if (valor instanceof BigDecimal b) {
                    suma = suma.add(b);
                } else if (valor instanceof Number n) {
                    suma = suma.add(BigDecimal.valueOf(n.longValue()));
                }
            }
            totales.put(col.clave(), col.tipo() == TipoDatoInforme.ENTERO ? (Object) suma.longValueExact() : suma);
        }
        return Collections.unmodifiableMap(totales);
    }

    /** Columna donde va la etiqueta «Total»: la primera que no se suma, o -1 si todas se suman. */
    static int columnaEtiquetaTotal(List<ColumnaInformeResponse> columnas) {
        for (int i = 0; i < columnas.size(); i++) {
            if (!columnas.get(i).sumable()) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Convierte el valor que llega de la consulta nativa al tipo de la columna. Acepta los tipos de {@code java.sql}
     * y {@code java.time}, según cómo los entregue el controlador de la base de datos.
     */
    static Object convertir(Object valor, TipoDatoInforme tipo) {
        if (valor == null) {
            return null;
        }
        return switch (tipo) {
            case TEXTO -> valor.toString();
            case ENTERO -> valor instanceof Number n ? (Object) aBigDecimal(n).setScale(0, RoundingMode.HALF_UP).longValueExact()
                    : Long.valueOf(valor.toString().trim());
            case DECIMAL, MONEDA, PORCENTAJE -> valor instanceof Number n ? aBigDecimal(n)
                    : new BigDecimal(valor.toString().trim());
            case FECHA -> aFecha(valor);
            case HORA -> aHora(valor);
            case FECHA_HORA -> aFechaHora(valor);
        };
    }

    private static BigDecimal aBigDecimal(Number n) {
        if (n instanceof BigDecimal b) {
            return b;
        }
        if (n instanceof BigInteger b) {
            return new BigDecimal(b);
        }
        if (n instanceof Double || n instanceof Float) {
            return BigDecimal.valueOf(n.doubleValue());
        }
        return BigDecimal.valueOf(n.longValue());
    }

    private static LocalDate aFecha(Object valor) {
        if (valor instanceof LocalDate d) {
            return d;
        }
        if (valor instanceof java.sql.Date d) {
            return d.toLocalDate();
        }
        if (valor instanceof CharSequence texto && texto.toString().trim().length() == 10) {
            return LocalDate.parse(texto.toString().trim());
        }
        return aFechaHora(valor).toLocalDate();
    }

    private static LocalTime aHora(Object valor) {
        if (valor instanceof LocalTime t) {
            return t;
        }
        if (valor instanceof java.sql.Time t) {
            return t.toLocalTime();
        }
        if (valor instanceof LocalDateTime t) {
            return t.toLocalTime();
        }
        return LocalTime.parse(valor.toString().trim());
    }

    private static LocalDateTime aFechaHora(Object valor) {
        if (valor instanceof LocalDateTime t) {
            return t;
        }
        if (valor instanceof java.sql.Timestamp t) {
            return t.toLocalDateTime();
        }
        if (valor instanceof LocalDate d) {
            return d.atStartOfDay();
        }
        if (valor instanceof java.sql.Date d) {
            return d.toLocalDate().atStartOfDay();
        }
        if (valor instanceof OffsetDateTime t) {
            return t.toLocalDateTime();
        }
        if (valor instanceof Instant t) {
            return LocalDateTime.ofInstant(t, ZoneId.systemDefault());
        }
        if (valor instanceof java.util.Date d) {
            return LocalDateTime.ofInstant(d.toInstant(), ZoneId.systemDefault());
        }
        return LocalDateTime.parse(valor.toString().trim().replace(' ', 'T'));
    }

    /**
     * Filtros aplicados, legibles, para la pantalla y el encabezado del archivo.
     *
     * @param c              filtros validados.
     * @param evento         nombre del evento con su semestre, o null si no se filtró por evento.
     * @param tipoEvento     nombre del tipo de evento, o null si no se filtró.
     */
    static List<FiltroAplicadoResponse> filtrosAplicados(ConsultasInformes.Criterios c, String evento,
                                                         String tipoEvento) {
        List<FiltroAplicadoResponse> filtros = new ArrayList<>();
        filtros.add(new FiltroAplicadoResponse("tipo", "Tipo de información", c.tipo().getTitulo()));
        filtros.add(new FiltroAplicadoResponse("eventoId", "Evento", evento != null ? evento : "Todos los eventos"));
        if (c.semestre() != null) {
            filtros.add(new FiltroAplicadoResponse("semestre", "Semestre", c.semestre()));
        }
        if (c.tipoEventoId() != null) {
            filtros.add(new FiltroAplicadoResponse("tipoEventoId", "Tipo de evento", tipoEvento));
        }
        String rango = "Rango de fechas (" + minuscula(c.tipo().getCampoFecha()) + ")";
        if (c.fechaDesde() != null && c.fechaHasta() != null) {
            filtros.add(new FiltroAplicadoResponse("fechas", rango,
                    "Del " + FECHA.format(c.fechaDesde()) + " al " + FECHA.format(c.fechaHasta())));
        } else if (c.fechaDesde() != null) {
            filtros.add(new FiltroAplicadoResponse("fechas", rango, "Desde el " + FECHA.format(c.fechaDesde())));
        } else if (c.fechaHasta() != null) {
            filtros.add(new FiltroAplicadoResponse("fechas", rango, "Hasta el " + FECHA.format(c.fechaHasta())));
        } else {
            filtros.add(new FiltroAplicadoResponse("fechas", rango, "Todas las fechas"));
        }
        if (c.tipoActividad() != null) {
            filtros.add(new FiltroAplicadoResponse("tipoActividad", "Tipo de actividad", c.tipoActividad()));
        }
        return filtros;
    }

    /** Nombre del evento con su semestre, como aparece en los filtros. */
    static String nombreEvento(String nombre, String semestre) {
        return semestre == null || semestre.isBlank() ? nombre : nombre + " (" + semestre + ")";
    }

    /**
     * Valor tal como se muestra en el PDF (formato colombiano): miles con punto, decimales con coma, fechas
     * dd/MM/yyyy. Nunca recorta el texto. Un valor nulo es una cadena vacía.
     */
    static String formatear(Object valor, TipoDatoInforme tipo) {
        if (valor == null) {
            return "";
        }
        return switch (tipo) {
            case TEXTO -> valor.toString();
            case ENTERO -> numero(valor, 0, 0);
            case DECIMAL -> numero(valor, 0, 2);
            case MONEDA -> moneda(valor);
            case PORCENTAJE -> numero(valor, 2, 2) + " %";
            case FECHA -> valor instanceof LocalDate d ? FECHA.format(d) : valor.toString();
            case HORA -> valor instanceof LocalTime t ? HORA.format(t) : valor.toString();
            case FECHA_HORA -> valor instanceof LocalDateTime t ? FECHA_HORA.format(t) : valor.toString();
        };
    }

    /** Momento de generación para el encabezado y el pie del archivo. */
    static String formatearMomento(LocalDateTime momento) {
        return FECHA_HORA.format(momento);
    }

    /** Pesos: sin decimales si el valor es entero y con dos si no; el signo va antes del símbolo. */
    private static String moneda(Object valor) {
        BigDecimal v = valor instanceof BigDecimal b ? b
                : valor instanceof Number n ? aBigDecimal(n) : new BigDecimal(valor.toString());
        boolean entero = v.stripTrailingZeros().scale() <= 0;
        String texto = "$ " + numero(v.abs(), entero ? 0 : 2, entero ? 0 : 2);
        return v.signum() < 0 ? "-" + texto : texto;
    }

    private static String numero(Object valor, int minimoDecimales, int maximoDecimales) {
        DecimalFormatSymbols simbolos = new DecimalFormatSymbols(Locale.ROOT);
        simbolos.setGroupingSeparator('.');
        simbolos.setDecimalSeparator(',');
        simbolos.setMinusSign('-');
        DecimalFormat formato = new DecimalFormat("#,##0", simbolos);
        formato.setMinimumFractionDigits(minimoDecimales);
        formato.setMaximumFractionDigits(maximoDecimales);
        formato.setRoundingMode(RoundingMode.HALF_UP);
        BigDecimal numero = valor instanceof BigDecimal b ? b
                : valor instanceof Number n ? aBigDecimal(n) : new BigDecimal(valor.toString());
        return formato.format(numero);
    }

    /**
     * Nombre del archivo: {@code informe-<tipo>-<evento o todos-los-eventos>-<aaaammdd-hhmm>.<extensión>}, sin
     * tildes ni espacios.
     */
    static String nombreArchivo(TipoInforme tipo, String evento, LocalDateTime generadoEn, FormatoInforme formato) {
        String sujeto = evento == null ? "todos-los-eventos" : slug(evento);
        if (sujeto.isEmpty()) {
            sujeto = "evento";
        }
        return "informe-" + slug(tipo.name()) + "-" + sujeto + "-" + SELLO_ARCHIVO.format(generadoEn) + "."
                + formato.getExtension();
    }

    static String slug(String texto) {
        String sinTildes = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        String s = sinTildes.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        if (s.length() > MAXIMO_SLUG) {
            s = s.substring(0, MAXIMO_SLUG).replaceAll("-+$", "");
        }
        return s;
    }

    private static String limpiar(String valor) {
        if (valor == null) {
            return null;
        }
        String v = valor.trim();
        return v.isEmpty() ? null : v;
    }

    private static String minuscula(String texto) {
        return texto.isEmpty() ? texto : Character.toLowerCase(texto.charAt(0)) + texto.substring(1);
    }
}
