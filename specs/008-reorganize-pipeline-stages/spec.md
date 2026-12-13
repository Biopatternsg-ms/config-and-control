# Feature Specification: Reorganización de Etapas y Orquestación del Pipeline (ADR-001)

**Feature Branch**: `008-reorganize-pipeline-stages`

**Created**: 2026-12-13

**Status**: Draft

**Input**: User description: "/speckit-specify basado en /home/yacson/Proyectos/biopatternsg-ms/SDD/config-and-control/reorganizar_pipeline"

## Clarifications

### Session 2026-12-13

- Q: ¿Cómo debe estructurarse la respuesta de consulta de ejecución del pipeline respecto a las etapas (`PUBMED_INTEGRATION`, `INFERENCES`) y sus pasos? → A: Opción A — Mantener la lista plana actual de pasos en el nuevo orden secuencial (17 pasos en total) sin cambiar la estructura del contrato de respuesta.
- Q: Cuando un usuario regenera los objetos alineados de un pipeline después de haber avanzado a pasos posteriores, ¿debe mantenerse el comportamiento actual de reiniciar solo `UPDATE_ALIGNED_OBJECTS` o debe reiniciarse en cascada desde `CONFIGURE_KNOWLEDGE_BASE` en adelante? → A: Opción B — Ampliar la regeneración de objetos alineados para que también reinicie a `PENDING` los pasos `CONFIGURE_KNOWLEDGE_BASE`, `FIND_ROLES`, `UPDATE_BIOLOGICAL_OBJECTS`, `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS` e `INFER_PATHWAYS`.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Separación de Configuración de Base de Conocimiento e Inferencias en el Flujo del Pipeline (Priority: P1)

Como investigador o usuario de la plataforma que ejecuta un pipeline de análisis biológico, necesito que la configuración de restricciones de la Base de Conocimiento (`CONFIGURE_KNOWLEDGE_BASE`), la búsqueda de roles biológicos (`FIND_ROLES`) y la verificación de roles biológicos (`UPDATE_BIOLOGICAL_OBJECTS`) formen parte de la etapa de construcción de la Base de Conocimiento ("Build Knowledge Bases" / `PUBMED_INTEGRATION`), separadas de la etapa de inferencias ("Inferences" / `INFERENCES`), para poder curar y validar el conocimiento biológico antes de configurar y ejecutar inferencias de rutas causales.

**Why this priority**: Es el núcleo de ADR-001. Sin la reorganización de etapas, pasos y metadatos visibles en el seguimiento de ejecución del pipeline, los usuarios y clientes no pueden distinguir las fases de curación de conocimiento de las fases de inferencia causal.

**Independent Test**: Puede probarse de forma independiente consultando el estado de ejecución de un pipeline y verificando que la lista plana secuencial de 17 pasos refleja exactamente los 9 pasos de la etapa `PUBMED_INTEGRATION` ("Build Knowledge Bases", terminando en `CONFIGURE_KNOWLEDGE_BASE`, `FIND_ROLES` y `UPDATE_BIOLOGICAL_OBJECTS` mostrado como "Verify Biological Roles"), seguidos por los 3 pasos de la etapa `INFERENCES` ("Inferences": `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS`, `INFER_PATHWAYS`) con sus nombres y descripciones actualizadas, manteniendo la estructura plana del contrato actual.

**Acceptance Scenarios**:

1. **Given** un pipeline existente cuyo seguimiento de ejecución es consultado por un usuario o cliente, **When** el sistema construye el reporte de ejecución del pipeline, **Then** devuelve la lista plana secuencial de 17 pasos manteniendo la estructura actual del contrato, donde los 9 pasos asociados internamente a la etapa `PUBMED_INTEGRATION` ("Build Knowledge Bases") aparecen en este orden: `COMBINATIONS`, `SEARCH_PUBMED_IDS`, `SEARCH_PUBTATOR`, `BUILD_KNOWLEDGE_BASE`, `GENERATE_ALIGNED_OBJECTS`, `UPDATE_ALIGNED_OBJECTS`, `CONFIGURE_KNOWLEDGE_BASE`, `FIND_ROLES`, y `UPDATE_BIOLOGICAL_OBJECTS`.
2. **Given** el reporte de ejecución del pipeline, **When** se inspeccionan los metadatos visibles de los pasos actualizados, **Then** `CONFIGURE_KNOWLEDGE_BASE` se presenta con el nombre visible "Configure Knowledge Base", la descripción "Configures biological restriction level for Knowledge Base curation." y un ícono de configuración; `UPDATE_BIOLOGICAL_OBJECTS` mantiene su identificador interno pero se muestra como "Verify Biological Roles"; y `CONFIGURE_INFERENCES` muestra la descripción "Configures pathway search depth and Prolog rules for start, intermediate, and end causal events."
3. **Given** un pipeline existente cuyo seguimiento de ejecución es consultado, **When** el sistema construye los pasos finales del reporte de ejecución, **Then** los pasos asociados internamente a la etapa `INFERENCES` ("Inferences") son únicamente los últimos 3 pasos en orden: `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS` e `INFER_PATHWAYS`.
4. **Given** una solicitud de actualización de paso que referencia el nuevo paso tanto en mayúsculas (`CONFIGURE_KNOWLEDGE_BASE`) como en minúsculas (`configure_knowledge_base`), **When** el sistema interpreta el identificador del paso, **Then** ambos formatos son reconocidos de manera consistente como el paso `CONFIGURE_KNOWLEDGE_BASE`.

