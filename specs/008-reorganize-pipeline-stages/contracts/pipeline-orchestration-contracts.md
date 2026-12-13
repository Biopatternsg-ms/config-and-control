# Interface Contracts: Reorganización de Etapas y Orquestación del Pipeline (ADR-001)

**Feature**: `008-reorganize-pipeline-stages`  
**Date**: 2026-12-13

## 1. Inbound REST Contracts (`PipelineController`)

### 1.1 Update Pipeline Step (Updated Valid Step Values)
- **Method & Path**: `PATCH /config-and-control/pipelines/update-step`
- **Headers**: `x-user-id: <uuid>`
- **Request Body (`PipelineStepRequest`)**:
```json
{
  "id": "67a1f2b3c4d5e6f7a8b9c0d1",
  "step": "CONFIGURE_KNOWLEDGE_BASE",
  "status": "COMPLETED",
  "metrics": {
    "Restriction Level": "RESTRICTED"
  }
}
```
  - `step` now accepts `"CONFIGURE_KNOWLEDGE_BASE"` and `"configure_knowledge_base"` (case-insensitive) in addition to existing steps.
- **Response**: `202 Accepted` (`"updated"`).

### 1.2 Get Pipeline Execution Progress (Flat Structure Preserved, 17 Steps Ordered)
- **Method & Path**: `GET /config-and-control/pipelines/{id}/execution`
- **Response**: `200 OK` (`ExperimentExecutionResponse`)
  - Preserves existing flat `steps` array structure (`List<PipelineStepExecutionResponse>`).
  - Contains 17 steps in sequential order:
    - Steps 1–2 (`INIT`): `step-configuration`, `step-launched`
    - Steps 3–5 (`BIOLOGICAL_OBJECT`): `step-transcription_factor`, `step-expert_objects`, `step-search_levels`
    - Steps 6–14 (`PUBMED_INTEGRATION`): `step-combinations`, `step-search_pubmed_ids`, `step-search_pubtator`, `step-build_knowledge_base`, `step-generate_aligned_objects`, `step-update_aligned_objects`, `step-configure_knowledge_base` (`name: "Configure Knowledge Base"`, `icon: "SlidersHorizontal"`), `step-find_roles`, `step-update_biological_objects` (`name: "Verify Biological Roles"`)
    - Steps 15–17 (`INFERENCES`): `step-configure_inferences` (updated description), `step-select_closing_objects`, `step-infer_pathways`

### 1.3 Regenerate Aligned Objects (Updated Cascading Reset Behavior)
- **Method & Path**: `POST /config-and-control/pipelines/{id}/regenerate-aligned-objects`
- **Headers**: `x-user-id: <uuid>`
- **Behavior**: Resets `UPDATE_ALIGNED_OBJECTS`, `CONFIGURE_KNOWLEDGE_BASE`, `FIND_ROLES`, `UPDATE_BIOLOGICAL_OBJECTS`, `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS`, and `INFER_PATHWAYS` to `PENDING`, then triggers `POST /pubmed/generate-aligned-objects`.
- **Response**: `202 Accepted` (`"Regeneration triggered"`).

### 1.4 Resume Pending Pipelines (Updated Candidate Set)
- **Method & Path**: `POST /config-and-control/pipelines/resume`
- **Request Body (`ResumePipelineRequest`)**:
```json
{
  "microService": "PUBMED_INTEGRATION"
}
```
- **Behavior**: Now also evaluates pipelines whose active step is `FIND_ROLES` with latest status `IN_PROGRESS`, re-orchestrating from `CONFIGURE_KNOWLEDGE_BASE`.
- **Response**: `200 OK` (`PipelineResumeResponse`).

---

## 2. Outbound REST Contracts

### 2.1 PubMed Integration API — Find Roles (Migrated from Inferences API)
- **Client**: `PubmedRestClient` (`configKey = "pubmed-integration-api"`)
- **Port**: `TriggerPubmedIntegration.executeFindRoles(PipelineConfig pipelineConfig)`
- **Method & Path**: `POST /pubmed/find-roles`
- **Headers**: `x-user-id: <userId>` *(mandatory; throws `IllegalStateException` if missing/blank in session context)*
- **Request Body (`FindRolesRequest`)**:
```json
{
  "pipelineId": "67a1f2b3c4d5e6f7a8b9c0d1",
  "alignedObjects": ["TP53", "MDM2"]
}
```
  - If `pipelineConfig.getAlignedExpertObjects()` is null/empty, falls back to non-null symbols extracted from `pipelineConfig.getExpertObjects()`.

### 2.2 Inferences API — Removed Endpoint
- **Client**: `InferencesRestClient` (`configKey = "inferences-api"`)
- **Port**: `TriggerInferences`
- **Removed**: `POST /inferences/find-roles` and `TriggerInferences.executeFindRoles(PipelineConfig)`.
- **Retained**: `POST /inferences/pathways/run` and `TriggerInferences.executeInferPathways(PipelineConfig)`.
