# Data Model & State Machine: Reorganización de Etapas y Orquestación del Pipeline (ADR-001)

**Feature**: `008-reorganize-pipeline-stages`  
**Date**: 2026-12-13  
**Spec**: [spec.md](./spec.md)

## 1. Domain Enum: `PipelineSteps`

Orden secuencial completo (17 pasos totales) y pertenencia a `PipelineStage`:

| # | Enum Constant | Text Value (`value`) | Stage (`PipelineStage`) | Change |
|---|---------------|----------------------|-------------------------|--------|
| 1 | `CONFIG` | `configuration` | `INIT` | Unchanged |
| 2 | `LAUNCH` | `launched` | `INIT` | Unchanged |
| 3 | `TRANSCRIPTION_FACTOR` | `transcription_factor` | `BIOLOGICAL_OBJECT` | Unchanged |
| 4 | `EXPERT_OBJECTS` | `expert_objects` | `BIOLOGICAL_OBJECT` | Unchanged |
| 5 | `SEARCH_LEVELS` | `search_levels` | `BIOLOGICAL_OBJECT` | Unchanged |
| 6 | `COMBINATIONS` | `combinations` | `PUBMED_INTEGRATION` | Unchanged |
| 7 | `SEARCH_PUBMED_IDS` | `search_pubmed_ids` | `PUBMED_INTEGRATION` | Unchanged |
| 8 | `SEARCH_PUBTATOR` | `search_pubtator` | `PUBMED_INTEGRATION` | Unchanged |
| 9 | `BUILD_KNOWLEDGE_BASE` | `build_knowledge_base` | `PUBMED_INTEGRATION` | Unchanged |
| 10 | `GENERATE_ALIGNED_OBJECTS` | `generate_aligned_objects` | `PUBMED_INTEGRATION` | Unchanged |
| 11 | `UPDATE_ALIGNED_OBJECTS` | `update_aligned_objects` | `PUBMED_INTEGRATION` | Unchanged |
| 12 | `CONFIGURE_KNOWLEDGE_BASE` | `configure_knowledge_base` | `PUBMED_INTEGRATION` | **NEW** |
| 13 | `FIND_ROLES` | `find_roles` | `PUBMED_INTEGRATION` | **MOVED** (from `INFERENCES`) |
| 14 | `UPDATE_BIOLOGICAL_OBJECTS` | `update_biological_objects` | `PUBMED_INTEGRATION` | **MOVED** (from `INFERENCES`) |
| 15 | `CONFIGURE_INFERENCES` | `configure_inferences` | `INFERENCES` | Unchanged stage, reordered after `UPDATE_BIOLOGICAL_OBJECTS` |
| 16 | `SELECT_CLOSING_OBJECTS` | `select_closing_objects` | `INFERENCES` | Unchanged |
| 17 | `INFER_PATHWAYS` | `infer_pathways` | `INFERENCES` | Unchanged |

### Validation Rules (`PipelineSteps.fromString`)
- Accepts case-insensitive match on either enum constant name (e.g. `"CONFIGURE_KNOWLEDGE_BASE"`) or `value` (e.g. `"configure_knowledge_base"`).
- `null` returns `null`.
- Unrecognized string throws `IllegalArgumentException`.

## 2. Execution View Metadata (`PipelineExecutionServiceImpl`)

Metadatos nuevos o modificados en `PipelineStepExecutionResponse` (manteniendo la estructura plana de `ExperimentExecutionResponse.steps` con 17 elementos):

| Step | `id` | Visible Name (`name`) | Description (`description`) | Icon (`icon`) |
|------|------|-----------------------|-----------------------------|---------------|
| `CONFIGURE_KNOWLEDGE_BASE` | `step-configure_knowledge_base` | `Configure Knowledge Base` | `Configures biological restriction level for Knowledge Base curation.` | `SlidersHorizontal` |
| `UPDATE_BIOLOGICAL_OBJECTS` | `step-update_biological_objects` | `Verify Biological Roles` | `Manual review and editing of biological roles and biotypes for entities.` *(unchanged)* | `FileText` *(unchanged)* |
| `CONFIGURE_INFERENCES` | `step-configure_inferences` | `Configure Inferences` *(unchanged)* | `Configures pathway search depth and Prolog rules for start, intermediate, and end causal events.` | `Activity` *(unchanged)* |