---

### User Story 2 - Orquestación de Transiciones, Disparo de Búsqueda de Roles y Reseteo Selectivo (Priority: P1)

Como usuario que avanza y reajusta parámetros en un pipeline, necesito que al completar la configuración de la Base de Conocimiento se dispare automáticamente la búsqueda de roles biológicos a través del servicio de integración bibliográfica (PubMed) y se reinicien únicamente los pasos posteriores dependientes, mientras que al reconfigurar los parámetros de inferencia solo se reinicie el cálculo final de inferencias sin volver a ejecutar la búsqueda de roles ni alterar los roles biológicos ya verificados.

**Why this priority**: Garantiza la integridad de los datos biológicos y evita recálculos costosos e innecesarios. Desacoplar el disparo de `FIND_ROLES` de la configuración de inferencias permite iterar rápidamente sobre reglas de inferencia sin perder la curación manual de roles biológicos.

**Independent Test**: Puede probarse completando secuencialmente cada paso desde `UPDATE_ALIGNED_OBJECTS` hasta `INFER_PATHWAYS` y verificando en cada transición: (a) qué pasos son reiniciados a `PENDING`, (b) qué paso siguiente avanza a `IN_PROGRESS`, y (c) si se emite o no un disparo asíncrono hacia el servicio de integración bibliográfica.

**Acceptance Scenarios**:

1. **Given** un pipeline con el paso `UPDATE_ALIGNED_OBJECTS` en ejecución, **When** dicho paso se marca como `COMPLETED`, **Then** no se reinicia ningún paso, el paso `CONFIGURE_KNOWLEDGE_BASE` pasa a `IN_PROGRESS` y el sistema espera interacción manual del usuario sin disparos automáticos.
2. **Given** un pipeline en el paso `CONFIGURE_KNOWLEDGE_BASE`, **When** el usuario completa `CONFIGURE_KNOWLEDGE_BASE` (por ejemplo, registrando la métrica de nivel de restricción), **Then** el sistema reinicia a `PENDING` los pasos `UPDATE_BIOLOGICAL_OBJECTS`, `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS` e `INFER_PATHWAYS`, marca `FIND_ROLES` como `IN_PROGRESS` y dispara de forma asíncrona la búsqueda de roles en el servicio de integración bibliográfica (PubMed) enviando el identificador del pipeline, los objetos alineados y el identificador del usuario.
3. **Given** un pipeline con `FIND_ROLES` en ejecución, **When** el servicio de integración bibliográfica reporta `FIND_ROLES` como `COMPLETED`, **Then** no se reinicia ningún paso, el paso `UPDATE_BIOLOGICAL_OBJECTS` pasa a `IN_PROGRESS` y queda a la espera de verificación manual del usuario.
4. **Given** un pipeline con `UPDATE_BIOLOGICAL_OBJECTS` en ejecución, **When** el usuario completa la verificación de roles (`COMPLETED`), **Then** únicamente el paso `INFER_PATHWAYS` se reinicia a `PENDING`, el paso `CONFIGURE_INFERENCES` pasa a `IN_PROGRESS` y no se dispara ningún proceso automático.
5. **Given** un pipeline con los roles biológicos ya verificados y `CONFIGURE_INFERENCES` en ejecución o re-ejecutado, **When** el usuario completa `CONFIGURE_INFERENCES`, **Then** únicamente `INFER_PATHWAYS` se reinicia a `PENDING`, el paso `SELECT_CLOSING_OBJECTS` pasa a `IN_PROGRESS`, y el sistema **no** dispara la búsqueda de roles ni modifica el estado de la Base de Conocimiento, `FIND_ROLES` ni `UPDATE_BIOLOGICAL_OBJECTS`.
6. **Given** un pipeline con `SELECT_CLOSING_OBJECTS` en ejecución, **When** se marca como `COMPLETED`, **Then** no se reinicia ningún paso y el pipeline queda listo para que el usuario dispare manualmente `INFER_PATHWAYS`.
7. **Given** un pipeline con `INFER_PATHWAYS` en ejecución, **When** se marca como `COMPLETED`, **Then** no se reinicia ningún paso y se considera finalizada la ejecución del pipeline.

