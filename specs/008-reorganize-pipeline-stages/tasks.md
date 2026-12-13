---

description: "Task list for Reorganización de Etapas y Orquestación del Pipeline (ADR-001)"
---

# Tasks: Reorganización de Etapas y Orquestación del Pipeline (ADR-001)

**Input**: Design documents from `/specs/008-reorganize-pipeline-stages/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md), [data-model.md](./data-model.md), [pipeline-orchestration-contracts.md](./contracts/pipeline-orchestration-contracts.md), [quickstart.md](./quickstart.md)

**Tests**: Unit and governance test updates are included because they are explicitly required by ADR-001 acceptance criteria (`PipelineStepOrchestratorTest`, `PipelineServiceTest`) and Constitution Principle VI (`ArchitectureLayerTest`, `DocumentationGovernanceTest`, zero test failures).

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., `US1`, `US2`, `US3`)
- Exact repository-relative file paths are included in every task description.

---

## Phase 1: Setup (Baseline Verification)

**Purpose**: Verify the existing project compiles and passes baseline tests before modifying domain enums and orchestration flows.

- [X] T001 Verify baseline compilation and test suite pass using `./mvnw test` at repository root `pom.xml`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Core domain enum reorganization that MUST be complete before any user story can be implemented or tested.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T002 Reorganize `PipelineSteps` enum in `src/main/java/com/biopatternsg/domain/enums/PipelineSteps.java`: add `CONFIGURE_KNOWLEDGE_BASE("configure_knowledge_base", PipelineStage.PUBMED_INTEGRATION)` immediately after `UPDATE_ALIGNED_OBJECTS`, move `FIND_ROLES("find_roles", PipelineStage.PUBMED_INTEGRATION)` and `UPDATE_BIOLOGICAL_OBJECTS("update_biological_objects", PipelineStage.PUBMED_INTEGRATION)` from `PipelineStage.INFERENCES` to `PipelineStage.PUBMED_INTEGRATION`, and keep `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS`, and `INFER_PATHWAYS` as the only 3 steps in `PipelineStage.INFERENCES` (17 steps total, `fromString` case-insensitive on name and value)

**Checkpoint**: Foundation ready — `PipelineSteps` defines the 17 ordered steps and updated stage assignments; user story implementation can now begin.

---

## Phase 3: User Story 1 - Separación de Configuración de Base de Conocimiento e Inferencias en el Flujo del Pipeline (Priority: P1) 🎯 MVP

**Goal**: Expose the reorganized 17-step sequential pipeline execution view (preserving the existing flat list contract) with updated names, descriptions, and icons, and ensure `CONFIGURE_KNOWLEDGE_BASE` / `configure_knowledge_base` resolves cleanly.

**Independent Test**: Query pipeline execution via `PipelineExecutionServiceImpl.buildExecutionReport` and verify the flat 17-step list has the 9 `PUBMED_INTEGRATION` steps in order (ending with `CONFIGURE_KNOWLEDGE_BASE` as `"Configure Knowledge Base"`, `FIND_ROLES`, and `UPDATE_BIOLOGICAL_OBJECTS` as `"Verify Biological Roles"`), followed by the 3 `INFERENCES` steps (`CONFIGURE_INFERENCES` with updated description, `SELECT_CLOSING_OBJECTS`, `INFER_PATHWAYS`), and verify `PipelineSteps.fromString` resolves `"CONFIGURE_KNOWLEDGE_BASE"` and `"configure_knowledge_base"`.

### Implementation for User Story 1

- [X] T003 [US1] Update step metadata in `src/main/java/com/biopatternsg/application/services/impl/PipelineExecutionServiceImpl.java`: add `CONFIGURE_KNOWLEDGE_BASE` with visible name `"Configure Knowledge Base"`, description `"Configures biological restriction level for Knowledge Base curation."`, and icon `"SlidersHorizontal"`; rename `UPDATE_BIOLOGICAL_OBJECTS` visible name to `"Verify Biological Roles"` (preserving id `"step-update_biological_objects"`); update `CONFIGURE_INFERENCES` description to `"Configures pathway search depth and Prolog rules for start, intermediate, and end causal events."`; preserve flat 17-step `ExperimentExecutionResponse` structure

### Tests for User Story 1

- [X] T004 [P] [US1] Update execution report unit tests in `src/test/java/unit/services/PipelineExecutionServiceTest.java` to assert all 17 flat steps in sequential order, `"Configure Knowledge Base"` metadata (`"SlidersHorizontal"` icon), `"Verify Biological Roles"` visible name on `step-update_biological_objects`, and updated `CONFIGURE_INFERENCES` description
- [X] T005 [P] [US1] Update unit tests in `src/test/java/unit/services/PipelineServiceTest.java` to verify `PipelineSteps.fromString("CONFIGURE_KNOWLEDGE_BASE")` and `PipelineSteps.fromString("configure_knowledge_base")` resolve to `PipelineSteps.CONFIGURE_KNOWLEDGE_BASE` and updating a pipeline step with `CONFIGURE_KNOWLEDGE_BASE` persists metrics properly

**Checkpoint**: User Story 1 is independently functional and verifiable (MVP).

---

## Phase 4: User Story 2 - Orquestación de Transiciones, Disparo de Búsqueda de Roles y Reseteo Selectivo (Priority: P1)

**Goal**: Migrate `executeFindRoles` from the Inferences outbound port/client/adapter to the PubMed Integration outbound port/client/adapter (`POST /pubmed/find-roles`), implement the ADR-001 state machine transitions and selective cascading resets in `PipelineStepOrchestratorImpl`, and apply the 7-step cascading reset in `RegenerateAlignedObjectsUseCase`.

**Independent Test**: Complete each step from `UPDATE_ALIGNED_OBJECTS` through `INFER_PATHWAYS` via `PipelineStepOrchestratorImpl.orchestrate` and verify exact `PENDING` resets, `IN_PROGRESS` transitions, `TriggerPubmedIntegration.executeFindRoles` invocation exclusively on `CONFIGURE_KNOWLEDGE_BASE`, zero `executeFindRoles` calls on `CONFIGURE_INFERENCES`, and 7-step `PENDING` reset in `RegenerateAlignedObjectsUseCase.execute`.

### Implementation for User Story 2

- [X] T006 [P] [US2] Add `void executeFindRoles(PipelineConfig pipelineConfig);` to outbound port `src/main/java/com/biopatternsg/domain/port/out/TriggerPubmedIntegration.java`
- [X] T007 [P] [US2] Remove `void executeFindRoles(PipelineConfig pipelineConfig);` from outbound port `src/main/java/com/biopatternsg/domain/port/out/TriggerInferences.java` (retaining `executeInferPathways`)
- [X] T008 [P] [US2] Add `@POST @Path("/pubmed/find-roles") void findRoles(FindRolesRequest request, @HeaderParam("x-user-id") String userId);` to REST client `src/main/java/com/biopatternsg/infrastructure/clients/PubmedRestClient.java`
- [X] T009 [P] [US2] Remove `@POST @Path("/inferences/find-roles")` `findRoles` method from REST client `src/main/java/com/biopatternsg/infrastructure/clients/InferencesRestClient.java` (retaining `runPathwayInference`)
- [X] T010 [US2] Implement `executeFindRoles(PipelineConfig pipelineConfig)` in `src/main/java/com/biopatternsg/infrastructure/adapters/out/repositories/PubmedIntegrationAdapter.java` (depends on T006, T008): validate non-blank `x-user-id` from `SessionUtil` (throwing `IllegalStateException` if missing/blank), resolve `alignedObjects` from `pipelineConfig.getAlignedExpertObjects()` with fallback via a private helper method extracting non-null `ExpertObjectConfig::getSymbol` from `pipelineConfig.getExpertObjects()`, and invoke `pubmedRestClient.findRoles(new FindRolesRequest(pipelineConfig.getId(), alignedObjects), userId)`
- [X] T011 [US2] Remove `executeFindRoles(PipelineConfig pipelineConfig)` and unused imports from `src/main/java/com/biopatternsg/infrastructure/adapters/out/repositories/InferencesAdapter.java` (depends on T007, T009)
- [X] T012 [US2] Update `orchestrate(PipelineConfig, PipelineSteps)` in `src/main/java/com/biopatternsg/application/services/impl/PipelineStepOrchestratorImpl.java` (depends on T006, T007): `UPDATE_ALIGNED_OBJECTS` → `CONFIGURE_KNOWLEDGE_BASE` `IN_PROGRESS`; `CONFIGURE_KNOWLEDGE_BASE` → reset `UPDATE_BIOLOGICAL_OBJECTS`, `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS`, `INFER_PATHWAYS` to `PENDING`, set `FIND_ROLES` `IN_PROGRESS`, call `triggerPubmedIntegration.executeFindRoles(pipelineConfig)` (setting `FIND_ROLES` `FAILED` on exception); `FIND_ROLES` → `UPDATE_BIOLOGICAL_OBJECTS` `IN_PROGRESS`; `UPDATE_BIOLOGICAL_OBJECTS` → reset `INFER_PATHWAYS` `PENDING` and set `CONFIGURE_INFERENCES` `IN_PROGRESS`; `CONFIGURE_INFERENCES` → reset `INFER_PATHWAYS` `PENDING` and set `SELECT_CLOSING_OBJECTS` `IN_PROGRESS` (without calling `executeFindRoles` or modifying KB steps); `SELECT_CLOSING_OBJECTS` and `INFER_PATHWAYS` → log completion without resets or triggers
- [X] T013 [P] [US2] Update `execute(String pipelineId)` in `src/main/java/com/biopatternsg/application/usecase/RegenerateAlignedObjectsUseCase.java` to reset `UPDATE_ALIGNED_OBJECTS`, `CONFIGURE_KNOWLEDGE_BASE`, `FIND_ROLES`, `UPDATE_BIOLOGICAL_OBJECTS`, `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS`, and `INFER_PATHWAYS` to `Status.PENDING` before calling `triggerPubmedIntegration.executeGenerateAlignedObjects(pipeline)`

### Tests for User Story 2

- [X] T014 [P] [US2] Update `src/test/java/unit/adapters/InferencesAdapterTest.java` to remove `findRoles` test cases and `FakeInferencesRestClient.findRoles`, retaining all `executeInferPathways` tests
- [X] T015 [P] [US2] Create unit tests in `src/test/java/unit/adapters/PubmedIntegrationAdapterTest.java` verifying `executeFindRoles` calls `PubmedRestClient.findRoles` with `FindRolesRequest` and `x-user-id`, falls back to `expertObjects` symbols when `alignedExpertObjects` is empty, throws `IllegalStateException` when `x-user-id` is missing/blank, and propagates client errors
- [X] T016 [US2] Update `src/test/java/unit/services/PipelineStepOrchestratorTest.java` (depends on T012) to align fakes with updated `TriggerPubmedIntegration`/`TriggerInferences` interfaces and verify all ADR-001 transitions, cascading resets, `executeFindRoles` dispatch on `CONFIGURE_KNOWLEDGE_BASE`, failure handling (`FIND_ROLES` → `FAILED`), and absence of `executeFindRoles` or KB mutations on `CONFIGURE_INFERENCES`
- [X] T017 [P] [US2] Create unit tests in `src/test/java/unit/usecase/RegenerateAlignedObjectsUseCaseTest.java` verifying that `execute(pipelineId)` resets all 7 steps (`UPDATE_ALIGNED_OBJECTS` through `INFER_PATHWAYS`) to `Status.PENDING` before invoking `triggerPubmedIntegration.executeGenerateAlignedObjects` and throws `UnprocessableEntityException` when pipeline does not exist

**Checkpoint**: User Stories 1 and 2 are both independently functional and verified.

---

## Phase 5: User Story 3 - Reanudación Automática de Pipelines Interrumpidos en Búsqueda de Roles (Priority: P2)

**Goal**: Ensure stalled pipelines in `FIND_ROLES` (`IN_PROGRESS`) are detected by automatic resumption for `PUBMED_INTEGRATION` and re-orchestrated from their predecessor step `CONFIGURE_KNOWLEDGE_BASE`.

**Independent Test**: Invoke `ResumePipelineUseCase.execute(MicroService.PUBMED_INTEGRATION)` with a pipeline stuck in `FIND_ROLES` (`IN_PROGRESS`) and verify it is included in candidate steps, resolved to predecessor `CONFIGURE_KNOWLEDGE_BASE`, and re-orchestrated to re-trigger `FIND_ROLES` in PubMed Integration.

### Implementation for User Story 3

- [X] T018 [P] [US3] Add `case FIND_ROLES -> PipelineSteps.CONFIGURE_KNOWLEDGE_BASE;` to `resolvePreviousStep(PipelineSteps)` in `src/main/java/com/biopatternsg/application/services/impl/PipelineStepOrchestratorImpl.java`
- [X] T019 [P] [US3] Add `PipelineSteps.FIND_ROLES` to `PUBMED_STEPS` in `src/main/java/com/biopatternsg/application/usecase/ResumePipelineUseCase.java`

### Tests for User Story 3

- [X] T020 [P] [US3] Add test cases in `src/test/java/unit/services/PipelineStepOrchestratorTest.java` verifying `resumePipeline` for `MicroService.PUBMED_INTEGRATION` with step `FIND_ROLES` resolves `CONFIGURE_KNOWLEDGE_BASE` and invokes `triggerPubmedIntegration.executeFindRoles`
- [X] T021 [P] [US3] Update `src/test/java/unit/usecase/ResumePipelineUseCaseTest.java` to verify `PUBMED_STEPS` includes `PipelineSteps.FIND_ROLES` and resumes pipelines stalled in `FIND_ROLES` (`IN_PROGRESS`) while ignoring `COMPLETED`/`PENDING`

**Checkpoint**: All 3 user stories are independently functional and tested.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: Mandatory synchronous English documentation updates (Constitution Principle IV) and final quality gate verification (Constitution Principle VI).

- [X] T022 [P] Update English use case documentation in `.agents/use_cases/UpdatePipelineStepUseCase.md` with the new ADR-001 state machine transitions, `CONFIGURE_KNOWLEDGE_BASE`, selective reset policies, and `TriggerPubmedIntegration.executeFindRoles` outbound call
- [X] T023 [P] Update English use case documentation in `.agents/use_cases/GetPipelineExecutionUseCase.md` to reflect the 17-step flat execution report order and updated step labels/descriptions/icons
- [X] T024 [P] Update English use case documentation in `.agents/use_cases/ResumePipelineUseCase.md` to document `FIND_ROLES` in `PUBMED_STEPS` and `resolvePreviousStep(FIND_ROLES) -> CONFIGURE_KNOWLEDGE_BASE`
- [X] T025 [P] Update English use case documentation in `.agents/use_cases/RegenerateAlignedObjectsUseCase.md` to document the 7-step cascading reset (`UPDATE_ALIGNED_OBJECTS` through `INFER_PATHWAYS`)
- [X] T026 Run full build, unit tests, `ArchitectureLayerTest`, and `DocumentationGovernanceTest` via `./mvnw clean compile && ./mvnw test` and verify all checks in `specs/008-reorganize-pipeline-stages/quickstart.md`

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 1 (Setup)**: No dependencies — can start immediately.
- **Phase 2 (Foundational)**: Depends on Phase 1 — **BLOCKS** all user stories (`PipelineSteps` enum changes).
- **Phase 3 (US1 — P1)**, **Phase 4 (US2 — P1)**, **Phase 5 (US3 — P2)**: All depend on Phase 2 completion.
  - US1 and US2 can execute in parallel after Phase 2.
  - US3 (`T018`, `T020`) modifies `PipelineStepOrchestratorImpl.java` and `PipelineStepOrchestratorTest.java`, so execute after `T012`/`T016` (or coordinate edits on those files).
- **Phase 6 (Polish & Docs)**: Depends on Phases 3–5 completion (`T022`–`T025` can run in parallel; `T026` runs last as the final verification gate).

### Parallel Opportunities

- **Within US1**: `T004` and `T005` run in parallel after `T003`.
- **Within US2**: `T006`, `T007`, `T008`, `T009`, `T013` run in parallel; then `T010`, `T011`, `T012` run in parallel; then `T014`, `T015`, `T016`, `T017` run in parallel.
- **Within US3**: `T018` and `T019` run in parallel; then `T020` and `T021` run in parallel.
- **Within Phase 6**: `T022`, `T023`, `T024`, `T025` all run in parallel before `T026`.

### Parallel Example: User Story 2

```bash
# Port & REST client updates in parallel:
Task: "T006 Add executeFindRoles to TriggerPubmedIntegration.java"
Task: "T007 Remove executeFindRoles from TriggerInferences.java"
Task: "T008 Add POST /pubmed/find-roles to PubmedRestClient.java"
Task: "T009 Remove POST /inferences/find-roles from InferencesRestClient.java"
Task: "T013 Update RegenerateAlignedObjectsUseCase.java with 7-step reset"

# Adapter & orchestrator updates in parallel:
Task: "T010 Implement executeFindRoles in PubmedIntegrationAdapter.java"
Task: "T011 Remove executeFindRoles from InferencesAdapter.java"
Task: "T012 Update state machine transitions in PipelineStepOrchestratorImpl.java"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1 (Baseline) + Phase 2 (`PipelineSteps` enum).
2. Complete Phase 3 (User Story 1: `PipelineExecutionServiceImpl` + tests).
3. **STOP and VALIDATE**: Confirm 17-step execution report and `CONFIGURE_KNOWLEDGE_BASE` step resolution work independently.

### Incremental Delivery

1. Setup + Foundational (`T001`–`T002`) → Domain enum ready.
2. User Story 1 (`T003`–`T005`) → Execution report & step metadata updated (MVP).
3. User Story 2 (`T006`–`T017`) → Orchestration state machine, `PubmedRestClient` migration, and cascading resets complete.
4. User Story 3 (`T018`–`T021`) → Automatic resumption covers `FIND_ROLES`.
5. Polish (`T022`–`T026`) → English `.agents/use_cases/` docs synchronized and full Maven + ArchUnit + DocumentationGovernanceTest gates pass.
