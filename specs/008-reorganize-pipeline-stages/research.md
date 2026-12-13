# Research & Design Decisions: Reorganización de Etapas y Orquestación del Pipeline (ADR-001)

**Feature**: `008-reorganize-pipeline-stages`  
**Date**: 2026-12-13  
**Spec**: [spec.md](./spec.md)

## 1. Reorganización de `PipelineSteps` y `PipelineStage`

- **Decision**: Insertar `CONFIGURE_KNOWLEDGE_BASE("configure_knowledge_base", PipelineStage.PUBMED_INTEGRATION)` inmediatamente después de `UPDATE_ALIGNED_OBJECTS` en `PipelineSteps.java`, y reasignar `FIND_ROLES` y `UPDATE_BIOLOGICAL_OBJECTS` a `PipelineStage.PUBMED_INTEGRATION` antes de `CONFIGURE_INFERENCES`. El enum pasará de 16 a 17 pasos totales (`PUBMED_INTEGRATION` con 9 pasos, `INFERENCES` con 3 pasos).
- **Rationale**: `PipelineSteps.fromString(String)` ya realiza comparación insensible a mayúsculas/minúsculas tanto por `name()` como por `value`, por lo que `CONFIGURE_KNOWLEDGE_BASE` y `configure_knowledge_base` funcionarán automáticamente sin lógica adicional. Asimismo, `PipelineExecutionServiceImpl` itera `PipelineSteps.values()` en orden de declaración, por lo que el orden del enum gobierna directamente el orden de la lista plana de pasos devuelta por `GET /config-and-control/pipelines/{id}/execution`.
- **Alternatives considered**:
  - Mantener el orden del enum y reordenar manualmente en `PipelineExecutionServiceImpl`: rechazado porque duplicaría la fuente de verdad del orden del pipeline y aumentaría el riesgo de desincronización.

## 2. Contrato de Respuesta de `GET /config-and-control/pipelines/{id}/execution`

- **Decision**: Mantener intacta la estructura plana actual de `ExperimentExecutionResponse` (`List<PipelineStepExecutionResponse>` con 17 elementos en el nuevo orden secuencial) y actualizar únicamente los metadatos de presentación en `PipelineExecutionServiceImpl`:
  - `CONFIGURE_KNOWLEDGE_BASE`: nombre `"Configure Knowledge Base"`, descripción `"Configures biological restriction level for Knowledge Base curation."`, ícono `"SlidersHorizontal"`.
  - `UPDATE_BIOLOGICAL_OBJECTS`: nombre visible `"Verify Biological Roles"` (conservando `id = "step-update_biological_objects"`).
  - `CONFIGURE_INFERENCES`: descripción `"Configures pathway search depth and Prolog rules for start, intermediate, and end causal events."`.
- **Rationale**: Confirmado en la sesión de clarificación (Q1 → Opción A). Evita cambios disruptivos en consumidores frontend existentes mientras entrega los 17 pasos ordenados y los metadatos actualizados de ADR-001.
- **Alternatives considered**:
  - Agrupar la respuesta en objetos de etapa o agregar campo `stage` a cada elemento: rechazado en clarificación para preservar compatibilidad hacia atrás con el contrato actual.

## 3. Migración del Disparo `executeFindRoles` de `inferences-api` a `pubmed-integration-api`

- **Decision**:
  - Agregar `void executeFindRoles(PipelineConfig pipelineConfig)` a `TriggerPubmedIntegration` (puerto de salida) y removerla de `TriggerInferences`.
  - Agregar `@POST @Path("/pubmed/find-roles") void findRoles(FindRolesRequest request, @HeaderParam("x-user-id") String userId)` a `PubmedRestClient` y remover `@POST @Path("/inferences/find-roles")` de `InferencesRestClient`.
  - Implementar `executeFindRoles` en `PubmedIntegrationAdapter` preservando la validación estricta de `x-user-id` en `SessionUtil` (lanzando `IllegalStateException` si falta o está vacío) y el fallback de `alignedExpertObjects` hacia `expertObjects` (extrayendo `ExpertObjectConfig::getSymbol` mediante un método helper privado, cumpliendo la regla de pureza de lambdas de la Constitución Principio V).
  - Eliminar `executeFindRoles` de `InferencesAdapter`, manteniendo intacta `executeInferPathways`.
  - Conservar el DTO `FindRolesRequest(pipelineId, alignedObjects)` sin cambios (ya es un `record` con `toString()` explícito generado por Java).
- **Rationale**: Alinea los límites de microservicios definidos en ADR-001: la identificación de roles biológicos forma parte de la curación de la Base de Conocimiento en `pubmed-integration`, dejando `inferences` dedicado exclusivamente al motor Prolog de inferencia de rutas.
- **Alternatives considered**:
  - Dejar `executeFindRoles` deprecado en `TriggerInferences`: rechazado porque violaría `SC-003` (0 invocaciones de búsqueda de roles hacia el servicio de inferencias) y dejaría código muerto.