---

### User Story 3 - Reanudación Automática de Pipelines Interrumpidos en Búsqueda de Roles (Priority: P2)

Como operador de la plataforma, necesito que si el servicio de integración bibliográfica (PubMed) se reinicia mientras uno o más pipelines estaban ejecutando el paso `FIND_ROLES` en estado `IN_PROGRESS`, el mecanismo de reanudación automática identifique estos pipelines y los reorqueste desde su paso predecesor (`CONFIGURE_KNOWLEDGE_BASE`), para evitar pipelines bloqueados indefinidamente tras caídas o despliegues.

**Why this priority**: Al migrar `FIND_ROLES` a la etapa `PUBMED_INTEGRATION` y ser ejecutado por el servicio de integración bibliográfica, la capacidad de recuperación automática ante fallos debe contemplar este nuevo paso asíncrono para mantener la resiliencia del sistema.

**Independent Test**: Puede probarse registrando un pipeline detenido en `FIND_ROLES` con estado `IN_PROGRESS`, ejecutando el flujo de reanudación para el servicio de integración bibliográfica y comprobando que se resuelve `CONFIGURE_KNOWLEDGE_BASE` como paso anterior y se vuelve a disparar la búsqueda de roles.

**Acceptance Scenarios**:

1. **Given** un pipeline cuyo paso activo es `FIND_ROLES` con estado `IN_PROGRESS`, **When** el servicio de integración bibliográfica solicita la reanudación de pipelines pendientes, **Then** el sistema incluye dicho pipeline en la reanudación, resuelve `CONFIGURE_KNOWLEDGE_BASE` como su paso inmediatamente anterior y re-ejecuta la orquestación correspondiente para relanzar la búsqueda de roles.
2. **Given** un pipeline en `FIND_ROLES` con estado `COMPLETED` o `PENDING`, **When** se ejecuta la reanudación de pipelines para el servicio de integración bibliográfica, **Then** dicho pipeline no es relanzado.

---

### Edge Cases

