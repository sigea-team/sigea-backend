package com.sigea.demosigea_backend.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.sigea.demosigea_backend.dto.actividad.ProgramacionRechazadaResponse;
import com.sigea.demosigea_backend.dto.agenda.AgendaRechazadaResponse;
import com.sigea.demosigea_backend.dto.observacion.AprobacionRechazadaResponse;
import com.sigea.demosigea_backend.dto.asistencia.AsistenciaRechazadaResponse;
import com.sigea.demosigea_backend.dto.auth.ErrorResponse;
import com.sigea.demosigea_backend.dto.conferencista.ConflictoConferencistaResponse;
import com.sigea.demosigea_backend.dto.memoria.CierreConPendientesResponse;
import com.sigea.demosigea_backend.service.MemoriaHistoricaReglas;
import com.sigea.demosigea_backend.service.RegistroIntentosHistoricosService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Manejador global de excepciones para la API REST de SIGEA.
 * <p>
 * Captura y procesa las excepciones lanzadas por los controladores y la lógica
 * de negocio, transformándolas en respuestas HTTP estandarizadas mediante el DTO
 * {@link ErrorResponse}. Garantiza una estructura uniforme de errores para el consumo
 * por parte del cliente frontend.
 * </p>
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * HU-28: registra en la auditoría los intentos rechazados sobre la memoria histórica. Es opcional para que las
     * pruebas que crean el manejador con {@code new GlobalExceptionHandler()} sigan funcionando.
     */
    private RegistroIntentosHistoricosService registroIntentosHistoricos;

    @Autowired(required = false)
    public void setRegistroIntentosHistoricos(RegistroIntentosHistoricosService registroIntentosHistoricos) {
        this.registroIntentosHistoricos = registroIntentosHistoricos;
    }

    /**
     * Captura las fallas de validación de Bean Validation (campos obligatorios, formatos, etc.).
     * Mapea cada campo no válido con su respectivo mensaje de error.
     *
     * @param ex Excepción lanzada cuando la validación de un argumento de método falla.
     * @return {@link ResponseEntity} con estado 400 BAD_REQUEST y el detalle de los campos inválidos.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationExceptions(MethodArgumentNotValidException ex) {
        Map<String, String> errores = new HashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errores.put(error.getField(), error.getDefaultMessage());
            String field = error.getField();
            if (field.contains(".")) {
                String subField = field.substring(field.lastIndexOf('.') + 1);
                errores.putIfAbsent(subField, error.getDefaultMessage());
            }
        }

        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.BAD_REQUEST.value(),
                HttpStatus.BAD_REQUEST.getReasonPhrase(),
                "Los datos enviados no cumplen con los requisitos o políticas exigidas.",
                "VALIDACION_FALLIDA",
                null,
                errores
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    /**
     * Gestiona los intentos de registro o creación de recursos repetidos en el sistema.
     *
     * @param ex Excepción personalizada para recursos duplicados (ej. correo o documento registrado).
     * @return {@link ResponseEntity} con estado 409 CONFLICT y el mensaje descriptivo.
     */
    @ExceptionHandler(RecursoDuplicadoException.class)
    public ResponseEntity<ErrorResponse> handleRecursoDuplicado(RecursoDuplicadoException ex) {
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.CONFLICT.value(),
                HttpStatus.CONFLICT.getReasonPhrase(),
                ex.getMessage(),
                "CUENTA_YA_EXISTE",
                null,
                null
        );
        return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
    }

    /**
     * HU-06, Criterio 2: la persona ya es miembro vigente del comité organizador del evento.
     * Al ser subclase de {@link RecursoDuplicadoException}, Spring elige este manejador por ser
     * el más específico, y se responde con un código propio en lugar de CUENTA_YA_EXISTE.
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código MIEMBRO_COMITE_DUPLICADO.
     */
    @ExceptionHandler(MiembroComiteDuplicadoException.class)
    public ResponseEntity<ErrorResponse> handleMiembroComiteDuplicado(MiembroComiteDuplicadoException ex,
                                                                      HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "MIEMBRO_COMITE_DUPLICADO", request);
    }

    /**
     * HU-07: ya existe un rubro vigente con ese nombre en el presupuesto preliminar del evento.
     * Al ser subclase de {@link RecursoDuplicadoException}, Spring elige este manejador por ser
     * el más específico.
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código RUBRO_DUPLICADO.
     */
    @ExceptionHandler(RubroDuplicadoException.class)
    public ResponseEntity<ErrorResponse> handleRubroDuplicado(RubroDuplicadoException ex,
                                                              HttpServletRequest request) {
           return construir(HttpStatus.CONFLICT, ex.getMessage(), "RUBRO_DUPLICADO", request);
    }

    /**
     * HU-05, Criterio 3: ya existe un tipo de actividad o una línea temática con ese nombre en el evento.
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código PARAMETRO_DUPLICADO.
     */
    @ExceptionHandler(ParametroEventoDuplicadoException.class)
    public ResponseEntity<ErrorResponse> handleParametroDuplicado(ParametroEventoDuplicadoException ex,
                                                                  HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "PARAMETRO_DUPLICADO", request);
    }

    /**
     * HU-05, Criterio 2: el tipo de actividad o la línea temática está en uso y no puede eliminarse.
     * Al ser subclase de {@link OperacionNoPermitidaException}, Spring elige este manejador por ser
     * el más específico.
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código PARAMETRO_EN_USO.
     */
    @ExceptionHandler(ParametroEventoEnUsoException.class)
    public ResponseEntity<ErrorResponse> handleParametroEnUso(ParametroEventoEnUsoException ex,
                                                              HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "PARAMETRO_EN_USO", request);
    }

    /**
     * HU-12, Criterio 3: el documento o el correo ya pertenecen a una persona registrada. Además del
     * mensaje se devuelve la persona encontrada ({@code coincidencia}) para que el frontend ofrezca
     * asociarla al evento en lugar de crear un duplicado.
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código CONFERENCISTA_EXISTENTE.
     */
    @ExceptionHandler(ConferencistaExistenteException.class)
    public ResponseEntity<ConflictoConferencistaResponse> handleConferencistaExistente(
            ConferencistaExistenteException ex, HttpServletRequest request) {
        ConflictoConferencistaResponse response = new ConflictoConferencistaResponse(
                LocalDateTime.now(),
                HttpStatus.CONFLICT.value(),
                HttpStatus.CONFLICT.getReasonPhrase(),
                ex.getMessage(),
                "CONFERENCISTA_EXISTENTE",
                request != null ? request.getRequestURI() : null,
                ex.getCoincidencia()
        );
        return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
    }

    /**
     * HU-12: ya hay una invitación vigente para ese correo en el evento.
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código INVITACION_PENDIENTE.
     */
    @ExceptionHandler(InvitacionPendienteException.class)
    public ResponseEntity<ErrorResponse> handleInvitacionPendiente(InvitacionPendienteException ex,
                                                                   HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "INVITACION_PENDIENTE", request);
    }

    /**
     * HU-12: el enlace de invitación venció, ya se usó, fue cancelado o el evento ya no recibe
     * conferencistas.
     *
     * @return {@link ResponseEntity} con estado 410 GONE y el código de la causa.
     */
    @ExceptionHandler(InvitacionNoDisponibleException.class)
    public ResponseEntity<ErrorResponse> handleInvitacionNoDisponible(InvitacionNoDisponibleException ex,
                                                                      HttpServletRequest request) {
        return construir(HttpStatus.GONE, ex.getMessage(), ex.getCodigo(), request);
    }

    /**
     * HU-12, Criterio 3: el conferencista ya está asociado al evento.
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código CONFERENCISTA_YA_ASOCIADO.
     */
    @ExceptionHandler(ConferencistaYaAsociadoException.class)
    public ResponseEntity<ErrorResponse> handleConferencistaYaAsociado(ConferencistaYaAsociadoException ex,
                                                                       HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "CONFERENCISTA_YA_ASOCIADO", request);
    }

    /**
     * HU-12: al actualizar un conferencista, el documento o el correo pertenecen a otra persona.
     * En {@code erroresValidacion} se indica el campo en conflicto.
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código DATOS_PERSONA_DUPLICADOS.
     */
    @ExceptionHandler(DatosPersonaDuplicadosException.class)
    public ResponseEntity<ErrorResponse> handleDatosPersonaDuplicados(DatosPersonaDuplicadosException ex,
                                                                      HttpServletRequest request) {
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.CONFLICT.value(),
                HttpStatus.CONFLICT.getReasonPhrase(),
                ex.getMessage(),
                "DATOS_PERSONA_DUPLICADOS",
                null,
                ex.getCampo() != null ? Map.of(ex.getCampo(), ex.getMessage()) : null,
                request != null ? request.getRequestURI() : null,
                null
        );
        return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
    }

    /**
     * HU-12, Criterio 2: reglas de los datos del conferencista que no cubre Bean Validation
     * (años futuros, trayectoria faltante, correo vinculado a una cuenta). Se responde igual que
     * un error de validación, con el detalle por campo.
     *
     * @return {@link ResponseEntity} con estado 400 BAD_REQUEST y código VALIDACION_FALLIDA.
     */
    @ExceptionHandler(DatosConferencistaInvalidosException.class)
    public ResponseEntity<ErrorResponse> handleDatosConferencistaInvalidos(DatosConferencistaInvalidosException ex,
                                                                           HttpServletRequest request) {
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.BAD_REQUEST.value(),
                HttpStatus.BAD_REQUEST.getReasonPhrase(),
                ex.getMessage(),
                "VALIDACION_FALLIDA",
                null,
                ex.getCampos(),
                request != null ? request.getRequestURI() : null,
                null
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    /**
     * Maneja el acceso o autenticación de cuentas cuyos correos no han completado el flujo de verificación.
     * Adjunta la dirección de correo involucrada para facilitar reenvíos desde la interfaz gráfica.
     *
     * @param ex Excepción de correo no verificado.
     * @return {@link ResponseEntity} con estado 403 FORBIDDEN, el correo del usuario y el código de error.
     */
    @ExceptionHandler(CorreoNoVerificadoException.class)
    public ResponseEntity<ErrorResponse> handleCorreoNoVerificado(CorreoNoVerificadoException ex) {
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.FORBIDDEN.value(),
                HttpStatus.FORBIDDEN.getReasonPhrase(),
                ex.getMessage(),
                "CORREO_NO_VERIFICADO",
                ex.getCorreo(),
                null
        );
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
    }

    /**
     * Procesa los fallos de autenticación cuando el usuario o clave ingresados son incorrectos.
     *
     * @param ex Excepción lanzada al ingresar credenciales no válidas.
     * @return {@link ResponseEntity} con estado 401 UNAUTHORIZED.
     */
    @ExceptionHandler(CredencialesInvalidasException.class)
    public ResponseEntity<ErrorResponse> handleCredencialesInvalidas(CredencialesInvalidasException ex) {
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.UNAUTHORIZED.value(),
                HttpStatus.UNAUTHORIZED.getReasonPhrase(),
                ex.getMessage(),
                "CREDENCIALES_INVALIDAS",
                null,
                null
        );
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
    }
    
    /**
     * Captura las peticiones de inicio de sesión sobre cuentas que se encuentran bloqueadas
     * temporalmente tras haber superado el número máximo de intentos fallidos permitidos
     * (HU-01, Criterio 3).
     * <p>
     * Además del mensaje legible, devuelve {@code bloqueadoHasta} para que el frontend pueda
     * mostrar la hora de desbloqueo o un contador, y el encabezado estándar {@code Retry-After}
     * con los segundos restantes del bloqueo.
     * </p>
     *
     * @param ex      Excepción lanzada cuando la cuenta está en periodo de bloqueo temporal.
     * @param request Petición HTTP recibida, usada para informar la URI solicitada.
     * @return {@link ResponseEntity} con estado 423 LOCKED y el detalle del bloqueo.
     */
    @ExceptionHandler(CuentaBloqueadaException.class)
    public ResponseEntity<ErrorResponse> handleCuentaBloqueada(CuentaBloqueadaException ex,
                                                               HttpServletRequest request) {
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.LOCKED.value(),
                HttpStatus.LOCKED.getReasonPhrase(),
                ex.getMessage(),
                "CUENTA_BLOQUEADA",
                null,
                null,
                request.getRequestURI(),
                ex.getBloqueadoHasta()
        );

        ResponseEntity.BodyBuilder builder = ResponseEntity.status(HttpStatus.LOCKED);
        if (ex.getBloqueadoHasta() != null) {
            long segundosRestantes = Math.max(0,
                    Duration.between(LocalDateTime.now(), ex.getBloqueadoHasta()).getSeconds());
            builder.header(HttpHeaders.RETRY_AFTER, String.valueOf(segundosRestantes));
        }
        return builder.body(response);
    }
    

    /**
     * Captura errores relacionados con tokens JWT o de verificación corruptos, expirados o malformados.
     *
     * @param ex Excepción de token no válido.
     * @return {@link ResponseEntity} con estado 400 BAD_REQUEST.
     */
    @ExceptionHandler(TokenInvalidoException.class)
    public ResponseEntity<ErrorResponse> handleTokenInvalido(TokenInvalidoException ex) {
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.BAD_REQUEST.value(),
                HttpStatus.BAD_REQUEST.getReasonPhrase(),
                ex.getMessage(),
                "TOKEN_INVALIDO",
                null,
                null
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    /**
     * Maneja las búsquedas fallidas de entidades inexistentes en la base de datos.
     *
     * @param ex Excepción lanzada al no encontrar un registro específico.
     * @return {@link ResponseEntity} con estado 404 NOT_FOUND.
     */
    @ExceptionHandler(RecursoNoEncontradoException.class)
    public ResponseEntity<ErrorResponse> handleRecursoNoEncontrado(RecursoNoEncontradoException ex) {
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.NOT_FOUND.value(),
                HttpStatus.NOT_FOUND.getReasonPhrase(),
                ex.getMessage(),
                "RECURSO_NO_ENCONTRADO",
                null,
                null
        );
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    /**
     * Conflicto de interés que impide asignar la propuesta al evaluador (HU-16, Criterio 2).
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código {@code CONFLICTO_INTERES}.
     */
    @ExceptionHandler(ConflictoInteresException.class)
    public ResponseEntity<ErrorResponse> handleConflictoInteres(ConflictoInteresException ex,
                                                                HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "CONFLICTO_INTERES", request);
    }

    /**
     * La propuesta ya está asignada al evaluador indicado (HU-16).
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código {@code ASIGNACION_DUPLICADA}.
     */
    @ExceptionHandler(AsignacionDuplicadaException.class)
    public ResponseEntity<ErrorResponse> handleAsignacionDuplicada(AsignacionDuplicadaException ex,
                                                                   HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "ASIGNACION_DUPLICADA", request);
    }

    /**
     * HU-Salas, Criterio 3: ya existe una sala con ese nombre en el evento.
     * Al ser subclase de {@link RecursoDuplicadoException}, Spring elige este manejador por ser
     * el más específico, y se responde con el código SALA_DUPLICADA.
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código SALA_DUPLICADA.
     */
    @ExceptionHandler(SalaDuplicadaException.class)
    public ResponseEntity<ErrorResponse> handleSalaDuplicada(SalaDuplicadaException ex,
                                                              HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "SALA_DUPLICADA", request);
    }

    /**
     * HU-23, Criterio 4: el participante ya se encuentra inscrito en el evento o actividad.
     */
    @ExceptionHandler(InscripcionDuplicadaException.class)
    public ResponseEntity<ErrorResponse> handleInscripcionDuplicada(InscripcionDuplicadaException ex,
                                                                    HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "INSCRIPCION_DUPLICADA", request);
    }

    /**
     * HU-23, Criterio 2 y 4: la actividad ha alcanzado su límite o aforo máximo.
     */
    @ExceptionHandler(CupoAgotadoException.class)
    public ResponseEntity<ErrorResponse> handleCupoAgotado(CupoAgotadoException ex,
                                                            HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "CUPO_AGOTADO", request);
    }

    /**
     * HU-23, Criterio 3: el participante ya tiene una actividad en horario traslapado.
     */
    @ExceptionHandler(ConflictoHorarioInscripcionException.class)
    public ResponseEntity<ErrorResponse> handleConflictoHorarioInscripcion(ConflictoHorarioInscripcionException ex,
                                                                            HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "CONFLICTO_HORARIO_INSCRIPCION", request);
    }

    /**
     * HU-Salas, Criterio 4: el nuevo aforo máximo es menor que el número de inscripciones
     * activas en alguna actividad de la sala.
     * Al ser subclase de {@link OperacionNoPermitidaException}, Spring elige este manejador por ser
     * el más específico, y se responde con el código AFORO_INVALIDO.
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código AFORO_INVALIDO.
     */
    @ExceptionHandler(AforoInvalidoException.class)
    public ResponseEntity<ErrorResponse> handleAforoInvalido(AforoInvalidoException ex,
                                                              HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "AFORO_INVALIDO", request);
    }

    /**
     * Captura operaciones denegadas por reglas de negocio o violaciones de integridad referencial controlada.
     *
     * @param ex Excepción de operación no permitida.
     * @return {@link ResponseEntity} con estado 409 CONFLICT.
     */
    @ExceptionHandler(OperacionNoPermitidaException.class)
    public ResponseEntity<ErrorResponse> handleOperacionNoPermitida(OperacionNoPermitidaException ex,
                                                                    HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "OPERACION_NO_PERMITIDA", request);
    }

    /**
     * HU-17, Criterio 4: el evaluador intenta modificar una evaluación ya enviada cuando el
     * periodo de evaluación de la convocatoria está cerrado.
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código EVALUACION_CERRADA.
     */
    @ExceptionHandler(EvaluacionCerradaException.class)
    public ResponseEntity<ErrorResponse> handleEvaluacionCerrada(EvaluacionCerradaException ex,
                                                                 HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "EVALUACION_CERRADA", request);
    }

    /**
     * HU-17, Criterios 2 y 3: se intentó enviar una evaluación con criterios sin calificar,
     * o la propuesta tiene asignaciones de evaluación pendientes.
     * <p>
     * Incluye el detalle de los criterios faltantes en {@code erroresValidacion}.
     * </p>
     *
     * @return {@link ResponseEntity} con estado 400 BAD_REQUEST y código EVALUACION_INCOMPLETA.
     */
    @ExceptionHandler(EvaluacionIncompletaException.class)
    public ResponseEntity<ErrorResponse> handleEvaluacionIncompleta(EvaluacionIncompletaException ex,
                                                                    HttpServletRequest request) {
        Map<String, String> errores = new LinkedHashMap<>();
        if (ex.getCriteriosFaltantes() != null) {
            for (int i = 0; i < ex.getCriteriosFaltantes().size(); i++) {
                errores.put("criterioFaltante[" + i + "]", ex.getCriteriosFaltantes().get(i));
            }
        }
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.BAD_REQUEST.value(),
                HttpStatus.BAD_REQUEST.getReasonPhrase(),
                ex.getMessage(),
                "EVALUACION_INCOMPLETA",
                null,
                errores,
                request.getRequestURI(),
                null);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    /**
     * Captura el intento de envío de propuesta sobre una convocatoria cerrada o fuera del rango de fechas.
     *
     * @return {@link ResponseEntity} con estado 400 BAD_REQUEST y código CONVOCATORIA_CERRADA.
     */
    @ExceptionHandler(ConvocatoriaCerradaException.class)
    public ResponseEntity<ErrorResponse> handleConvocatoriaCerrada(ConvocatoriaCerradaException ex,
                                                                   HttpServletRequest request) {
        return construir(HttpStatus.BAD_REQUEST, ex.getMessage(), "CONVOCATORIA_CERRADA", request);
    }


    /**
     * HU-11, Criterio 3: se intenta publicar una convocatoria con datos obligatorios sin completar
     * (p. ej. sin fecha límite de recepción de propuestas). En {@code erroresValidacion} se indican
     * los campos que el organizador debe completar.
     *
     * @return {@link ResponseEntity} con estado 400 BAD_REQUEST y código CONVOCATORIA_INCOMPLETA.
     */
    @ExceptionHandler(ConvocatoriaIncompletaException.class)
    public ResponseEntity<ErrorResponse> handleConvocatoriaIncompleta(ConvocatoriaIncompletaException ex,
                                                                      HttpServletRequest request) {
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.BAD_REQUEST.value(),
                HttpStatus.BAD_REQUEST.getReasonPhrase(),
                ex.getMessage(),
                "CONVOCATORIA_INCOMPLETA",
                null,
                ex.getCamposFaltantes(),
                request != null ? request.getRequestURI() : null,
                null
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    /**
     * Operaciones que requieren confirmación explícita del usuario (HU-04, Criterio 5).
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código CONFIRMACION_REQUERIDA.
     */
    @ExceptionHandler(ConfirmacionRequeridaException.class)
    public ResponseEntity<ErrorResponse> handleConfirmacionRequerida(ConfirmacionRequeridaException ex,
                                                                     HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "CONFIRMACION_REQUERIDA", request);
    }

    /**
     * HU-15, Criterio 2: la rúbrica no cumple las reglas (pesos que no suman 100 %, criterios repetidos o
     * escalas inválidas). En {@code erroresValidacion} se indica el campo con el problema.
     *
     * @return {@link ResponseEntity} con estado 400 BAD_REQUEST y código RUBRICA_INVALIDA.
     */
    @ExceptionHandler(RubricaInvalidaException.class)
    public ResponseEntity<ErrorResponse> handleRubricaInvalida(RubricaInvalidaException ex,
                                                               HttpServletRequest request) {
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.BAD_REQUEST.value(),
                HttpStatus.BAD_REQUEST.getReasonPhrase(),
                ex.getMessage(),
                "RUBRICA_INVALIDA",
                null,
                ex.getCampos(),
                request != null ? request.getRequestURI() : null,
                null
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    /**
     * HU-15, Criterio 4: la rúbrica ya tiene calificaciones registradas. Se advierte el impacto en
     * {@code erroresValidacion} y el cliente debe reintentar con {@code ?confirmar=true}.
     * Al ser subclase de {@link ConfirmacionRequeridaException}, Spring elige este manejador por ser el más específico.
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código RUBRICA_EN_USO.
     */
    @ExceptionHandler(RubricaEnUsoException.class)
    public ResponseEntity<ErrorResponse> handleRubricaEnUso(RubricaEnUsoException ex,
                                                            HttpServletRequest request) {
        Map<String, String> impacto = new LinkedHashMap<>();
        impacto.put("calificacionesRegistradas", String.valueOf(ex.getCalificacionesRegistradas()));
        impacto.put("asignacionesAfectadas", String.valueOf(ex.getAsignacionesAfectadas()));
        impacto.put("propuestasAfectadas", String.valueOf(ex.getPropuestasAfectadas()));
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.CONFLICT.value(),
                HttpStatus.CONFLICT.getReasonPhrase(),
                ex.getMessage(),
                "RUBRICA_EN_USO",
                null,
                impacto,
                request != null ? request.getRequestURI() : null,
                null
        );
        return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
    }

    /**
     * HU-15, Criterio 4: ya existe un evaluador con ese correo en el comité de la convocatoria.
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código EVALUADOR_DUPLICADO.
     */
    @ExceptionHandler(EvaluadorDuplicadoException.class)
    public ResponseEntity<ErrorResponse> handleEvaluadorDuplicado(EvaluadorDuplicadoException ex,
                                                                  HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "EVALUADOR_DUPLICADO", request);
    }

    /**
     * Cuerpo JSON malformado o con valores no convertibles (p. ej. una modalidad que no existe
     * o una fecha con formato inválido).
     *
     * @return {@link ResponseEntity} con estado 400 BAD REQUEST.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleMensajeIlegible(HttpMessageNotReadableException ex,
                                                               HttpServletRequest request) {
        return construir(HttpStatus.BAD_REQUEST,
                "El cuerpo de la petición es inválido: revise el formato JSON, las fechas (AAAA-MM-DD) y los valores permitidos.",
                "VALIDACION_FALLIDA", request);
    }

    /**
     * HU-03, Criterio 3: intento de modificar o eliminar un registro de auditoría.
     *
     * @return {@link ResponseEntity} con estado 405 METHOD NOT ALLOWED.
     */
    @ExceptionHandler(RegistroAuditoriaInmutableException.class)
    public ResponseEntity<ErrorResponse> handleAuditoriaInmutable(RegistroAuditoriaInmutableException ex,
                                                                  HttpServletRequest request) {
        return construir(HttpStatus.METHOD_NOT_ALLOWED, ex.getMessage(), "AUDITORIA_INMUTABLE", request);
    }

    /**
     * Parámetros de consulta incoherentes (ej. rango de fechas invertido en el filtro de auditoría).
     *
     * @return {@link ResponseEntity} con estado 400 BAD REQUEST.
     */
    @ExceptionHandler(SolicitudInvalidaException.class)
    public ResponseEntity<ErrorResponse> handleSolicitudInvalida(SolicitudInvalidaException ex,
                                                                 HttpServletRequest request) {
        return construir(HttpStatus.BAD_REQUEST, ex.getMessage(), "SOLICITUD_INVALIDA", request);
    }

    /**
     * Parámetro con formato inválido (ej. fecha que no cumple yyyy-MM-dd o un estado de evento inexistente).
     *
     * @return {@link ResponseEntity} con estado 400 BAD REQUEST.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTipoParametro(MethodArgumentTypeMismatchException ex,
                                                             HttpServletRequest request) {
        String mensaje = "El parámetro '" + ex.getName() + "' tiene un formato inválido.";
        return construir(HttpStatus.BAD_REQUEST, mensaje, "PARAMETRO_INVALIDO", request);
    }

    /**
     * Acceso denegado por {@code @PreAuthorize}. Sin este manejador la excepción caería en el
     * manejador genérico y se respondería 500 en lugar de 403.
     *
     * @return {@link ResponseEntity} con estado 403 FORBIDDEN.
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccesoDenegado(AccessDeniedException ex,
                                                              HttpServletRequest request) {
        return construir(HttpStatus.FORBIDDEN, "No tiene permisos para realizar esta operación.",
                "ACCESO_DENEGADO", request);
    }

    /**
     * Método HTTP no soportado por el endpoint (sin este manejador se respondería 500).
     *
     * @return {@link ResponseEntity} con estado 405 METHOD NOT ALLOWED.
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMetodoNoSoportado(HttpRequestMethodNotSupportedException ex,
                                                                 HttpServletRequest request) {
        return construir(HttpStatus.METHOD_NOT_ALLOWED,
                "El método " + ex.getMethod() + " no está permitido en este recurso.",
                "METODO_NO_PERMITIDO", request);
    }

    /**
     * HU-14, Criterio 2: documentos con formato o tamaño no permitido, vacíos o faltantes.
     * En {@code erroresValidacion} se indica el motivo por cada archivo.
     *
     * @return {@link ResponseEntity} con estado 400 BAD REQUEST y código ARCHIVO_INVALIDO.
     */
    @ExceptionHandler(ArchivoInvalidoException.class)
    public ResponseEntity<ErrorResponse> handleArchivoInvalido(ArchivoInvalidoException ex,
                                                               HttpServletRequest request) {
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.BAD_REQUEST.value(),
                HttpStatus.BAD_REQUEST.getReasonPhrase(),
                ex.getMessage(),
                "ARCHIVO_INVALIDO",
                null,
                ex.getErrores().isEmpty() ? null : ex.getErrores(),
                request != null ? request.getRequestURI() : null,
                null
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    /**
     * HU-14, Criterio 2: la petición supera el tamaño máximo que acepta el servidor para la carga de archivos
     * ({@code spring.servlet.multipart.*}). Sin este manejador se respondería 500.
     *
     * @return {@link ResponseEntity} con estado 400 BAD REQUEST y código ARCHIVO_INVALIDO.
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleTamanoCargaExcedido(MaxUploadSizeExceededException ex,
                                                                   HttpServletRequest request) {
        return construir(HttpStatus.BAD_REQUEST,
                "Los archivos adjuntos superan el tamaño máximo permitido por el servidor.",
                "ARCHIVO_INVALIDO", request);
    }

    /**
     * HU-14, Criterio 2: falta una parte obligatoria de la petición multipart (p. ej. {@code datos}).
     *
     * @return {@link ResponseEntity} con estado 400 BAD REQUEST y código VALIDACION_FALLIDA.
     */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ErrorResponse> handleParteFaltante(MissingServletRequestPartException ex,
                                                             HttpServletRequest request) {
        return construir(HttpStatus.BAD_REQUEST,
                "Falta la parte obligatoria '" + ex.getRequestPartName() + "' en la solicitud.",
                "VALIDACION_FALLIDA", request);
    }

    /**
     * HU-14, Criterio 5: la propuesta tiene versión definitiva aprobada y no cuenta con autorización
     * explícita para modificarse.
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código PROPUESTA_BLOQUEADA.
     */
    @ExceptionHandler(PropuestaBloqueadaException.class)
    public ResponseEntity<ErrorResponse> handlePropuestaBloqueada(PropuestaBloqueadaException ex,
                                                                  HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "PROPUESTA_BLOQUEADA", request);
    }

    /**
     * HU-18, Criterio 3: se intentó clasificar una propuesta que no ha sido evaluada completamente.
     *
     * @return {@link ResponseEntity} con estado 409 CONFLICT y código PROPUESTA_NO_EVALUADA.
     */
    @ExceptionHandler(PropuestaNoEvaluadaException.class)
    public ResponseEntity<ErrorResponse> handlePropuestaNoEvaluada(PropuestaNoEvaluadaException ex,
                                                                   HttpServletRequest request) {
        return construir(HttpStatus.CONFLICT, ex.getMessage(), "PROPUESTA_NO_EVALUADA", request);
    }

    /**
     * HU-14: error técnico al guardar o leer un documento en el almacenamiento.
     *
     * @return {@link ResponseEntity} con estado 500 INTERNAL SERVER ERROR y código ERROR_ALMACENAMIENTO.
     */
    @ExceptionHandler(AlmacenamientoException.class)
    public ResponseEntity<ErrorResponse> handleAlmacenamiento(AlmacenamientoException ex,
                                                              HttpServletRequest request) {
        return construir(HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage(), "ERROR_ALMACENAMIENTO", request);
    }

    /**
     * HU-21: la actividad no se guarda por cruces con la agenda (CONFLICTO_PROGRAMACION) o por advertencias de
     * disponibilidad sin confirmar (CONFIRMACION_REQUERIDA). Devuelve la lista de conflictos y advertencias.
     *
     * @param ex      excepción con los conflictos y advertencias.
     * @param request petición HTTP.
     * @return 409 CONFLICT con {@link ProgramacionRechazadaResponse}.
     */
    @ExceptionHandler(ProgramacionActividadException.class)
    public ResponseEntity<ProgramacionRechazadaResponse> handleProgramacionActividad(
            ProgramacionActividadException ex, HttpServletRequest request) {
        ProgramacionRechazadaResponse body = new ProgramacionRechazadaResponse(
                LocalDateTime.now(),
                HttpStatus.CONFLICT.value(),
                HttpStatus.CONFLICT.getReasonPhrase(),
                ex.getMessage(),
                ex.getCodigo(),
                request != null ? request.getRequestURI() : null,
                ex.getConflictos(),
                ex.getAdvertencias());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    /**
     * HU-22, Criterios 3 y 4: la agenda no se publica porque tiene actividades sin sala u horario
     * (AGENDA_INCOMPLETA), cruces (AGENDA_CON_CONFLICTOS) o no tiene actividades (AGENDA_VACIA).
     *
     * @param ex      excepción con las actividades incompletas y los cruces.
     * @param request petición HTTP.
     * @return 409 CONFLICT con {@link AgendaRechazadaResponse}.
     */
    @ExceptionHandler(AgendaNoPublicableException.class)
    public ResponseEntity<AgendaRechazadaResponse> handleAgendaNoPublicable(AgendaNoPublicableException ex,
                                                                           HttpServletRequest request) {
        AgendaRechazadaResponse body = new AgendaRechazadaResponse(
                LocalDateTime.now(),
                HttpStatus.CONFLICT.value(),
                HttpStatus.CONFLICT.getReasonPhrase(),
                ex.getMessage(),
                ex.getCodigo(),
                request != null ? request.getRequestURI() : null,
                ex.getIncompletas(),
                ex.getConflictos());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    /**
     * HU-19, Criterio 4: no se aprueba la versión definitiva porque la propuesta tiene ajustes requeridos sin
     * resolver (OBSERVACIONES_PENDIENTES) o no tiene registrados los ajustes de su clasificación
     * (AJUSTES_SIN_REGISTRAR).
     *
     * @param ex      excepción con los ajustes pendientes.
     * @param request petición HTTP.
     * @return 409 CONFLICT con {@link AprobacionRechazadaResponse}.
     */
    @ExceptionHandler(VersionDefinitivaNoAprobableException.class)
    public ResponseEntity<AprobacionRechazadaResponse> handleVersionDefinitivaNoAprobable(
            VersionDefinitivaNoAprobableException ex, HttpServletRequest request) {
        AprobacionRechazadaResponse body = new AprobacionRechazadaResponse(
                LocalDateTime.now(),
                HttpStatus.CONFLICT.value(),
                HttpStatus.CONFLICT.getReasonPhrase(),
                ex.getMessage(),
                ex.getCodigo(),
                request != null ? request.getRequestURI() : null,
                ex.getPendientes());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    /**
     * HU-24, Criterio 3: no se registra la asistencia (QR inválido, de otro evento, sin inscripción a la
     * actividad, actividad o evento no disponible, o asistencia ya registrada).
     *
     * @param ex      excepción con el código de negocio y, si aplica, la asistencia existente.
     * @param request petición HTTP.
     * @return 404 (QR_INVALIDO) o 409 con {@link AsistenciaRechazadaResponse}.
     */
    @ExceptionHandler(AsistenciaRechazadaException.class)
    public ResponseEntity<AsistenciaRechazadaResponse> handleAsistenciaRechazada(AsistenciaRechazadaException ex,
                                                                                HttpServletRequest request) {
        HttpStatus status = ex.getStatus() != null ? ex.getStatus() : HttpStatus.CONFLICT;
        AsistenciaRechazadaResponse body = new AsistenciaRechazadaResponse(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                ex.getMessage(),
                ex.getCodigo(),
                request != null ? request.getRequestURI() : null,
                ex.getAsistenciaExistente());
        return ResponseEntity.status(status).body(body);
    }

    /**
     * HU-26: certificado no emitido (no cumple los requisitos, evento sin terminar, tipo no disponible) o configuración
     * bloqueada.
     *
     * @param ex      excepción con el código de negocio y el estado.
     * @param request petición HTTP.
     * @return {@link ErrorResponse} con {@code codigo}.
     */
    @ExceptionHandler(CertificadoException.class)
    public ResponseEntity<ErrorResponse> handleCertificado(CertificadoException ex, HttpServletRequest request) {
        HttpStatus status = ex.getStatus() != null ? ex.getStatus() : HttpStatus.CONFLICT;
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                ex.getMessage(),
                ex.getCodigo(),
                null,
                null,
                request != null ? request.getRequestURI() : null,
                null
        );
        return ResponseEntity.status(status).body(response);
    }

    /**
     * HU-25: operación rechazada sobre una encuesta de satisfacción (configuración inválida, encuesta no editable,
     * participante que no asistió, encuesta cerrada o ya respondida, respuestas inválidas).
     *
     * @param ex      excepción con el código de negocio, el estado y, si aplica, el detalle por campo o pregunta.
     * @param request petición HTTP.
     * @return {@link ErrorResponse} con {@code codigo} y {@code erroresValidacion}.
     */
    @ExceptionHandler(EncuestaException.class)
    public ResponseEntity<ErrorResponse> handleEncuesta(EncuestaException ex, HttpServletRequest request) {
        HttpStatus status = ex.getStatus() != null ? ex.getStatus() : HttpStatus.CONFLICT;
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                ex.getMessage(),
                ex.getCodigo(),
                null,
                ex.getErrores(),
                request != null ? request.getRequestURI() : null,
                null
        );
        return ResponseEntity.status(status).body(response);
    }

    /**
     * HU-28, Criterios 2 y 3: se intentó modificar o eliminar información de un evento cerrado formalmente. El intento
     * queda en la auditoría (RF56).
     *
     * @return 409 CONFLICT con código EVENTO_ARCHIVADO.
     */
    @ExceptionHandler(EventoArchivadoException.class)
    public ResponseEntity<ErrorResponse> handleEventoArchivado(EventoArchivadoException ex,
                                                               HttpServletRequest request) {
        registrarIntentoHistorico(ex, request);
        return construir(HttpStatus.CONFLICT, ex.getMessage(), EventoArchivadoException.CODIGO, request);
    }

    /**
     * HU-28 / CU-32, flujo alterno: el evento tiene procesos pendientes y no se confirmó el cierre formal.
     *
     * @return 409 CONFLICT con código CIERRE_CON_PENDIENTES y la lista de pendientes.
     */
    @ExceptionHandler(CierreConPendientesException.class)
    public ResponseEntity<CierreConPendientesResponse> handleCierreConPendientes(CierreConPendientesException ex,
                                                                                 HttpServletRequest request) {
        CierreConPendientesResponse body = new CierreConPendientesResponse(
                LocalDateTime.now(),
                HttpStatus.CONFLICT.value(),
                HttpStatus.CONFLICT.getReasonPhrase(),
                ex.getMessage(),
                CierreConPendientesException.CODIGO,
                request != null ? request.getRequestURI() : null,
                ex.getPendientes());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    /**
     * HU-28: operación de la memoria histórica rechazada (EVENTO_NO_FINALIZADO, MEMORIA_YA_CONSOLIDADA,
     * MEMORIA_NO_ENCONTRADA, CONFIRMACION_INVALIDA, ELIMINACION_NO_PERMITIDA).
     */
    @ExceptionHandler(MemoriaHistoricaException.class)
    public ResponseEntity<ErrorResponse> handleMemoriaHistorica(MemoriaHistoricaException ex,
                                                                HttpServletRequest request) {
        HttpStatus status = ex.getStatus() != null ? ex.getStatus() : HttpStatus.CONFLICT;
        return construir(status, ex.getMessage(), ex.getCodigo(), request);
    }

    /**
     * HU-30: informe sin datos para exportar (INFORME_SIN_DATOS), demasiado grande (INFORME_DEMASIADO_GRANDE) o
     * exportación fallida por un motivo técnico (EXPORTACION_INFORME_FALLIDA, Criterio 4: se puede reintentar).
     */
    @ExceptionHandler(InformeException.class)
    public ResponseEntity<ErrorResponse> handleInforme(InformeException ex, HttpServletRequest request) {
        HttpStatus status = ex.getStatus() != null ? ex.getStatus() : HttpStatus.CONFLICT;
        return construir(status, ex.getMessage(), ex.getCodigo(), request);
    }

    /** Registra el intento en la auditoría sin afectar la respuesta si la auditoría falla. */
    private void registrarIntentoHistorico(EventoArchivadoException ex, HttpServletRequest request) {
        if (registroIntentosHistoricos == null) {
            return;
        }
        String metodo = request != null ? request.getMethod() : null;
        boolean eliminacion = ex.isEliminacion() || "DELETE".equalsIgnoreCase(metodo);
        try {
            registroIntentosHistoricos.registrarIntentoRechazado(ex.getEventoId(), eliminacion, metodo,
                    request != null ? request.getRequestURI() : null, ex.getMessage());
        } catch (RuntimeException fallo) {
            log.error("No se pudo registrar en la auditoría el intento rechazado sobre la memoria histórica: {}",
                    fallo.getMessage());
        }
    }

    private ResponseEntity<ErrorResponse> construir(HttpStatus status, String mensaje, String codigo,
                                                    HttpServletRequest request) {
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                mensaje,
                codigo,
                null,
                null,
                request != null ? request.getRequestURI() : null,
                null
        );
        return ResponseEntity.status(status).body(response);
    }

    /**
     * Manejador de último recurso (*fallback*) para capturar cualquier error no controlado explícitamente.
     *
     * @param ex Excepción general del sistema.
     * @return {@link ResponseEntity} con estado 500 INTERNAL_SERVER_ERROR.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneralException(Exception ex, HttpServletRequest request) {
        // HU-28: los triggers de la memoria histórica rechazan cambios con SQLSTATE SG028; llega envuelto por
        // Hibernate o Spring (al guardar o al confirmar la transacción).
        Optional<EventoArchivadoException> archivado = MemoriaHistoricaReglas.desdeErrorBaseDatos(ex);
        if (archivado.isPresent()) {
            return handleEventoArchivado(archivado.get(), request);
        }
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase(),
                "Ha ocurrido un error inesperado en el servidor: " + ex.getMessage(),
                "ERROR_INTERNO",
                null,
                null
        );
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }
}