## 4. Máquina de Estados, Reseteos en Cascada y Reanudación (`PipelineStepOrchestratorImpl` y `ResumePipelineUseCase`)

- **Decision**:
  - Actualizar `PipelineStepOrchestratorImpl.orchestrate(PipelineConfig, PipelineSteps)`:
    - `UPDATE_ALIGNED_OBJECTS` → `CONFIGURE_KNOWLEDGE_BASE` a `IN_PROGRESS` (sin reseteos ni disparo).
    - `CONFIGURE_KNOWLEDGE_BASE` → resetear `UPDATE_BIOLOGICAL_OBJECTS`, `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS`, `INFER_PATHWAYS` a `PENDING`; `FIND_ROLES` a `IN_PROGRESS`; invocar `triggerPubmedIntegration.executeFindRoles(pipelineConfig)` (con fallback a `Status.FAILED` en caso de excepción, siguiendo el patrón existente del orquestador).
    - `FIND_ROLES` → `UPDATE_BIOLOGICAL_OBJECTS` a `IN_PROGRESS`.
    - `UPDATE_BIOLOGICAL_OBJECTS` → resetear `INFER_PATHWAYS` a `PENDING`; `CONFIGURE_INFERENCES` a `IN_PROGRESS`.
    - `CONFIGURE_INFERENCES` → resetear `INFER_PATHWAYS` a `PENDING`; `SELECT_CLOSING_OBJECTS` a `IN_PROGRESS` (sin invocar `executeFindRoles` ni tocar pasos de `PUBMED_INTEGRATION`).
    - `SELECT_CLOSING_OBJECTS` e `INFER_PATHWAYS` → sin reseteos ni transiciones automáticas.
  - Actualizar `PipelineStepOrchestratorImpl.resolvePreviousStep`: agregar `case FIND_ROLES -> PipelineSteps.CONFIGURE_KNOWLEDGE_BASE;`.
  - Actualizar `ResumePipelineUseCase.PUBMED_STEPS`: incluir `PipelineSteps.FIND_ROLES` en la lista de pasos candidatos reanudables para `MicroService.PUBMED_INTEGRATION`.
- **Rationale**: Garantiza cumplimiento exacto de `FR-006` a `FR-013` y asegura que un pipeline detenido en `FIND_ROLES` (`IN_PROGRESS`) sea detectado por `ResumePipelineUseCase` y reorquestado desde `CONFIGURE_KNOWLEDGE_BASE`.
- **Alternatives considered**:
  - Omitir `FIND_ROLES` de `PUBMED_STEPS`: rechazado porque `ResumePipelineUseCase` nunca consultaría pipelines en `FIND_ROLES` y `resolvePreviousStep` para `FIND_ROLES` sería código inalcanzable.

## 5. Reseteo en Cascada en `RegenerateAlignedObjectsUseCase`

- **Decision**: En `RegenerateAlignedObjectsUseCase.execute(String pipelineId)`, reiniciar a `PENDING` los pasos `UPDATE_ALIGNED_OBJECTS`, `CONFIGURE_KNOWLEDGE_BASE`, `FIND_ROLES`, `UPDATE_BIOLOGICAL_OBJECTS`, `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS` e `INFER_PATHWAYS` (en orden) antes de invocar `triggerPubmedIntegration.executeGenerateAlignedObjects(pipeline)`.
- **Rationale**: Confirmado en la sesión de clarificación (Q2 → Opción B, `FR-014`). Previene que queden resultados de curación de KB o inferencias en estado `COMPLETED` derivados de una alineación previa ya invalidada.
- **Alternatives considered**:
  - Resetear solo `UPDATE_ALIGNED_OBJECTS`: rechazado en clarificación por el riesgo de inconsistencia de datos en pasos posteriores.

## 6. Sincronización Documental Obligatoria (Constitución Principio IV)

- **Decision**: Actualizar en inglés los archivos afectados bajo `.agents/use_cases/`:
  - `.agents/use_cases/UpdatePipelineStepUseCase.md` (nueva tabla de transiciones, `CONFIGURE_KNOWLEDGE_BASE`, migración de `FIND_ROLES` a `TriggerPubmedIntegration`, reseteos selectivos).
  - `.agents/use_cases/GetPipelineExecutionUseCase.md` (17 pasos en nuevo orden, nombres visibles y descripciones actualizadas).
  - `.agents/use_cases/ResumePipelineUseCase.md` (inclusión de `FIND_ROLES` en `PUBMED_STEPS` y `resolvePreviousStep` → `CONFIGURE_KNOWLEDGE_BASE`).
  - `.agents/use_cases/RegenerateAlignedObjectsUseCase.md` (reseteo en cascada de los 7 pasos desde `UPDATE_ALIGNED_OBJECTS` hasta `INFER_PATHWAYS`).
- **Rationale**: Requerido de forma no negociable por el Principio IV de la Constitución y verificado por `DocumentationGovernanceTest`.
