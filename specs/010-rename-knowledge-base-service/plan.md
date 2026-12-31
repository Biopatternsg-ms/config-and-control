# Implementation Plan: Knowledge Base Service Rename Alignment

**Branch**: `010-rename-knowledge-base-service` | **Date**: 2026-12-30 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/010-rename-knowledge-base-service/spec.md`

## Summary

Align `services/config-and-control` with the coordinated ecosystem rename of `pubmed-integration` to `knowledge-base-service`. This involves updating the MicroProfile REST client configuration and base paths (`/pubmed/*` -> `/knowledge-base/*`), renaming domain enums (`MicroService.KNOWLEDGE_BASE_SERVICE`, `PipelineStage.KNOWLEDGE_BASE_SERVICE`) while preserving persisted `PipelineSteps` values for 100% MongoDB backward compatibility, renaming the outbound port and adapter (`TriggerPubmedIntegration` -> `TriggerKnowledgeBaseService`, `PubmedIntegrationAdapter` -> `KnowledgeBaseServiceAdapter`), updating all unit tests, and synchronizing `.agents/` and `README.md` documentation.

## Technical Context

**Language/Version**: Java 21 (JDK 21)

**Primary Dependencies**: Quarkus 3.30.4 (`quarkus-rest`, `quarkus-rest-jackson`, `quarkus-rest-client-jackson`, `quarkus-arc`, `quarkus-hibernate-validator`, `quarkus-smallrye-fault-tolerance`), Lombok 1.18.36

**Storage**: MongoDB via Quarkus MongoDB Panache (`PanacheMongoRepositoryBase`) — no schema or persisted value changes required

**Testing**: JUnit 5 (`quarkus-junit5`), ArchUnit 1.4.1 (`ArchitectureLayerTest`, `DocumentationGovernanceTest`), REST Assured

**Target Platform**: Linux container / Docker (`http://knowledge-base-service:8080`)

**Project Type**: Backend microservice (Quarkus REST service following Hexagonal Architecture)

**Performance Goals**: Zero runtime overhead; identical request/response latency and retry semantics

**Constraints**: Simultaneous cross-service deployment with `knowledge-base-service` and `biopatternsg-ui`; zero breaking changes to persisted MongoDB `PipelineCollection` documents

**Scale/Scope**: ~27 files across `src/main`, `src/test`, `.agents/`, and `README.md`

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Compliance Status | Verification Notes |
|---|---|---|
| **I. Strict Hexagonal Architecture & Layer Isolation** | PASS | `TriggerKnowledgeBaseService` remains in `domain.port.out`; `KnowledgeBaseServiceAdapter` remains in `infrastructure.adapters.out.repositories` ending with `Adapter`; `KnowledgeBaseServiceRestClient` remains in `infrastructure.clients`. No cross-layer violations introduced. |
| **II. Use Cases as Lightweight Orchestrators** | PASS | `RegenerateAlignedObjectsUseCase` and `ResumePipelineUseCase` remain lightweight orchestrators with <= 3 parameters per method. |
| **III. Application Services Encapsulation** | PASS | `PipelineStepOrchestrator` interface and `PipelineStepOrchestratorImpl` (under `application.services.impl`) remain cleanly separated. |
| **IV. Mandatory Synchronous Use Case Documentation** | PASS | All affected `.agents/use_cases/*.md` files, `.agents/use_cases/README.md`, and `.agents/architecture.md` will be updated in English in the same change set; verified by `DocumentationGovernanceTest`. |
| **V. Clean Code & Zero Business Logic in Delivery & Lambdas** | PASS | No business logic added to controllers, no multi-line lambdas, no `toString()` regressions. |
| **VI. ArchUnit & Quality Gates Enforcement** | PASS | `./mvnw clean compile` and `./mvnw test` (including `ArchitectureLayerTest` and `DocumentationGovernanceTest`) must pass with 0 failures. |

**Post-Design Re-check**: All gates remain PASS after Phase 1 design. No exceptions or complexity tracking entries required.

## Project Structure

### Documentation (this feature)

```text
specs/010-rename-knowledge-base-service/
├── plan.md              # This file (/speckit-plan command output)
├── research.md          # Phase 0 output (/speckit-plan command)
├── data-model.md        # Phase 1 output (/speckit-plan command)
├── quickstart.md        # Phase 1 output (/speckit-plan command)
├── contracts/           # Phase 1 output (/speckit-plan command)
│   ├── knowledge-base-service-client.md
│   └── resume-pipeline-endpoint.md
└── tasks.md             # Phase 2 output (/speckit-tasks command - NOT created by /speckit-plan)
```

### Source Code (repository root)

```text
services/config-and-control/
├── README.md
├── .agents/
│   ├── architecture.md
│   ├── architecture-rules.md
│   └── use_cases/
│       ├── README.md
│       ├── GetPipelineExecutionUseCase.md
│       ├── RegenerateAlignedObjectsUseCase.md
│       ├── ResumePipelineUseCase.md
│       └── UpdatePipelineStepUseCase.md
├── src/main/
│   ├── resources/
│   │   └── application.properties
│   └── java/com/biopatternsg/
│       ├── domain/
│       │   ├── enums/
│       │   │   ├── MicroService.java
│       │   │   ├── PipelineStage.java
│       │   │   └── PipelineSteps.java
│       │   └── port/out/
│       │       └── TriggerKnowledgeBaseService.java      # Renamed from TriggerPubmedIntegration.java
│       ├── application/
│       │   ├── services/impl/
│       │   │   ├── PipelineExecutionServiceImpl.java
│       │   │   └── PipelineStepOrchestratorImpl.java
│       │   └── usecase/
│       │       ├── RegenerateAlignedObjectsUseCase.java
│       │       └── ResumePipelineUseCase.java
│       └── infrastructure/
│           ├── adapters/out/repositories/
│           │   └── KnowledgeBaseServiceAdapter.java      # Renamed from PubmedIntegrationAdapter.java
│           └── clients/
│               └── KnowledgeBaseServiceRestClient.java   # Renamed from PubmedRestClient.java
└── src/test/java/unit/
    ├── adapters/
    │   └── KnowledgeBaseServiceAdapterTest.java          # Renamed from PubmedIntegrationAdapterTest.java
    ├── restcontrollers/
    │   └── PipelineControllerTest.java
    ├── services/
    │   ├── PipelineExecutionServiceTest.java
    │   ├── PipelineServiceTest.java
    │   └── PipelineStepOrchestratorTest.java
    └── usecase/
        ├── RegenerateAlignedObjectsUseCaseTest.java
        └── ResumePipelineUseCaseTest.java
```

**Structure Decision**: Existing single-service Quarkus Hexagonal Architecture layout under `services/config-and-control` is preserved. Files are renamed in-place within their existing architectural packages so ArchUnit layer and naming rules remain satisfied.

## Complexity Tracking

No constitution violations; no complexity justifications required.
