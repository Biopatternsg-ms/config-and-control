# Quickstart Validation Guide: Reorganización de Etapas y Orquestación del Pipeline (ADR-001)

**Feature**: `008-reorganize-pipeline-stages`  
**References**: [spec.md](./spec.md) | [data-model.md](./data-model.md) | [pipeline-orchestration-contracts.md](./contracts/pipeline-orchestration-contracts.md)

## Prerequisites

- Java 21 installed (`java -version`)
- Maven wrapper executable (`./mvnw`)
- Repository root: `/home/yacson/Proyectos/biopatternsg-ms/services/config-and-control`

## 1. Compile & Run Full Verification Suite

```bash
./mvnw clean compile && ./mvnw test
```

**Expected outcome**:
- Compilation succeeds with 0 errors.
- All unit tests pass, including:
  - `PipelineStepOrchestratorTest` (all new transitions, cascading resets, `CONFIGURE_KNOWLEDGE_BASE` → `TriggerPubmedIntegration.executeFindRoles`, `CONFIGURE_INFERENCES` without `executeFindRoles`, and `resolvePreviousStep(FIND_ROLES)`).
  - `PipelineExecutionServiceTest` (17 flat steps in new order, `"Configure Knowledge Base"`, `"Verify Biological Roles"`, updated `CONFIGURE_INFERENCES` description).
  - `PubmedIntegrationAdapterTest` (`executeFindRoles` calls `PubmedRestClient.findRoles` with `x-user-id` and `alignedObjects` fallback).
  - `InferencesAdapterTest` (retains `executeInferPathways` tests only).
  - `ResumePipelineUseCaseTest` (`PUBMED_INTEGRATION` resumes pipelines in `FIND_ROLES` `IN_PROGRESS`).
  - `RegenerateAlignedObjectsUseCaseTest` (resets all 7 steps from `UPDATE_ALIGNED_OBJECTS` through `INFER_PATHWAYS` to `PENDING`).
  - `PipelineServiceTest` (`PipelineSteps.fromString("CONFIGURE_KNOWLEDGE_BASE")` and `"configure_knowledge_base"`).

## 2. Architecture & Documentation Governance Gates

```bash
./mvnw test -Dtest=ArchitectureLayerTest,DocumentationGovernanceTest
```

**Expected outcome**:
- `ArchitectureLayerTest`: 0 hexagonal layer violations, naming conventions intact.
- `DocumentationGovernanceTest`: 100% parity between `*UseCase.java` and English markdown files under `.agents/use_cases/`.

## 3. Targeted Verification Checklist

1. Verify `PipelineSteps.values()` has length `17`, with `PUBMED_INTEGRATION` owning 9 steps (`COMBINATIONS` .. `UPDATE_BIOLOGICAL_OBJECTS`) and `INFERENCES` owning 3 steps (`CONFIGURE_INFERENCES` .. `INFER_PATHWAYS`).
2. Verify `TriggerInferences` and `InferencesRestClient` contain zero references to `findRoles` / `executeFindRoles`.
3. Verify `.agents/use_cases/` docs (`UpdatePipelineStepUseCase.md`, `GetPipelineExecutionUseCase.md`, `ResumePipelineUseCase.md`, `RegenerateAlignedObjectsUseCase.md`) reflect the updated flows in English.