- **Regeneración de objetos alineados con pasos posteriores ya avanzados**: Si un usuario solicita regenerar los objetos alineados de un pipeline que ya avanzó a `CONFIGURE_KNOWLEDGE_BASE` o pasos posteriores, el sistema debe reiniciar a `PENDING` tanto `UPDATE_ALIGNED_OBJECTS` como todos los pasos dependientes (`CONFIGURE_KNOWLEDGE_BASE`, `FIND_ROLES`, `UPDATE_BIOLOGICAL_OBJECTS`, `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS` e `INFER_PATHWAYS`) antes de relanzar la generación de objetos alineados, evitando conservar resultados basados en alineaciones obsoletas.
- **Reconfiguración repetida de la Base de Conocimiento**: Si un usuario ya completó inferencias (`INFER_PATHWAYS` en `COMPLETED`) y decide regresar a modificar `CONFIGURE_KNOWLEDGE_BASE`, todos los pasos dependientes (`UPDATE_BIOLOGICAL_OBJECTS`, `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS`, `INFER_PATHWAYS`) deben volver a `PENDING` antes de relanzar `FIND_ROLES`, evitando resultados obsoletos de inferencias anteriores.
- **Reconfiguración repetida de Inferencias**: Si un usuario ya ejecutó `INFER_PATHWAYS` y modifica `CONFIGURE_INFERENCES`, solo `INFER_PATHWAYS` debe volver a `PENDING`; los pasos previos de la Base de Conocimiento (`CONFIGURE_KNOWLEDGE_BASE`, `FIND_ROLES`, `UPDATE_BIOLOGICAL_OBJECTS`) deben conservar intactos sus estados y métricas.
- **Identificadores de paso con formato mixto o inválido**: Un valor de paso no reconocido en la actualización debe ser rechazado con error de validación, mientras que `CONFIGURE_KNOWLEDGE_BASE` y `configure_knowledge_base` (sin distinguir mayúsculas/minúsculas según la convención existente) deben resolverse correctamente.
- **Fallo en el disparo asíncrono de búsqueda de roles**: Si el servicio de integración bibliográfica no está disponible al completarse `CONFIGURE_KNOWLEDGE_BASE`, el fallo debe manejarse consistentemente con el comportamiento actual de reintentos y reporte de errores del orquestador, sin dejar el estado inconsistente respecto a la política de reanudación.
- **Sin datos históricos productivos**: Dado que no existen pipelines productivos almacenados con la secuencia previa de pasos, no se requiere migración retroactiva de historiales existentes.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: El sistema DEBE definir el nuevo paso `CONFIGURE_KNOWLEDGE_BASE` (identificador textual `configure_knowledge_base`) dentro de la etapa `PUBMED_INTEGRATION`, ubicado inmediatamente después de `UPDATE_ALIGNED_OBJECTS` y antes de `FIND_ROLES`.
- **FR-002**: El sistema DEBE reasignar los pasos `FIND_ROLES` (`find_roles`) y `UPDATE_BIOLOGICAL_OBJECTS` (`update_biological_objects`) desde la etapa `INFERENCES` hacia la etapa `PUBMED_INTEGRATION`, de modo que `PUBMED_INTEGRATION` contenga exactamente 9 pasos en orden secuencial.
- **FR-003**: El sistema DEBE limitar la etapa `INFERENCES` exclusivamente a los 3 pasos ordenados: `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS` e `INFER_PATHWAYS`.
- **FR-004**: El sistema DEBE aceptar `CONFIGURE_KNOWLEDGE_BASE` y `configure_knowledge_base` al resolver identificadores de paso en operaciones de actualización de estado del pipeline, permitiendo registrar métricas asociadas (como el nivel de restricción biológica).
- **FR-005**: El sistema DEBE mantener la estructura plana actual de la lista de pasos en la consulta de ejecución del pipeline (17 pasos en total en su nuevo orden secuencial) y exponer los siguientes metadatos de presentación:
  - `CONFIGURE_KNOWLEDGE_BASE`: nombre visible `"Configure Knowledge Base"`, descripción `"Configures biological restriction level for Knowledge Base curation."` e ícono visual de configuración (`"SlidersHorizontal"`).
  - `UPDATE_BIOLOGICAL_OBJECTS`: nombre visible `"Verify Biological Roles"`, conservando su identificador interno `UPDATE_BIOLOGICAL_OBJECTS` / `update_biological_objects`.
  - `CONFIGURE_INFERENCES`: descripción `"Configures pathway search depth and Prolog rules for start, intermediate, and end causal events."`.
- **FR-006**: Cuando `UPDATE_ALIGNED_OBJECTS` se marque como `COMPLETED`, el sistema DEBE establecer `CONFIGURE_KNOWLEDGE_BASE` como `IN_PROGRESS` sin reiniciar otros pasos ni disparar procesos asíncronos.
- **FR-007**: Cuando `CONFIGURE_KNOWLEDGE_BASE` se marque como `COMPLETED`, el sistema DEBE:
  1. Reiniciar a `PENDING` los pasos `UPDATE_BIOLOGICAL_OBJECTS`, `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS` e `INFER_PATHWAYS`.
  2. Establecer `FIND_ROLES` como `IN_PROGRESS`.
  3. Disparar de forma asíncrona la operación de búsqueda de roles en el servicio de integración bibliográfica (PubMed), enviando el contexto del usuario, el identificador del pipeline y los objetos alineados.
- **FR-008**: El sistema DEBE enrutar el disparo asíncrono de búsqueda de roles biológicos exclusivamente hacia el servicio de integración bibliográfica (PubMed) y retirar dicho disparo del servicio de inferencias, reservando la comunicación con el servicio de inferencias únicamente para la inferencia de rutas.
- **FR-009**: Cuando `FIND_ROLES` se marque como `COMPLETED`, el sistema DEBE establecer `UPDATE_BIOLOGICAL_OBJECTS` como `IN_PROGRESS` sin reiniciar pasos ni disparar procesos asíncronos.
- **FR-010**: Cuando `UPDATE_BIOLOGICAL_OBJECTS` se marque como `COMPLETED`, el sistema DEBE reiniciar únicamente `INFER_PATHWAYS` a `PENDING` y establecer `CONFIGURE_INFERENCES` como `IN_PROGRESS` sin disparar procesos asíncronos.
- **FR-011**: Cuando `CONFIGURE_INFERENCES` se marque como `COMPLETED`, el sistema DEBE reiniciar únicamente `INFER_PATHWAYS` a `PENDING` y establecer `SELECT_CLOSING_OBJECTS` como `IN_PROGRESS`, SIN disparar la búsqueda de roles y SIN modificar los pasos de la etapa `PUBMED_INTEGRATION` (`CONFIGURE_KNOWLEDGE_BASE`, `FIND_ROLES`, `UPDATE_BIOLOGICAL_OBJECTS`).
- **FR-012**: Cuando `SELECT_CLOSING_OBJECTS` se marque como `COMPLETED`, el sistema NO DEBE reiniciar ningún paso ni disparar automáticamente `INFER_PATHWAYS`, dejando el pipeline listo para su disparo manual; cuando `INFER_PATHWAYS` se marque como `COMPLETED`, el sistema DEBE dar por finalizada la ejecución sin reinicios adicionales.
- **FR-013**: El mecanismo de reanudación automática de pipelines para la etapa `PUBMED_INTEGRATION` DEBE reconocer `FIND_ROLES` como paso reanudable y resolver `CONFIGURE_KNOWLEDGE_BASE` como su paso predecesor para re-ejecutar la orquestación.
- **FR-014**: Cuando un usuario solicite regenerar los objetos alineados de un pipeline, el sistema DEBE reiniciar a `PENDING` los pasos `UPDATE_ALIGNED_OBJECTS`, `CONFIGURE_KNOWLEDGE_BASE`, `FIND_ROLES`, `UPDATE_BIOLOGICAL_OBJECTS`, `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS` e `INFER_PATHWAYS` antes de relanzar la generación de objetos alineados en el servicio de integración bibliográfica (PubMed).

