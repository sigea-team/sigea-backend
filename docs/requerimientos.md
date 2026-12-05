# Documento de Requerimientos – SIGEA

**Asignatura:** Análisis y Diseño de Sistemas

**Tablero Jira:** [ufps-team-sigea / SCRUM](https://ufps-team-sigea.atlassian.net/jira/software/projects/SCRUM/boards/1)

**Sprints documentados:**

- SCRUM Sprint 1 — *Establecer la base de seguridad y planeación de eventos* (15/09/2026 – 05/10/2026)
- SCRUM Sprint 2 — *Planear los recursos financieros del evento y abrir su participación externa* (05/10/2026 – 19/10/2026)
- SCRUM Sprint 3 — *Que cada propuesta recorra su ciclo completo: del envío a la agenda publicada* (19/10/2026 – 09/11/2026)
- SCRUM Sprint 4 — *Ciclo del participante completo (inscripción, asistencia, encuesta y certificado) e información analítica para el organizador* (09/11/2026 – 29/11/2026)

**Estado del producto:** 32 de 32 historias de usuario y 58 de 58 requerimientos funcionales finalizados.

**Fuentes:** EP2 – Documento de requisitos (SRS), D7 – Descripción de requisitos, EP3 – Casos de uso de alto nivel, HU vs Casos de uso.

---

## Historial de versiones

| Versión | Fecha      | Autor        | Descripción del cambio                                         |
|---------|------------|--------------|----------------------------------------------------------------|
| 1.0     | 2026-10-08 | Equipo SIGEA | Versión inicial: casos de uso, RF y RNF abordados en el Sprint 1 |
| 2.0     | 2026-10-22 | Equipo SIGEA | Se agregan actores, casos de uso, RF y RNF del Sprint 2, con PR y pruebas que los verifican |
| 3.0     | 2026-11-11 | Equipo SIGEA | Se agregan actores, casos de uso, RF y RNF del Sprint 3, con PR y pruebas que los verifican |
| 4.0     | 2026-12-04 | Equipo SIGEA | Versión final: se agregan actores, casos de uso, RF y RNF del Sprint 4, la matriz de trazabilidad completa y el cierre del proyecto |

---

# Sprint 1

## 1. Actores

| Actor                       | Descripción                                                  |
|-----------------------------|--------------------------------------------------------------|
| Visitante (usuario nuevo)   | Se registra en la plataforma y verifica su correo.           |
| Usuario registrado          | Inicia sesión y recupera su contraseña.                      |
| Administrador               | Gestiona roles y permisos y consulta la auditoría.           |
| Administrador / Organizador | Gestiona eventos y ediciones, parámetros y comité organizador. |

---

## 2. Casos de uso de alto nivel cubiertos en el Sprint

| ID    | Caso de uso                                                        | Actor principal                |
|-------|--------------------------------------------------------------------|--------------------------------|
| CU-01 | Autenticar Usuario                                                 | Usuario (todos los roles)      |
| CU-27 | Registrar Usuario                                                  | Visitante (usuario nuevo)      |
| CU-28 | Recuperar Contraseña                                               | Usuario registrado             |
| CU-02 | Gestionar Roles y Permisos                                         | Administrador                  |
| CU-03 | Auditar Operaciones Críticas                                       | Administrador (registro automático del sistema) |
| CU-04 | Gestionar Eventos y Ediciones                                      | Administrador / Organizador    |
| CU-05 | Configurar Parámetros del Evento (Tipos de Actividades y Líneas Temáticas) | Administrador / Organizador |
| CU-06 | Asignar Comité Organizador y Responsables                          | Administrador / Organizador    |

---

## 3. Requerimientos funcionales

| ID          | Requerimiento funcional                              | Caso de uso | Historia de usuario | Historia Jira | Estado      |
|-------------|------------------------------------------------------|-------------|---------------------|---------------|-------------|
| RF01        | Autenticación de usuarios según su rol               | CU-01       | HU-01               | [SCRUM-6](https://ufps-team-sigea.atlassian.net/browse/SCRUM-6)   | Finalizado  |
| RF57        | Registro de usuarios con verificación de correo      | CU-27       | HU-31               | [SCRUM-11](https://ufps-team-sigea.atlassian.net/browse/SCRUM-11) | Finalizado  |
| RF58        | Recuperación de contraseña                           | CU-28       | HU-32               | [SCRUM-12](https://ufps-team-sigea.atlassian.net/browse/SCRUM-12) | Finalizado  |
| RF56        | Registro de auditoría de operaciones críticas        | CU-03       | HU-03               | [SCRUM-13](https://ufps-team-sigea.atlassian.net/browse/SCRUM-13) | Finalizado  |
| RF03 · RF04 | Creación y configuración de eventos · Gestión de ediciones | CU-04 | HU-04               | [SCRUM-10](https://ufps-team-sigea.atlassian.net/browse/SCRUM-10) | Finalizado  |
| RF05        | Registro de responsables y comité organizador        | CU-06       | HU-06               | [SCRUM-14](https://ufps-team-sigea.atlassian.net/browse/SCRUM-14) | Finalizado  |
| RF02        | Administración de roles y permisos                   | CU-02       | HU-02               | [SCRUM-7](https://ufps-team-sigea.atlassian.net/browse/SCRUM-7)   | En revisión* |
| RF06 · RF07 | Tipos de actividades · Líneas temáticas              | CU-05       | HU-05               | [SCRUM-9](https://ufps-team-sigea.atlassian.net/browse/SCRUM-9)   | En revisión* |


> \* SCRUM-7 y SCRUM-9 no se cerraron en el Sprint 1 y continúan en el Sprint 2.

---

## 4. Requerimientos no funcionales asociados al Sprint

| ID    | Requerimiento no funcional (SRS)             | Categoría | RF asociados             | Métrica                                         | Verificación                                                   |
|-------|----------------------------------------------|-----------|--------------------------|-------------------------------------------------|----------------------------------------------------------------|
| RNF01 | Rendimiento en operaciones comunes           | Rendimiento | RF01                   | ≤ 3 s bajo carga normal                          | Prueba de carga (pendiente de ejecutar)                         |
| RNF04 | Almacenamiento seguro de contraseñas         | Seguridad | RF01, RF57, RF58         | 100 % de contraseñas almacenadas con hash       | Revisión de la tabla de usuarios y del código (BCrypt)          |
| RNF05 | Comunicaciones cifradas                      | Seguridad | RF01, RF57, RF58         | 100 % de las peticiones por HTTPS en producción | Inspección de la URL y del certificado del despliegue          |
| RNF06 | Control de acceso por roles                  | Seguridad | RF01, RF02, RF05         | 0 accesos a funciones no permitidas por el rol  | Pruebas por rol: acción no autorizada → acceso denegado (403)   |
| RNF07 | Registro de operaciones críticas             | Auditoría | RF02, RF56               | 100 % de operaciones críticas registradas (usuario, acción, fecha y hora) | Consulta del log de auditoría tras ejecutar cada operación |

---

# Sprint 2

## 1. Actores

| Actor | Descripción |
|---|---|
| Administrador / Organizador | Elabora el presupuesto, registra gastos, crea y publica convocatorias, gestiona conferencistas, roles y parámetros. |
| Conferencista | Registra sus datos y trayectoria desde el enlace de invitación (HU-12). |
| Autor / Ponente | Registra sus datos al enviar una propuesta (HU-13). |

---

## 2. Casos de uso de alto nivel cubiertos en el Sprint

| ID | Caso de uso | Actor principal |
|---|---|---|
| CU-02 | Gestionar Roles y Permisos (continúa del Sprint 1) | Administrador |
| CU-05 | Configurar Parámetros del Evento (continúa del Sprint 1) | Administrador / Organizador |
| CU-07 | Elaborar Presupuesto Preliminar | Administrador / Organizador |
| CU-29 | Registrar Presupuesto Aprobado | Administrador / Organizador |
| CU-08 | Registrar Gastos y Ejecución Presupuestal | Administrador / Organizador |
| CU-09 | Crear y Configurar Convocatoria | Administrador / Organizador |
| CU-30 | Publicar Convocatoria (extiende CU-09) | Administrador / Organizador |
| CU-10 | Gestionar Conferencistas | Administrador / Organizador, Conferencista |
| CU-11 | Registrar Autores y Ponentes | Autor / Ponente |

---

## 3. Requerimientos funcionales

| ID | Requerimiento funcional | Caso de uso | Historia de usuario | Historia Jira | Estado | Pull requests | Prueba que lo verifica |
|---|---|---|---|---|---|---|---|
| RF02 | Administración de roles y permisos | CU-02 | HU-02 | [SCRUM-7](https://ufps-team-sigea.atlassian.net/browse/SCRUM-7) | En revisión* | [back #12](https://github.com/sigea-team/sigea-backend/pull/12) · [front #5](https://github.com/sigea-team/sigea-front/pull/5), [front #6](https://github.com/sigea-team/sigea-front/pull/6), [front #8](https://github.com/sigea-team/sigea-front/pull/8) | RolServiceTest, RolSincronizacionPermisosE2ETest |
| RF06 · RF07 | Tipos de actividades · Líneas temáticas | CU-05 | HU-05 | [SCRUM-9](https://ufps-team-sigea.atlassian.net/browse/SCRUM-9) | Finalizado | [back #21](https://github.com/sigea-team/sigea-backend/pull/21) · [front #17](https://github.com/sigea-team/sigea-front/pull/17) | TipoActividadServiceTest, LineaTematicaServiceTest, ParametroEventoReglasTest |
| RF08 · RF09 | Presupuesto preliminar · Rubros presupuestales | CU-07 | HU-07 | [SCRUM-18](https://ufps-team-sigea.atlassian.net/browse/SCRUM-18) | Finalizado | [back #31](https://github.com/sigea-team/sigea-backend/pull/31) · [front #21](https://github.com/sigea-team/sigea-front/pull/21) | PresupuestoPreliminarServiceTest |
| RF10 | Registro del presupuesto aprobado | CU-29 | HU-08 | [SCRUM-20](https://ufps-team-sigea.atlassian.net/browse/SCRUM-20) | Finalizado | [back #34](https://github.com/sigea-team/sigea-backend/pull/34) · [front #23](https://github.com/sigea-team/sigea-front/pull/23) | PresupuestoAprobadoServiceTest |
| RF11 · RF12 | Gastos ejecutados · Ejecución presupuestal | CU-08 | HU-09 | [SCRUM-21](https://ufps-team-sigea.atlassian.net/browse/SCRUM-21) | Finalizado | [back #35](https://github.com/sigea-team/sigea-backend/pull/35), [back #36](https://github.com/sigea-team/sigea-backend/pull/36) · [front #24](https://github.com/sigea-team/sigea-front/pull/24) | EjecucionPresupuestalServiceTest |
| RF13 · RF15 | Crear convocatoria · Fechas de apertura y cierre | CU-09 | HU-10 | [SCRUM-16](https://ufps-team-sigea.atlassian.net/browse/SCRUM-16) | Finalizado | [back #25](https://github.com/sigea-team/sigea-backend/pull/25), [back #27](https://github.com/sigea-team/sigea-backend/pull/27) · [front #15](https://github.com/sigea-team/sigea-front/pull/15), [front #20](https://github.com/sigea-team/sigea-front/pull/20), [front #28](https://github.com/sigea-team/sigea-front/pull/28) | ConvocatoriaServiceTest |
| RF14 | Publicar convocatorias | CU-30 | HU-11 | [SCRUM-25](https://ufps-team-sigea.atlassian.net/browse/SCRUM-25) | Finalizado | [back #37](https://github.com/sigea-team/sigea-backend/pull/37) · [front #25](https://github.com/sigea-team/sigea-front/pull/25) | ConvocatoriaPublicaControllerTest |
| RF16 · RF17 | Conferencistas · Trayectoria del conferencista | CU-10 | HU-12 | [SCRUM-27](https://ufps-team-sigea.atlassian.net/browse/SCRUM-27) | En revisión* | Rama feature/HU12-conferencistas (sin integrar) | Pendiente |
| RF18 | Registro de autores y ponentes | CU-11 | HU-13 | [SCRUM-28](https://ufps-team-sigea.atlassian.net/browse/SCRUM-28) | Finalizado | [back #38](https://github.com/sigea-team/sigea-backend/pull/38) · [front #26](https://github.com/sigea-team/sigea-front/pull/26) | PropuestaServiceTest |

> \* SCRUM-7 (HU-02) y SCRUM-27 (HU-12) no se cerraron en el Sprint 2 y continúan en el Sprint 3. SCRUM-9 (HU-05), que venía del Sprint 1, quedó Finalizado.

---

## 4. Requerimientos no funcionales asociados al Sprint

| ID | Requerimiento no funcional (SRS) | Categoría | RF asociados | Métrica | Verificación |
|---|---|---|---|---|---|
| RNF09 | Integridad del presupuesto | Integridad | RF08, RF09, RF11, RF12 | Total y % de ejecución recalculados en el 100 % de las altas, ediciones y eliminaciones | Criterios CA-1 y CA-2 de HU-07, CA-1 y CA-4 de HU-09; PresupuestoPreliminarServiceTest, EjecucionPresupuestalServiceTest |
| RNF06 | Control de acceso por roles | Seguridad | RF02 | 0 accesos a funciones no permitidas por el rol | CA-4 de HU-02: acción no autorizada → acceso denegado (403) |

---

# Sprint 3

## 1. Actores

| Actor | Descripción |
|---|---|
| Autor | Envía su propuesta con documentos y sube nuevas versiones con los ajustes solicitados (HU-14, HU-19). |
| Evaluador | Califica las propuestas asignadas con la rúbrica y registra observaciones (HU-17, HU-19). |
| Administrador / Organizador | Configura rúbricas y comité, asigna, clasifica, aprueba la versión definitiva, administra salas, programa actividades y publica la agenda. |
| Conferencista | Completa su registro y trayectoria desde el enlace de invitación (HU-12, continúa del Sprint 2). |

---

## 2. Casos de uso de alto nivel cubiertos en el Sprint

| ID | Caso de uso | Actor principal |
|---|---|---|
| CU-02 | Gestionar Roles y Permisos (continúa del Sprint 2) | Administrador |
| CU-10 | Registrar y Gestionar Conferencistas (continúa del Sprint 2) | Administrador / Organizador, Conferencista |
| CU-12 | Postular Propuesta Académica | Autor |
| CU-13 | Configurar Rúbricas y Comité Evaluador | Administrador / Organizador |
| CU-14 | Asignar Propuestas a Evaluadores | Administrador / Organizador |
| CU-15 | Registrar Evaluaciones y Calcular Puntuación Ponderada | Evaluador |
| CU-31 | Clasificar Propuestas según Resultado (incluido en CU-15) | Administrador / Organizador |
| CU-16 | Gestionar Observaciones y Aprobar Versión Definitiva (extiende CU-15) | Evaluador / Administrador |
| CU-17 | Administrar Salas, Aforos y Disponibilidad Horaria | Administrador / Organizador |
| CU-18 | Programar Actividades y Controlar Conflictos | Administrador / Organizador |
| CU-19 | Generar y Publicar Agenda (extiende CU-18) | Administrador / Organizador |

---

## 3. Requerimientos funcionales

| ID | Requerimiento funcional | Caso de uso | Historia de usuario | Historia Jira | Estado | Pull requests | Prueba que lo verifica |
|---|---|---|---|---|---|---|---|
| RF02 | Administración de roles y permisos | CU-02 | HU-02 | [SCRUM-7](https://ufps-team-sigea.atlassian.net/browse/SCRUM-7) | En revisión* | [back #55](https://github.com/sigea-team/sigea-backend/pull/55) · [front #36](https://github.com/sigea-team/sigea-front/pull/36) | UsuarioRolServiceTest |
| RF16 · RF17 | Conferencistas · Trayectoria del conferencista | CU-10 | HU-12 | [SCRUM-27](https://ufps-team-sigea.atlassian.net/browse/SCRUM-27) | Finalizado | [back #41](https://github.com/sigea-team/sigea-backend/pull/41), [back #52](https://github.com/sigea-team/sigea-backend/pull/52) · [front #31](https://github.com/sigea-team/sigea-front/pull/31), [front #34](https://github.com/sigea-team/sigea-front/pull/34) | ConferencistaServiceTest, InvitacionConferencistaServiceTest |
| RF19 · RF20 · RF21 | Recepción de propuestas · Documentos adjuntos · Versiones | CU-12 | HU-14 | [SCRUM-30](https://ufps-team-sigea.atlassian.net/browse/SCRUM-30) | Finalizado | [back #53](https://github.com/sigea-team/sigea-backend/pull/53) · [front #38](https://github.com/sigea-team/sigea-front/pull/38) | VersionPropuestaServiceTest, ValidadorDocumentosPropuestaTest |
| RF22 · RF23 | Rúbricas de evaluación · Comité evaluador | CU-13 | HU-15 | [SCRUM-31](https://ufps-team-sigea.atlassian.net/browse/SCRUM-31) | Finalizado | [back #57](https://github.com/sigea-team/sigea-backend/pull/57) · [front #39](https://github.com/sigea-team/sigea-front/pull/39) | RubricaEvaluacionServiceTest, ComiteEvaluadorServiceTest |
| RF24 | Asignar propuestas a evaluadores | CU-14 | HU-16 | [SCRUM-32](https://ufps-team-sigea.atlassian.net/browse/SCRUM-32) | Finalizado | [back #46](https://github.com/sigea-team/sigea-backend/pull/46), [back #47](https://github.com/sigea-team/sigea-backend/pull/47) · [front #32](https://github.com/sigea-team/sigea-front/pull/32) | AsignacionEvaluacionServiceTest |
| RF25 · RF26 | Registrar evaluaciones · Puntuación ponderada | CU-15 | HU-17 | [SCRUM-33](https://ufps-team-sigea.atlassian.net/browse/SCRUM-33) | Finalizado | [back #40](https://github.com/sigea-team/sigea-backend/pull/40) · [front #30](https://github.com/sigea-team/sigea-front/pull/30) | EvaluacionServiceTest, EvaluacionEscalaTest |
| RF27 | Clasificar propuestas según resultado | CU-31 | HU-18 | [SCRUM-34](https://ufps-team-sigea.atlassian.net/browse/SCRUM-34) | Finalizado | [back #58](https://github.com/sigea-team/sigea-backend/pull/58) · [front #40](https://github.com/sigea-team/sigea-front/pull/40) | ClasificacionPropuestaServiceTest, ReglasClasificacionTest |
| RF28 · RF29 | Observaciones y ajustes · Aprobar versión definitiva | CU-16 | HU-19 | [SCRUM-35](https://ufps-team-sigea.atlassian.net/browse/SCRUM-35) | Finalizado | [back #61](https://github.com/sigea-team/sigea-backend/pull/61), [back #65](https://github.com/sigea-team/sigea-backend/pull/65) · [front #44](https://github.com/sigea-team/sigea-front/pull/44) | ObservacionPropuestaServiceTest |
| RF30 · RF31 · RF32 | Salas · Aforo · Disponibilidad horaria | CU-17 | HU-20 | [SCRUM-37](https://ufps-team-sigea.atlassian.net/browse/SCRUM-37) | Finalizado | [back #54](https://github.com/sigea-team/sigea-backend/pull/54), [back #59](https://github.com/sigea-team/sigea-backend/pull/59) · [front #35](https://github.com/sigea-team/sigea-front/pull/35), [front #45](https://github.com/sigea-team/sigea-front/pull/45) | SalaServiceTest |
| RF33 – RF37 | Programar actividades · Control de conflictos · Actividades simultáneas | CU-18 | HU-21 | [SCRUM-38](https://ufps-team-sigea.atlassian.net/browse/SCRUM-38) | Finalizado | [back #56](https://github.com/sigea-team/sigea-backend/pull/56), [back #63](https://github.com/sigea-team/sigea-backend/pull/63) · [front #37](https://github.com/sigea-team/sigea-front/pull/37), [front #45](https://github.com/sigea-team/sigea-front/pull/45) | ActividadServiceTest |
| RF38 · RF39 | Generar agenda · Publicar agenda | CU-19 | HU-22 | [SCRUM-39](https://ufps-team-sigea.atlassian.net/browse/SCRUM-39) | Finalizado | [back #60](https://github.com/sigea-team/sigea-backend/pull/60) · [front #42](https://github.com/sigea-team/sigea-front/pull/42) | AgendaServiceTest, GeneradorAgendaTest, AvisoCambiosAgendaTest |

> \* SCRUM-7 (HU-02) no se cerró en el Sprint 3 y pasa al Sprint 4. SCRUM-27 (HU-12), que venía del Sprint 2, quedó Finalizado.

---

## 4. Requerimientos no funcionales asociados al Sprint

| ID | Requerimiento no funcional (SRS) | Categoría | RF asociados | Métrica | Verificación |
|---|---|---|---|---|---|
| RNF08 | Confidencialidad entre evaluador y propuesta asignada | Confidencialidad | RF24, RF25, RF26 | El evaluador ve solo sus propuestas asignadas (0 ajenas) | CA-1 de HU-16; AsignacionEvaluacionServiceTest |
| RNF09 | Integridad de la programación | Integridad | RF33 – RF39 | 0 cruces de horario, sala o ponente no marcados como simultáneos | CA-2 y CA-5 de HU-21, CA-4 de HU-22; ActividadServiceTest, AgendaServiceTest |
| RNF06 | Control de acceso por roles | Seguridad | RF02, RF22 – RF29 | 0 accesos a funciones no permitidas por el rol | Acción no autorizada → acceso denegado (403) |

---

# Sprint 4

## 1. Actores

| Actor | Descripción |
|---|---|
| Participante | Se inscribe al evento y a sus actividades, presenta su código QR, responde la encuesta de satisfacción y descarga su certificado (HU-23 a HU-26). |
| Administrador / Organizador | Registra la asistencia con QR, configura encuestas, genera certificados, consulta historiales, indicadores e informes y cierra formalmente el evento (HU-24 a HU-30). |
| Administrador | Termina la administración de roles y permisos (HU-02, continúa del Sprint 3). |

---

## 2. Casos de uso de alto nivel cubiertos en el Sprint

| ID | Caso de uso | Actor principal |
|---|---|---|
| CU-02 | Gestionar Roles y Permisos (continúa del Sprint 3) | Administrador |
| CU-20 | Realizar Inscripción a Evento o Actividades | Participante |
| CU-21 | Controlar y Registrar Asistencia con QR | Administrador / Organizador y Participante |
| CU-22 | Diligenciar Encuesta de Satisfacción | Participante |
| CU-23 | Generar Certificados (extiende CU-21) | Administrador / Organizador (genera) y Participante (descarga) |
| CU-24 | Consultar Historial de Participación por Periodo | Administrador / Organizador |
| CU-25 | Visualizar Dashboards e Indicadores | Administrador / Organizador |
| CU-26 | Generar y Exportar Reportes Parametrizables | Administrador / Organizador |
| CU-32 | Mantener Memoria Histórica de Eventos | Administrador / Organizador |

---

## 3. Requerimientos funcionales

| ID | Requerimiento funcional | Caso de uso | Historia de usuario | Historia Jira | Estado | Pull requests | Prueba que lo verifica |
|---|---|---|---|---|---|---|---|
| RF02 | Administración de roles y permisos | CU-02 | HU-02 | [SCRUM-7](https://ufps-team-sigea.atlassian.net/browse/SCRUM-7) | Finalizado | [front #59](https://github.com/sigea-team/sigea-front/pull/59) | rolUtils.test.js |
| RF40 – RF43 | Inscripción al evento · Inscripción por actividad · Control de aforo · Conflictos de horario | CU-20 | HU-23 | [SCRUM-41](https://ufps-team-sigea.atlassian.net/browse/SCRUM-41) | Finalizado | [back #67](https://github.com/sigea-team/sigea-backend/pull/67) · [front #51](https://github.com/sigea-team/sigea-front/pull/51) | InscripcionServiceTest, InscripcionControllerTest |
| RF44 · RF45 | Generación de códigos QR · Registro de asistencia | CU-21 | HU-24 | [SCRUM-43](https://ufps-team-sigea.atlassian.net/browse/SCRUM-43) | Finalizado | [back #69](https://github.com/sigea-team/sigea-backend/pull/69) · [front #55](https://github.com/sigea-team/sigea-front/pull/55) | CodigoQrServiceTest, AsistenciaServiceTest, GeneradorImagenQrTest |
| RF46 | Aplicación de encuestas de satisfacción | CU-22 | HU-25 | [SCRUM-44](https://ufps-team-sigea.atlassian.net/browse/SCRUM-44) | Finalizado | [back #70](https://github.com/sigea-team/sigea-backend/pull/70) · [front #54](https://github.com/sigea-team/sigea-front/pull/54) | EncuestaServiceTest, RespuestaEncuestaServiceTest |
| RF47 | Generación de certificados | CU-23 | HU-26 | [SCRUM-45](https://ufps-team-sigea.atlassian.net/browse/SCRUM-45) | Finalizado | [back #72](https://github.com/sigea-team/sigea-backend/pull/72) · [front #58](https://github.com/sigea-team/sigea-front/pull/58) | CertificadoServiceTest, ReglasCertificadoTest, GeneradorPdfCertificadoTest |
| RF48 · RF49 · RF54 | Historial de participantes · Historial de ponentes · Consulta por semestre | CU-24 | HU-27 | [SCRUM-47](https://ufps-team-sigea.atlassian.net/browse/SCRUM-47) | Finalizado | [back #68](https://github.com/sigea-team/sigea-backend/pull/68) · [front #57](https://github.com/sigea-team/sigea-front/pull/57) | HistorialParticipacionServiceTest, PeriodoAcademicoServiceTest |
| RF55 | Mantenimiento de la memoria histórica de los eventos | CU-32 | HU-28 | [SCRUM-48](https://ufps-team-sigea.atlassian.net/browse/SCRUM-48) | Finalizado | [back #71](https://github.com/sigea-team/sigea-backend/pull/71), [back #77](https://github.com/sigea-team/sigea-backend/pull/77) · [front #56](https://github.com/sigea-team/sigea-front/pull/56), [front #63](https://github.com/sigea-team/sigea-front/pull/63) | MemoriaHistoricaServiceTest, MemoriaHistoricaReglasTest, GeneradorPdfMemoriaHistoricaTest |
| RF50 · RF51 | Generación de indicadores · Dashboards | CU-25 | HU-29 | [SCRUM-50](https://ufps-team-sigea.atlassian.net/browse/SCRUM-50) | Finalizado | [back #73](https://github.com/sigea-team/sigea-backend/pull/73) · [front #60](https://github.com/sigea-team/sigea-front/pull/60) | IndicadorEventoServiceTest, ReglasIndicadoresEventoTest |
| RF52 · RF53 | Informes parametrizables · Exportación a PDF y Excel | CU-26 | HU-30 | [SCRUM-49](https://ufps-team-sigea.atlassian.net/browse/SCRUM-49) | Finalizado | [back #74](https://github.com/sigea-team/sigea-backend/pull/74) · [front #61](https://github.com/sigea-team/sigea-front/pull/61) | InformeServiceTest, GeneradorPdfInformeTest, GeneradorExcelInformeTest |

> SCRUM-7 (HU-02), que venía del Sprint 3, quedó Finalizado. Todas las historias del Sprint 4 se cerraron dentro del Sprint.

---

## 4. Requerimientos no funcionales asociados al Sprint

| ID | Requerimiento no funcional (SRS) | Categoría | RF asociados | Métrica | Verificación |
|---|---|---|---|---|---|
| RNF02 | Soporte de usuarios concurrentes | Rendimiento y capacidad | RF40, RF41, RF42 | 0 inscripciones por encima del aforo ante solicitudes simultáneas | Bloqueo transaccional sobre la actividad al inscribir; CA-2 y CA-4 de HU-23; InscripcionServiceTest |
| RNF09 | Integridad de inscripciones e indicadores | Integridad | RF42, RF43, RF50 | 0 inscripciones duplicadas, con cupo excedido o con cruce de horario; indicadores recalculados con el 100 % de los datos vigentes | CA-3 a CA-5 de HU-23, CA-3 de HU-29; InscripcionServiceTest, IndicadorEventoServiceTest |
| RNF07 | Registro de operaciones críticas | Auditoría | RF55 | 100 % de los intentos de eliminar información de un evento cerrado quedan registrados | CA-3 de HU-28; MemoriaHistoricaServiceTest, MemoriaHistoricaReglasTest |
| RNF06 | Control de acceso por roles | Seguridad | RF02, RF44, RF45, RF47 – RF55 | 0 accesos a funciones no permitidas por el rol | Endpoints protegidos por permiso; acción no autorizada → acceso denegado (403) |

---

# Cierre del proyecto

## 1. Resumen por Sprint

| Sprint | Objetivo | Historias planeadas | Historias cerradas en el Sprint | Pasan al siguiente |
|---|---|---|---|---|
| Sprint 1 | Establecer la base de seguridad y planeación de eventos | 8 | 6 | HU-02, HU-05 |
| Sprint 2 | Planear los recursos financieros del evento y abrir su participación externa | 9 | 7 | HU-02, HU-12 |
| Sprint 3 | Que cada propuesta recorra su ciclo completo: del envío a la agenda publicada | 11 | 10 | HU-02 |
| Sprint 4 | Ciclo del participante completo e información analítica para el organizador | 9 | 9 | — |
| **Total** | | **32 historias únicas** | **32 finalizadas** | |

> Las historias que pasan de un Sprint a otro se cuentan en cada Sprint donde se planearon; por eso la suma de la columna "Historias planeadas" es mayor que 32.

## 2. Matriz de trazabilidad final

| RF | Requerimiento funcional (D7) | Caso de uso | Historia de usuario | Historia Jira | Sprint de cierre | Estado |
|---|---|---|---|---|---|---|
| RF01 | Autenticación de usuarios | CU-01 | HU-01 | [SCRUM-6](https://ufps-team-sigea.atlassian.net/browse/SCRUM-6) | Sprint 1 | Finalizado |
| RF02 | Administración de roles y permisos | CU-02 | HU-02 | [SCRUM-7](https://ufps-team-sigea.atlassian.net/browse/SCRUM-7) | Sprint 4 | Finalizado |
| RF03 | Creación y configuración de eventos | CU-04 | HU-04 | [SCRUM-10](https://ufps-team-sigea.atlassian.net/browse/SCRUM-10) | Sprint 1 | Finalizado |
| RF04 | Gestión de ediciones del evento | CU-04 | HU-04 | [SCRUM-10](https://ufps-team-sigea.atlassian.net/browse/SCRUM-10) | Sprint 1 | Finalizado |
| RF05 | Registro de responsables y comité organizador | CU-06 | HU-06 | [SCRUM-14](https://ufps-team-sigea.atlassian.net/browse/SCRUM-14) | Sprint 1 | Finalizado |
| RF06 | Configuración de tipos de actividades | CU-05 | HU-05 | [SCRUM-9](https://ufps-team-sigea.atlassian.net/browse/SCRUM-9) | Sprint 2 | Finalizado |
| RF07 | Registro de líneas temáticas | CU-05 | HU-05 | [SCRUM-9](https://ufps-team-sigea.atlassian.net/browse/SCRUM-9) | Sprint 2 | Finalizado |
| RF08 | Elaboración del presupuesto preliminar | CU-07 | HU-07 | [SCRUM-18](https://ufps-team-sigea.atlassian.net/browse/SCRUM-18) | Sprint 2 | Finalizado |
| RF09 | Administración de rubros presupuestales | CU-07 | HU-07 | [SCRUM-18](https://ufps-team-sigea.atlassian.net/browse/SCRUM-18) | Sprint 2 | Finalizado |
| RF10 | Registro del presupuesto aprobado | CU-29 | HU-08 | [SCRUM-20](https://ufps-team-sigea.atlassian.net/browse/SCRUM-20) | Sprint 2 | Finalizado |
| RF11 | Registro de gastos ejecutados | CU-08 | HU-09 | [SCRUM-21](https://ufps-team-sigea.atlassian.net/browse/SCRUM-21) | Sprint 2 | Finalizado |
| RF12 | Cálculo de la ejecución presupuestal | CU-08 | HU-09 | [SCRUM-21](https://ufps-team-sigea.atlassian.net/browse/SCRUM-21) | Sprint 2 | Finalizado |
| RF13 | Creación de convocatorias | CU-09 | HU-10 | [SCRUM-16](https://ufps-team-sigea.atlassian.net/browse/SCRUM-16) | Sprint 2 | Finalizado |
| RF14 | Publicación de convocatorias | CU-30 | HU-11 | [SCRUM-25](https://ufps-team-sigea.atlassian.net/browse/SCRUM-25) | Sprint 2 | Finalizado |
| RF15 | Configuración de fechas de apertura y cierre | CU-09 | HU-10 | [SCRUM-16](https://ufps-team-sigea.atlassian.net/browse/SCRUM-16) | Sprint 2 | Finalizado |
| RF16 | Registro de conferencistas | CU-10 | HU-12 | [SCRUM-27](https://ufps-team-sigea.atlassian.net/browse/SCRUM-27) | Sprint 3 | Finalizado |
| RF17 | Administración de la trayectoria de conferencistas | CU-10 | HU-12 | [SCRUM-27](https://ufps-team-sigea.atlassian.net/browse/SCRUM-27) | Sprint 3 | Finalizado |
| RF18 | Registro de autores y ponentes | CU-11 | HU-13 | [SCRUM-28](https://ufps-team-sigea.atlassian.net/browse/SCRUM-28) | Sprint 2 | Finalizado |
| RF19 | Recepción de propuestas | CU-12 | HU-14 | [SCRUM-30](https://ufps-team-sigea.atlassian.net/browse/SCRUM-30) | Sprint 3 | Finalizado |
| RF20 | Adjuntar documentos a la propuesta | CU-12 | HU-14 | [SCRUM-30](https://ufps-team-sigea.atlassian.net/browse/SCRUM-30) | Sprint 3 | Finalizado |
| RF21 | Gestión de versiones de propuestas | CU-12 | HU-14 | [SCRUM-30](https://ufps-team-sigea.atlassian.net/browse/SCRUM-30) | Sprint 3 | Finalizado |
| RF22 | Configuración de rúbricas de evaluación | CU-13 | HU-15 | [SCRUM-31](https://ufps-team-sigea.atlassian.net/browse/SCRUM-31) | Sprint 3 | Finalizado |
| RF23 | Creación del comité evaluador | CU-13 | HU-15 | [SCRUM-31](https://ufps-team-sigea.atlassian.net/browse/SCRUM-31) | Sprint 3 | Finalizado |
| RF24 | Asignación de propuestas a evaluadores | CU-14 | HU-16 | [SCRUM-32](https://ufps-team-sigea.atlassian.net/browse/SCRUM-32) | Sprint 3 | Finalizado |
| RF25 | Registro de evaluaciones | CU-15 | HU-17 | [SCRUM-33](https://ufps-team-sigea.atlassian.net/browse/SCRUM-33) | Sprint 3 | Finalizado |
| RF26 | Cálculo de puntuaciones ponderadas | CU-15 | HU-17 | [SCRUM-33](https://ufps-team-sigea.atlassian.net/browse/SCRUM-33) | Sprint 3 | Finalizado |
| RF27 | Clasificación de propuestas según resultado | CU-31 | HU-18 | [SCRUM-34](https://ufps-team-sigea.atlassian.net/browse/SCRUM-34) | Sprint 3 | Finalizado |
| RF28 | Registro de observaciones y ajustes | CU-16 | HU-19 | [SCRUM-35](https://ufps-team-sigea.atlassian.net/browse/SCRUM-35) | Sprint 3 | Finalizado |
| RF29 | Aprobación de la versión definitiva | CU-16 | HU-19 | [SCRUM-35](https://ufps-team-sigea.atlassian.net/browse/SCRUM-35) | Sprint 3 | Finalizado |
| RF30 | Creación de salas y espacios | CU-17 | HU-20 | [SCRUM-37](https://ufps-team-sigea.atlassian.net/browse/SCRUM-37) | Sprint 3 | Finalizado |
| RF31 | Registro del aforo de cada sala | CU-17 | HU-20 | [SCRUM-37](https://ufps-team-sigea.atlassian.net/browse/SCRUM-37) | Sprint 3 | Finalizado |
| RF32 | Registro de disponibilidad horaria | CU-17 | HU-20 | [SCRUM-37](https://ufps-team-sigea.atlassian.net/browse/SCRUM-37) | Sprint 3 | Finalizado |
| RF33 | Programación de actividades | CU-18 | HU-21 | [SCRUM-38](https://ufps-team-sigea.atlassian.net/browse/SCRUM-38) | Sprint 3 | Finalizado |
| RF34 | Detección de conflictos de horarios | CU-18 | HU-21 | [SCRUM-38](https://ufps-team-sigea.atlassian.net/browse/SCRUM-38) | Sprint 3 | Finalizado |
| RF35 | Detección de conflictos de salas | CU-18 | HU-21 | [SCRUM-38](https://ufps-team-sigea.atlassian.net/browse/SCRUM-38) | Sprint 3 | Finalizado |
| RF36 | Detección de conflictos de ponentes | CU-18 | HU-21 | [SCRUM-38](https://ufps-team-sigea.atlassian.net/browse/SCRUM-38) | Sprint 3 | Finalizado |
| RF37 | Permitir actividades simultáneas | CU-18 | HU-21 | [SCRUM-38](https://ufps-team-sigea.atlassian.net/browse/SCRUM-38) | Sprint 3 | Finalizado |
| RF38 | Generación automática de la agenda | CU-19 | HU-22 | [SCRUM-39](https://ufps-team-sigea.atlassian.net/browse/SCRUM-39) | Sprint 3 | Finalizado |
| RF39 | Publicación de la agenda por día | CU-19 | HU-22 | [SCRUM-39](https://ufps-team-sigea.atlassian.net/browse/SCRUM-39) | Sprint 3 | Finalizado |
| RF40 | Inscripción al evento | CU-20 | HU-23 | [SCRUM-41](https://ufps-team-sigea.atlassian.net/browse/SCRUM-41) | Sprint 4 | Finalizado |
| RF41 | Inscripción por actividad | CU-20 | HU-23 | [SCRUM-41](https://ufps-team-sigea.atlassian.net/browse/SCRUM-41) | Sprint 4 | Finalizado |
| RF42 | Control de capacidad de las salas | CU-20 | HU-23 | [SCRUM-41](https://ufps-team-sigea.atlassian.net/browse/SCRUM-41) | Sprint 4 | Finalizado |
| RF43 | Impedir inscripciones con conflicto de horario | CU-20 | HU-23 | [SCRUM-41](https://ufps-team-sigea.atlassian.net/browse/SCRUM-41) | Sprint 4 | Finalizado |
| RF44 | Generación de códigos QR | CU-21 | HU-24 | [SCRUM-43](https://ufps-team-sigea.atlassian.net/browse/SCRUM-43) | Sprint 4 | Finalizado |
| RF45 | Registro de asistencia | CU-21 | HU-24 | [SCRUM-43](https://ufps-team-sigea.atlassian.net/browse/SCRUM-43) | Sprint 4 | Finalizado |
| RF46 | Aplicación de encuestas de satisfacción | CU-22 | HU-25 | [SCRUM-44](https://ufps-team-sigea.atlassian.net/browse/SCRUM-44) | Sprint 4 | Finalizado |
| RF47 | Generación de certificados | CU-23 | HU-26 | [SCRUM-45](https://ufps-team-sigea.atlassian.net/browse/SCRUM-45) | Sprint 4 | Finalizado |
| RF48 | Consulta del historial de participantes | CU-24 | HU-27 | [SCRUM-47](https://ufps-team-sigea.atlassian.net/browse/SCRUM-47) | Sprint 4 | Finalizado |
| RF49 | Consulta del historial de ponentes | CU-24 | HU-27 | [SCRUM-47](https://ufps-team-sigea.atlassian.net/browse/SCRUM-47) | Sprint 4 | Finalizado |
| RF50 | Generación de indicadores | CU-25 | HU-29 | [SCRUM-50](https://ufps-team-sigea.atlassian.net/browse/SCRUM-50) | Sprint 4 | Finalizado |
| RF51 | Generación de dashboards | CU-25 | HU-29 | [SCRUM-50](https://ufps-team-sigea.atlassian.net/browse/SCRUM-50) | Sprint 4 | Finalizado |
| RF52 | Generación de informes parametrizables | CU-26 | HU-30 | [SCRUM-49](https://ufps-team-sigea.atlassian.net/browse/SCRUM-49) | Sprint 4 | Finalizado |
| RF53 | Exportación de información a PDF y Excel | CU-26 | HU-30 | [SCRUM-49](https://ufps-team-sigea.atlassian.net/browse/SCRUM-49) | Sprint 4 | Finalizado |
| RF54 | Consulta de información por semestre | CU-24 | HU-27 | [SCRUM-47](https://ufps-team-sigea.atlassian.net/browse/SCRUM-47) | Sprint 4 | Finalizado |
| RF55 | Mantenimiento de la memoria histórica de los eventos | CU-32 | HU-28 | [SCRUM-48](https://ufps-team-sigea.atlassian.net/browse/SCRUM-48) | Sprint 4 | Finalizado |
| RF56 | Registro de auditoría de operaciones críticas | CU-03 | HU-03 | [SCRUM-13](https://ufps-team-sigea.atlassian.net/browse/SCRUM-13) | Sprint 1 | Finalizado |
| RF57 | Registro de usuarios | CU-27 | HU-31 | [SCRUM-11](https://ufps-team-sigea.atlassian.net/browse/SCRUM-11) | Sprint 1 | Finalizado |
| RF58 | Recuperación de contraseña | CU-28 | HU-32 | [SCRUM-12](https://ufps-team-sigea.atlassian.net/browse/SCRUM-12) | Sprint 1 | Finalizado |

> Cada RF se cerró junto con su historia de usuario en Jira. Estados verificados en el tablero el 2026-12-04.


---

# Trazabilidad

Cada uno de los 58 RF se asocia a un caso de uso, a una historia de usuario, a su historia en Jira y, desde el Sprint 2, a los pull requests y a la prueba que lo verifica; cada RNF tiene una métrica y una forma de verificación. Los cambios a este documento se registran en el historial de versiones y en los commits del repositorio, mencionando la clave de Jira afectada (por ejemplo, `SCRUM-6`).
