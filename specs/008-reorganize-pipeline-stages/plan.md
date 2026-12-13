# Implementation Plan: Reorganización de Etapas y Orquestación del Pipeline (ADR-001)

**Branch**: `008-reorganize-pipeline-stages` | **Date**: 2026-12-13 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/008-reorganize-pipeline-stages/spec.md`

## Summary

Reorganizar las etapas y pasos del pipeline en `config-and-control` conforme a ADR-001: agregar `CONFIGURE_KNOWLEDGE_BASE` en `PipelineStage.PUBMED_INTEGRATION`, mover `FIND_ROLES` y `UPDATE_BIOLOGICAL_OBJECTS` desde `INFERENCES` hacia `PUBMED_INTEGRATION`, actualizar los metadatos visibles en el reporte plano de 17 pasos (`PipelineExecutionServiceImpl`), migrar el disparo asíncrono `executeFindRoles` desde `TriggerInferences`/`InferencesRestClient` hacia `TriggerPubmedIntegration`/`PubmedRestClient` (`POST /pubmed/find-roles`), implementar la nueva máquina de estados y políticas de reseteo selectivo en `PipelineStepOrchestratorImpl`, incluir `FIND_ROLES` en la reanudación automática (`ResumePipelineUseCase`), ampliar el reseteo en cascada al regenerar objetos alineados (`RegenerateAlignedObjectsUseCase`), y sincronizar pruebas unitarias, ArchUnit y documentación de casos de uso.

## Technical Context

**Language/Version**: Java 21  
**Primary Dependencies**: Quarkus, MicroProfile REST Client (`@RegisterRestClient`), Jackson (`@JsonCreator`), Lombok, Jakarta CDI/JAX-RS  
**Storage**: MongoDB via Quarkus Panache (`PanacheMongoRepositoryBase`) — sin cambios de esquema ni migración de datos históricos  
**Testing**: JUnit 5, ArchUnit (`ArchitectureLayerTest`), Governance Tests (`DocumentationGovernanceTest`) vía `./mvnw test`  
**Target Platform**: Linux server / Contenedor Quarkus (ecosistema de microservicios BioPatternsG)  
**Project Type**: Microservicio REST (Arquitectura Hexagonal)  
**Performance Goals**: Consistente con el servicio existente; sin overhead adicional en la evaluación de estados ni llamadas externas redundantes (se elimina el disparo innecesario de `FIND_ROLES` desde `CONFIGURE_INFERENCES`)  
**Constraints**: Mantener compatibilidad de estructura plana en `GET /config-and-control/pipelines/{id}/execution` (17 pasos), adherencia estricta a la Constitución (`config-and-control` v1.1.0), cero lógica de negocio en controladores y lambdas  
**Scale/Scope**: 1 microservicio (`config-and-control`), 9 archivos de código fuente principal, 7 archivos de pruebas unitarias, 4 archivos de documentación de casos de uso en inglés

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Gate Requirement | Pre-Design Status | Post-Design Status |
|-----------|------------------|-------------------|--------------------|
| **I. Strict Hexagonal Architecture & Layer Isolation** | Domain (`PipelineSteps`, `TriggerPubmedIntegration`, `TriggerInferences`) sin dependencias de infraestructura ni frameworks; naming conventions (`*UseCase`, `*Controller`, `*Adapter`) preservadas. | PASS | PASS |
| **II. Use Cases as Lightweight Orchestrators** | `ResumePipelineUseCase`, `RegenerateAlignedObjectsUseCase` y `UpdatePipelineStepUseCase` mantienen <=3 parámetros por método y delegan orquestación compleja a `PipelineStepOrchestrator` / `PipelineService`. | PASS | PASS |
| **III. Application Services Encapsulation** | Cambios de orquestación y reporte confinados a `PipelineStepOrchestratorImpl` y `PipelineExecutionServiceImpl` bajo `application.services.impl.*`, accedidos vía interfaces públicas. | PASS | PASS |
| **IV. Mandatory Synchronous Use Case Documentation** | Actualizar en inglés `.agents/use_cases/UpdatePipelineStepUseCase.md`, `GetPipelineExecutionUseCase.md`, `ResumePipelineUseCase.md` y `RegenerateAlignedObjectsUseCase.md` en el mismo change set. | PASS | PASS |
| **V. Clean Code & Zero Business Logic in Delivery & Lambdas** | Sin cambios de lógica en `PipelineController`; extraer helper privado en `PubmedIntegrationAdapter` para fallback de símbolos (lambda purity); `FindRolesRequest` ya es `record` con `toString()`. | PASS | PASS |
| **VI. ArchUnit & Quality Gates Enforcement** | `./mvnw clean compile && ./mvnw test` incluyendo `ArchitectureLayerTest` y `DocumentationGovernanceTest` deben pasar con 0 violaciones. | PASS | PASS |

## Project Structure

### Documentation (this feature)

```text
specs/008-reorganize-pipeline-stages/
├── plan.md              # This file (/speckit-plan command output)
├── research.md          # Phase 0 output (/speckit-plan command)
├── data-model.md        # Phase 1 output (/speckit-plan command)
├── quickstart.md        # Phase 1 output (/speckit-plan command)
├── contracts/
│   └── pipeline-orchestration-contracts.md
└── tasks.md             # Phase 2 output (/speckit-tasks command - NOT created by /speckit-plan)
```

### Source Code (repository root)

```text
src/
├── main/java/com/biopatternsg/
│   ├── domain/
│   │   ├── enums/
│   │   │   └── PipelineSteps.java                              # Add CONFIGURE_KNOWLEDGE_BASE; move FIND_ROLES & UPDATE_BIOLOGICAL_OBJECTS to PUBMED_INTEGRATION
│   │   └── port/out/
│   │       ├── TriggerPubmedIntegration.java                   # Add executeFindRoles(PipelineConfig)
│   │       └── TriggerInferences.java                          # Remove executeFindRoles(PipelineConfig)
│   ├── application/
│   │   ├── services/impl/
│   │   │   ├── PipelineExecutionServiceImpl.java               # Metadata for CONFIGURE_KNOWLEDGE_BASE, Verify Biological Roles, CONFIGURE_INFERENCES
│   │   │   └── PipelineStepOrchestratorImpl.java               # Updated state transitions, cascading resets, resolvePreviousStep(FIND_ROLES)
│   │   └── usecase/
│   │       ├── ResumePipelineUseCase.java                      # Add FIND_ROLES to PUBMED_STEPS
│   │       └── RegenerateAlignedObjectsUseCase.java            # Cascade reset of 7 steps to PENDING
│   └── infrastructure/
│       ├── clients/
│       │   ├── PubmedRestClient.java                           # Add POST /pubmed/find-roles
│       │   └── InferencesRestClient.java                       # Remove POST /inferences/find-roles
│       └── adapters/out/repositories/
│           ├── PubmedIntegrationAdapter.java                   # Implement executeFindRoles with session validation & fallback helper
│           └── InferencesAdapter.java                          # Remove executeFindRoles
└── test/java/
    ├── unit/
    │   ├── adapters/
    │   │   ├── InferencesAdapterTest.java                      # Remove findRoles tests; keep inferPathways tests
    │   │   └── PubmedIntegrationAdapterTest.java               # New unit tests for executeFindRoles
    │   ├── services/
    │   │   ├── PipelineExecutionServiceTest.java               # Verify 17 ordered steps & updated labels/descriptions/icons
    │   │   ├── PipelineServiceTest.java                        # Verify PipelineSteps.fromString for CONFIGURE_KNOWLEDGE_BASE
    │   │   └── PipelineStepOrchestratorTest.java               # Verify full state machine, resets, triggers, and resume
    │   └── usecase/
    │       ├── ResumePipelineUseCaseTest.java                  # Verify FIND_ROLES resumption under PUBMED_INTEGRATION
    │       └── RegenerateAlignedObjectsUseCaseTest.java        # New unit test verifying 7-step cascading reset
    └── archtest/
        ├── ArchitectureLayerTest.java                          # Mandatory hexagonal gate
        └── DocumentationGovernanceTest.java                    # Mandatory docs parity gate

.agents/use_cases/
├── UpdatePipelineStepUseCase.md                                # Sync transitions, resets, and PubMed trigger in English
├── GetPipelineExecutionUseCase.md                              # Sync 17-step execution report metadata in English
├── ResumePipelineUseCase.md                                    # Sync FIND_ROLES candidate & predecessor in English
└── RegenerateAlignedObjectsUseCase.md                          # Sync 7-step cascading reset in English
```

**Structure Decision**: Se preserva íntegramente la arquitectura hexagonal del microservicio único `config-and-control` (`domain`, `application`, `infrastructure`, `src/test/java/unit`, `src/test/java/archtest` y `.agents/use_cases/`), sin crear nuevos módulos ni capas adicionales.

## Complexity Tracking

No hay violaciones a la Constitución; no se requieren justificaciones de complejidad adicional.