## 3. State Machine & Cascading Reset Matrix (`PipelineStepOrchestratorImpl`)

Disparada cuando `UpdatePipelineStepUseCase` recibe un paso con `status == Status.COMPLETED`:

| Completed Step | Steps Reset to `PENDING` | Next Step Set to `IN_PROGRESS` | Async Outbound Trigger | Failure Handling |
|----------------|--------------------------|--------------------------------|------------------------|------------------|
| `UPDATE_ALIGNED_OBJECTS` | *(none)* | `CONFIGURE_KNOWLEDGE_BASE` | *(none — manual UI)* | N/A |
| `CONFIGURE_KNOWLEDGE_BASE` | `UPDATE_BIOLOGICAL_OBJECTS`, `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS`, `INFER_PATHWAYS` | `FIND_ROLES` | `TriggerPubmedIntegration.executeFindRoles(pipelineConfig)` → `POST /pubmed/find-roles` | Catch `Exception` → set `FIND_ROLES` to `Status.FAILED` |
| `FIND_ROLES` | *(none)* | `UPDATE_BIOLOGICAL_OBJECTS` | *(none — manual UI)* | N/A |
| `UPDATE_BIOLOGICAL_OBJECTS` | `INFER_PATHWAYS` | `CONFIGURE_INFERENCES` | *(none — manual UI)* | N/A |
| `CONFIGURE_INFERENCES` | `INFER_PATHWAYS` | `SELECT_CLOSING_OBJECTS` | *(none — manual UI; MUST NOT call `executeFindRoles` or alter KB steps)* | N/A |
| `SELECT_CLOSING_OBJECTS` | *(none)* | *(none — ready for manual `INFER_PATHWAYS` launch)* | *(none)* | N/A |
| `INFER_PATHWAYS` | *(none)* | *(none — end of pipeline)* | *(none)* | N/A |

## 4. Cascading Reset on Aligned Objects Regeneration (`RegenerateAlignedObjectsUseCase`)

Cuando se ejecuta `RegenerateAlignedObjectsUseCase.execute(pipelineId)`:
1. Validar existencia del pipeline (`UnprocessableEntityException` si no existe).
2. Reiniciar a `Status.PENDING` los 7 pasos:
   - `UPDATE_ALIGNED_OBJECTS`
   - `CONFIGURE_KNOWLEDGE_BASE`
   - `FIND_ROLES`
   - `UPDATE_BIOLOGICAL_OBJECTS`
   - `CONFIGURE_INFERENCES`
   - `SELECT_CLOSING_OBJECTS`
   - `INFER_PATHWAYS`
3. Invocar `TriggerPubmedIntegration.executeGenerateAlignedObjects(pipeline)`.

## 5. Automatic Pipeline Resumption (`ResumePipelineUseCase` & `PipelineStepOrchestratorImpl`)

### Candidate Steps for `MicroService.PUBMED_INTEGRATION`
- `COMBINATIONS` → predecessor: `SEARCH_LEVELS`
- `SEARCH_PUBMED_IDS` → predecessor: `COMBINATIONS`
- `SEARCH_PUBTATOR` → predecessor: `SEARCH_PUBMED_IDS`
- `BUILD_KNOWLEDGE_BASE` → predecessor: `SEARCH_PUBTATOR`
- `GENERATE_ALIGNED_OBJECTS` → predecessor: `BUILD_KNOWLEDGE_BASE`
- **`FIND_ROLES` → predecessor: `CONFIGURE_KNOWLEDGE_BASE`** *(NEW)*

## 6. Persistence & Migration
- Sin cambios de esquema en colecciones MongoDB (`PipelineConfig` almacena `step` y `statuses` como strings/enums compatibles).
- Sin migración de datos históricos (sin datos productivos almacenados).
