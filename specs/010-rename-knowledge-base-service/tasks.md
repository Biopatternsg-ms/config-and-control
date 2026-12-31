---

description: "Actionable, dependency-ordered task list for Knowledge Base Service Rename Alignment"
---

# Tasks: Knowledge Base Service Rename Alignment

**Input**: Design documents from `specs/010-rename-knowledge-base-service/`

**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/`, `quickstart.md`

**Organization**: Tasks are grouped by phase and user story (US1, US2, US3) so each story can be implemented and verified independently.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Maps task to a specific user story (`[US1]`, `[US2]`, `[US3]`)
- All paths are relative to `services/config-and-control/`

---

## Phase 1: Setup (Shared Configuration)

**Purpose**: Update the MicroProfile REST client endpoint configuration for `knowledge-base-service`

- [X] T001 Replace `pubmed-integration-api/mp-rest/url=${PUBMED_INTEGRATION_API:http://pubmed-integration:8080}` with `knowledge-base-service-api/mp-rest/url=${KNOWLEDGE_BASE_SERVICE_URL:http://knowledge-base-service:8080}` in `src/main/resources/application.properties`

---

## Phase 2: Foundational (Domain Enums & Outbound Port)

**Purpose**: Update core domain enums and outbound port contracts that block all user stories

**⚠️ CRITICAL**: No user story work can begin until this phase is complete

- [X] T002 [P] Rename `PUBMED_INTEGRATION` to `KNOWLEDGE_BASE_SERVICE` in `src/main/java/com/biopatternsg/domain/enums/MicroService.java`
- [X] T003 [P] Rename `PUBMED_INTEGRATION` to `KNOWLEDGE_BASE_SERVICE` in `src/main/java/com/biopatternsg/domain/enums/PipelineStage.java`
- [X] T004 Update the 9 knowledge-base steps (`COMBINATIONS`, `SEARCH_PUBMED_IDS`, `SEARCH_PUBTATOR`, `BUILD_KNOWLEDGE_BASE`, `GENERATE_ALIGNED_OBJECTS`, `UPDATE_ALIGNED_OBJECTS`, `CONFIGURE_KNOWLEDGE_BASE`, `FIND_ROLES`, `UPDATE_BIOLOGICAL_OBJECTS`) to reference `PipelineStage.KNOWLEDGE_BASE_SERVICE` while preserving all step enum constant names and string values in `src/main/java/com/biopatternsg/domain/enums/PipelineSteps.java` (depends on T003)
- [X] T005 [P] Rename outbound port `TriggerPubmedIntegration.java` to `TriggerKnowledgeBaseService.java` in `src/main/java/com/biopatternsg/domain/port/out/TriggerKnowledgeBaseService.java` and remove `src/main/java/com/biopatternsg/domain/port/out/TriggerPubmedIntegration.java`

**Checkpoint**: Foundation ready — domain enums and outbound port contract updated; user story implementation can proceed.

---

## Phase 3: User Story 1 - Seamless Knowledge Base Workflow Orchestration (Priority: P1) 🎯 MVP

**Goal**: Route all outbound knowledge-base orchestration and aligned-object regeneration calls to `knowledge-base-service` under `/knowledge-base/*`.

**Independent Test**: Run `KnowledgeBaseServiceAdapterTest`, `PipelineStepOrchestratorTest`, and `RegenerateAlignedObjectsUseCaseTest` to verify all 6 outbound endpoints, adapter error handling, orchestration transitions, and aligned-object regeneration use `TriggerKnowledgeBaseService` and `KnowledgeBaseServiceRestClient`.

### Implementation for User Story 1

- [X] T006 [US1] Rename `PubmedRestClient.java` to `KnowledgeBaseServiceRestClient.java` in `src/main/java/com/biopatternsg/infrastructure/clients/KnowledgeBaseServiceRestClient.java`, set `@RegisterRestClient(configKey = "knowledge-base-service-api")`, update all 6 `@Path` annotations from `/pubmed/...` to `/knowledge-base/...` (`/knowledge-base/build-pairs`, `/knowledge-base/search-pubmed-ids-by-pairs`, `/knowledge-base/search-pubtator-by-pmids`, `/knowledge-base/generate-kb`, `/knowledge-base/generate-aligned-objects`, `/knowledge-base/find-roles`), and remove `src/main/java/com/biopatternsg/infrastructure/clients/PubmedRestClient.java`
- [X] T007 [US1] Rename `PubmedIntegrationAdapter.java` to `KnowledgeBaseServiceAdapter.java` in `src/main/java/com/biopatternsg/infrastructure/adapters/out/repositories/KnowledgeBaseServiceAdapter.java`, implement `TriggerKnowledgeBaseService`, inject `@RestClient KnowledgeBaseServiceRestClient`, update log messages to reference Knowledge Base Service API, and remove `src/main/java/com/biopatternsg/infrastructure/adapters/out/repositories/PubmedIntegrationAdapter.java` (depends on T005, T006)
- [X] T008 [P] [US1] Update `PipelineStepOrchestratorImpl` to inject `TriggerKnowledgeBaseService` instead of `TriggerPubmedIntegration` and update log messages in `src/main/java/com/biopatternsg/application/services/impl/PipelineStepOrchestratorImpl.java` (depends on T005)
- [X] T009 [P] [US1] Update `RegenerateAlignedObjectsUseCase` to inject `TriggerKnowledgeBaseService` instead of `TriggerPubmedIntegration` in `src/main/java/com/biopatternsg/application/usecase/RegenerateAlignedObjectsUseCase.java` (depends on T005)

### Unit Tests for User Story 1

- [X] T010 [P] [US1] Rename `PubmedIntegrationAdapterTest.java` to `KnowledgeBaseServiceAdapterTest.java` in `src/test/java/unit/adapters/KnowledgeBaseServiceAdapterTest.java`, update assertions to test `KnowledgeBaseServiceAdapter` and `KnowledgeBaseServiceRestClient`, and remove `src/test/java/unit/adapters/PubmedIntegrationAdapterTest.java` (depends on T007)
- [X] T011 [P] [US1] Update `PipelineStepOrchestratorTest` to use `TriggerKnowledgeBaseService` and `MicroService.KNOWLEDGE_BASE_SERVICE` in `src/test/java/unit/services/PipelineStepOrchestratorTest.java` (depends on T008)
- [X] T012 [P] [US1] Update `RegenerateAlignedObjectsUseCaseTest` to use `TriggerKnowledgeBaseService` in `src/test/java/unit/usecase/RegenerateAlignedObjectsUseCaseTest.java` (depends on T009)

**Checkpoint**: User Story 1 (MVP) is complete and independently verifiable via unit tests.

---

## Phase 4: User Story 2 - Autonomous Startup Resumption for Knowledge Base Pipelines (Priority: P1)

**Goal**: Enable `knowledge-base-service` to request autonomous pipeline resumption using `MicroService.KNOWLEDGE_BASE_SERVICE`.

**Independent Test**: Run `ResumePipelineUseCaseTest` and `PipelineControllerTest` with `MicroService.KNOWLEDGE_BASE_SERVICE` and verify all eligible in-progress knowledge-base pipelines are discovered and resumed while non-matching pipelines are excluded.

### Implementation for User Story 2

- [X] T013 [US2] Update `ResumePipelineUseCase` to reference `MicroService.KNOWLEDGE_BASE_SERVICE` and align internal step list/method names in `src/main/java/com/biopatternsg/application/usecase/ResumePipelineUseCase.java` (depends on T002)

### Unit Tests for User Story 2

- [X] T014 [P] [US2] Update `ResumePipelineUseCaseTest` to use `MicroService.KNOWLEDGE_BASE_SERVICE` in `src/test/java/unit/usecase/ResumePipelineUseCaseTest.java` (depends on T013)
- [X] T015 [P] [US2] Update `PipelineControllerTest` to use `MicroService.KNOWLEDGE_BASE_SERVICE` in `src/test/java/unit/restcontrollers/PipelineControllerTest.java` (depends on T002)

**Checkpoint**: User Stories 1 and 2 are both complete and independently testable.

---

## Phase 5: User Story 3 - Backward-Compatible Pipeline History & Ecosystem Consistency (Priority: P2)

**Goal**: Verify pre-rename persisted pipelines map cleanly to `PipelineStage.KNOWLEDGE_BASE_SERVICE` and synchronize all project and `.agents/` documentation in English.

**Independent Test**: Run `PipelineExecutionServiceTest`, `PipelineServiceTest`, and `DocumentationGovernanceTest` to confirm backward-compatible execution reporting and 100% synchronized documentation.

### Verification & Unit Tests for User Story 3

- [X] T016 [P] [US3] Review `src/main/java/com/biopatternsg/application/services/impl/PipelineExecutionServiceImpl.java` for any remaining `PUBMED_INTEGRATION` or `pubmed-integration` references (preserving PubMed/PubTator step display labels) and update `src/test/java/unit/services/PipelineExecutionServiceTest.java` to assert `PipelineStage.KNOWLEDGE_BASE_SERVICE`
- [X] T017 [P] [US3] Update `src/test/java/unit/services/PipelineServiceTest.java` to assert `PipelineStage.KNOWLEDGE_BASE_SERVICE` where applicable

### Documentation Synchronization for User Story 3

- [X] T018 [P] [US3] Update `README.md` to document `KNOWLEDGE_BASE_SERVICE_URL` (`http://knowledge-base-service:8080`) and replace `pubmed-integration` references with `knowledge-base-service`
- [X] T019 [P] [US3] Update `.agents/architecture.md` and `.agents/architecture-rules.md` to replace `pubmed-integration`, `pubmed-integration-api`, and `PubmedIntegrationAdapter` with `knowledge-base-service`, `knowledge-base-service-api`, and `KnowledgeBaseServiceAdapter`
- [X] T020 [P] [US3] Update `.agents/use_cases/README.md`, `.agents/use_cases/GetPipelineExecutionUseCase.md`, `.agents/use_cases/RegenerateAlignedObjectsUseCase.md`, `.agents/use_cases/ResumePipelineUseCase.md`, and `.agents/use_cases/UpdatePipelineStepUseCase.md` in English to reference `knowledge-base-service`, `KNOWLEDGE_BASE_SERVICE`, `TriggerKnowledgeBaseService`, and `/knowledge-base/*`

**Checkpoint**: All user stories and documentation governance updates are complete.

---

## Phase 6: Polish & Verification

**Purpose**: Final cross-cutting validation against `quickstart.md`, ArchUnit, and the full test suite

- [X] T021 Run stale reference check (`grep -rnE "pubmed-integration|PUBMED_INTEGRATION|PubmedRestClient|PubmedIntegrationAdapter|TriggerPubmedIntegration" src/ .agents/ README.md`) and verify zero matches
- [X] T022 Run `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw clean compile` and `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw test` (including `ArchitectureLayerTest` and `DocumentationGovernanceTest`) and verify `BUILD SUCCESS` with 0 failures and 0 errors

---

## Dependencies & Execution Order

### Phase Dependencies
- **Phase 1 (Setup)** and **Phase 2 (Foundational)**: T001, T002, T003, T005 can run in parallel; T004 depends on T003.
- **Phase 3 (US1)**, **Phase 4 (US2)**, **Phase 5 (US3)**: Can proceed once Phase 2 is complete.
- **Phase 6 (Polish & Verification)**: Runs after all user story tasks complete.

### Parallel Opportunities
- Foundational: T001, T002, T003, T005 in parallel.
- US1: T008 and T009 in parallel; T010, T011, T012 in parallel after their implementation tasks.
- US2: T014 and T015 in parallel.
- US3: T016, T017, T018, T019, T020 all in parallel.

### Implementation Strategy
- **MVP First**: Complete Phases 1–3 (US1) for outbound orchestration to `knowledge-base-service`, then Phase 4 (US2) for autonomous startup resumption, then Phase 5 (US3) for backward-compatibility tests and documentation sync, finishing with Phase 6 full verification.
