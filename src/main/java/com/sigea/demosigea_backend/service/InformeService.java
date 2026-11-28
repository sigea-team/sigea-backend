package com.sigea.demosigea_backend.service;

import com.sigea.demosigea_backend.dto.informe.ArchivoInforme;
import com.sigea.demosigea_backend.dto.informe.FiltroAplicadoResponse;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Informes parametrizables y su exportación a PDF y Excel (HU-30, RF52, RF53, CU-26).
 * <ul>
 *   <li><b>Criterio 1:</b> el informe se construye con el tipo de información elegido y los filtros indicados (evento,
 *       semestre, tipo de evento, rango de fechas, tipo de actividad y columnas). El rango se aplica a la fecha de
 *       referencia de cada tipo ({@link TipoInforme#getCampoFecha()}).</li>
 *   <li><b>Criterio 2:</b> si los filtros no arrojan resultados, el informe llega con {@code hayDatos=false} y un
 *       mensaje (200, no es un error); exportarlo responde 409 {@code INFORME_SIN_DATOS}.</li>
 *   <li><b>Criterio 3:</b> el archivo se genera con los mismos datos y columnas del informe, sin recortar valores
 *       ({@link GeneradorPdfInforme}, {@link GeneradorExcelInforme}). Si el informe supera
 *       {@value #MAXIMO_FILAS} registros se pide acotar los filtros (422 {@code INFORME_DEMASIADO_GRANDE}) en lugar
 *       de entregar una parte.</li>
 *   <li><b>Criterio 4:</b> si el archivo no se puede generar por un motivo técnico (falla del generador, de la base
 *       de datos, de la consulta o del registro en la auditoría), responde {@code EXPORTACION_INFORME_FALLIDA} con un
 *       mensaje para reintentar. Nada se guarda, así que reintentar con los mismos parámetros es seguro.</li>
 * </ul>
 * <p>
 * El informe se calcula en cada solicitud, en una transacción {@code REPEATABLE READ} (todas las cifras salen de la
 * misma foto de la base de datos). La exportación vuelve a consultar con los mismos parámetros, así que el archivo
 * refleja la información del momento en que se exporta (lo indica su fecha de generación). Cada exportación queda en
 * la auditoría ({@code INFORME_EXPORTADO}) porque los archivos pueden llevar datos personales.
 * </p>
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
@Service
public class InformeService {

    /** Máximo de registros de un informe. */
    public static final int MAXIMO_FILAS = 20_000;

    private static final Logger log = LoggerFactory.getLogger(InformeService.class);

    private final InformeRepository informeRepository;
    private final EventoRepository eventoRepository;
    private final TipoEventoRepository tipoEventoRepository;
    private final GeneradorPdfInforme generadorPdf;
    private final GeneradorExcelInforme generadorExcel;
    private final AuditoriaService auditoriaService;
    private final Clock clock;

    public InformeService(InformeRepository informeRepository, EventoRepository eventoRepository,
                          TipoEventoRepository tipoEventoRepository, GeneradorPdfInforme generadorPdf,
                          GeneradorExcelInforme generadorExcel, AuditoriaService auditoriaService, Clock clock) {
        this.informeRepository = informeRepository;
        this.eventoRepository = eventoRepository;
        this.tipoEventoRepository = tipoEventoRepository;
        this.generadorPdf = generadorPdf;
        this.generadorExcel = generadorExcel;
        this.auditoriaService = auditoriaService;
        this.clock = clock;
    }

    /** Tipos de información disponibles con sus columnas, para armar el formulario de parámetros. */
    public List<TipoInformeResponse> listarTipos() {
        List<TipoInformeResponse> tipos = new ArrayList<>();
        for (TipoInforme tipo : TipoInforme.values()) {
            tipos.add(new TipoInformeResponse(tipo, tipo.getTitulo(), tipo.getDescripcion(), tipo.getCampoFecha(),
                    tipo.isAdmiteTipoActividad(), ConsultasInformes.columnas(tipo)));
        }
        return tipos;
    }

    /**
     * Genera el informe (Criterios 1 y 2).
     *
     * @param parametros tipo de información y filtros.
     * @return informe; con {@code hayDatos=false} y un mensaje si los filtros no arrojan resultados.
     * @throws com.sigea.demosigea_backend.exception.SolicitudInvalidaException si los parámetros no son válidos.
     * @throws RecursoNoEncontradoException si el evento o el tipo de evento no existen.
     * @throws InformeException             {@code INFORME_DEMASIADO_GRANDE} si supera {@value #MAXIMO_FILAS}
     *                                      registros.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public InformeResponse generar(ParametrosInformeRequest parametros) {
        return construir(ReglasInforme.validar(parametros)).informe();
    }

    /**
     * Genera el informe y lo exporta (Criterios 3 y 4).
     *
     * @param parametros tipo de información y filtros (los mismos del informe generado).
     * @param formato    PDF o Excel.
     * @return archivo con su nombre y tipo.
     * @throws InformeException {@code INFORME_SIN_DATOS} si no hay datos, {@code INFORME_DEMASIADO_GRANDE} si supera
     *                          el máximo, o {@code EXPORTACION_INFORME_FALLIDA} si el archivo no se pudo generar.
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public ArchivoInforme exportar(ParametrosInformeRequest parametros, FormatoInforme formato) {
        ReglasInforme.Validados validados = ReglasInforme.validar(parametros);
        Construido construido;
        try {
            construido = construir(validados);
        } catch (DataAccessException e) {
            throw fallo(formato, e);
        } catch (InformeException e) {
            if (InformeException.CONSULTA_INVALIDA.equals(e.getCodigo())) {
                throw fallo(formato, e);
            }
            throw e;
        }
        InformeResponse informe = construido.informe();
        if (!informe.hayDatos()) {
            throw new InformeException(InformeException.SIN_DATOS, HttpStatus.CONFLICT,
                    informe.mensaje() + " No se generó el archivo.");
        }

        byte[] contenido;
        try {
            contenido = formato == FormatoInforme.PDF ? generadorPdf.generar(informe) : generadorExcel.generar(informe);
        } catch (RuntimeException e) {
            throw fallo(formato, e);
        }
        if (contenido == null || contenido.length == 0) {
            throw fallo(formato, new IllegalStateException("El generador devolvió un archivo vacío."));
        }

        String nombre = ReglasInforme.nombreArchivo(informe.tipo(), construido.nombreEvento(), informe.generadoEn(),
                formato);
        Map<String, Object> detalle = new LinkedHashMap<>();
        detalle.put("tipo", informe.tipo().name());
        detalle.put("formato", formato.name());
        detalle.put("archivo", nombre);
        detalle.put("registros", informe.totalFilas());
        detalle.put("columnas", informe.columnas().size());
        for (FiltroAplicadoResponse filtro : informe.filtros()) {
            if (!"tipo".equals(filtro.parametro())) {
                detalle.put(filtro.parametro(), filtro.valor());
            }
        }
        // Sin registro en la auditoría no se entrega el archivo (puede llevar datos personales, RNF07): si el registro
        // falla, la exportación se informa como fallida y se puede reintentar (Criterio 4).
        try {
            auditoriaService.registrar(TipoOperacionAuditoria.INFORME_EXPORTADO, "informes",
                    validados.criterios().eventoId(), detalle);
        } catch (RuntimeException e) {
            throw fallo(formato, e);
        }
        return new ArchivoInforme(nombre, formato.getTipoContenido(), contenido);
    }

    private record Construido(InformeResponse informe, String nombreEvento) {
    }

    private Construido construir(ReglasInforme.Validados v) {
        ConsultasInformes.Criterios c = v.criterios();
        String nombreEvento = null;
        if (c.eventoId() != null) {
            Evento evento = eventoRepository.findById(c.eventoId())
                    .orElseThrow(() -> new RecursoNoEncontradoException(
                            "No se encontró el evento con ID: " + c.eventoId()));
            nombreEvento = ReglasInforme.nombreEvento(evento.getNombre(), evento.getSemestre());
        }
        String nombreTipoEvento = null;
        if (c.tipoEventoId() != null) {
            TipoEvento tipoEvento = tipoEventoRepository.findById(c.tipoEventoId())
                    .orElseThrow(() -> new RecursoNoEncontradoException(
                            "No se encontró el tipo de evento con ID: " + c.tipoEventoId()));
            nombreTipoEvento = tipoEvento.getNombre();
        }

        List<Object[]> filas = informeRepository.consultar(ConsultasInformes.construir(c, MAXIMO_FILAS + 1));
        if (filas.size() > MAXIMO_FILAS) {
            throw new InformeException(InformeException.DEMASIADO_GRANDE, HttpStatus.UNPROCESSABLE_ENTITY,
                    "El informe supera los " + String.format(Locale.ROOT, "%,d", MAXIMO_FILAS).replace(',', '.')
                            + " registros. Acote los filtros (evento, semestre o rango de fechas) para generarlo "
                            + "completo.");
        }
        List<FiltroAplicadoResponse> filtros = ReglasInforme.filtrosAplicados(c, nombreEvento, nombreTipoEvento);
        InformeResponse informe = ReglasInforme.armar(v, filtros, filas, LocalDateTime.now(clock));
        return new Construido(informe, nombreEvento);
    }

    private static InformeException fallo(FormatoInforme formato, Exception causa) {
        log.error("Falló la exportación de un informe a {}", formato.getNombre(), causa);
        return new InformeException(InformeException.EXPORTACION_FALLIDA, HttpStatus.INTERNAL_SERVER_ERROR,
                "No se pudo generar el archivo " + formato.getNombre() + " del informe por un problema técnico. "
                        + "Intente exportarlo de nuevo.", causa);
    }
}