### Key Entities *(include if feature involves data)*

- **Pipeline Stage (Etapa del Pipeline)**: Agrupación lógica de alto nivel que organiza el flujo de trabajo biológico en fases visibles para el usuario (`PUBMED_INTEGRATION` / "Build Knowledge Bases" con 9 pasos, e `INFERENCES` / "Inferences" con 3 pasos).
- **Pipeline Step (Paso del Pipeline)**: Unidad discreta de trabajo con identificador interno, etapa contenedora, nombre visible, descripción, ícono, estado (`PENDING`, `IN_PROGRESS`, `COMPLETED`) y métricas opcionales. Incluye el nuevo paso `CONFIGURE_KNOWLEDGE_BASE`.
- **Pipeline Configuration (Configuración del Pipeline)**: Entidad central que mantiene el estado actual del pipeline, el historial de estados y métricas por paso, los objetos alineados y la referencia al usuario propietario necesaria para los disparos asíncronos.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: El 100% de las consultas de estado de ejecución de pipelines mantienen el formato plano existente con los 17 pasos en orden secuencial (9 correspondientes a `PUBMED_INTEGRATION` y 3 a `INFERENCES`), con los nombres visibles y descripciones actualizadas según ADR-001.
- **SC-002**: El 100% de las transiciones de la máquina de estados desde `UPDATE_ALIGNED_OBJECTS` hasta `INFER_PATHWAYS` ejecutan exactamente los reinicios a `PENDING`, avances a `IN_PROGRESS` y disparos asíncronos especificados, con 0 disparos indebidos de búsqueda de roles al completar `CONFIGURE_INFERENCES`.
- **SC-003**: El 100% de las invocaciones de búsqueda de roles biológicos se enrutan exclusivamente hacia el servicio de integración bibliográfica (PubMed), y 0 invocaciones de búsqueda de roles se envían al servicio de inferencias.
- **SC-004**: El 100% de los pipelines interrumpidos en el paso `FIND_ROLES` en estado `IN_PROGRESS` son detectados y reanudados automáticamente desde `CONFIGURE_KNOWLEDGE_BASE` cuando se ejecuta la recuperación del servicio de integración bibliográfica.

## Assumptions

- **Ícono de `CONFIGURE_KNOWLEDGE_BASE`**: El documento de referencia propone `"SlidersHorizontal"` o `"Activity"`; se adopta `"SlidersHorizontal"` por defecto para distinguir visualmente el paso de configuración de restricciones.
- **Sin migración de datos históricos**: No existen datos productivos almacenados con la secuencia previa de pasos, por lo que no se contempla migración de documentos existentes.
- **Servicio externo preparado**: El servicio de integración bibliográfica (PubMed) expone la operación correspondiente para recibir solicitudes de búsqueda de roles con el identificador del pipeline, los objetos alineados y el identificador del usuario.
- **Mantenimiento de contratos existentes**: Las operaciones de actualización de paso, consulta de ejecución y reanudación de pipelines mantienen su estructura general de entrada/salida, actualizando únicamente el conjunto de pasos válidos, la agrupación de etapas y el comportamiento de orquestación.
- **Sincronización documental**: Conforme a la gobernanza del servicio, la documentación de casos de uso y arquitectura afectada se actualizará junto con la implementación.
