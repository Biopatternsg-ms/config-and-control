# Research: Knowledge Base Service Rename Alignment

**Feature**: `010-rename-knowledge-base-service`  
**Date**: 2026-12-30

## Decisions & Rationale

### 1. REST Client Configuration Key & Environment Variable
- **Decision**: Replace `pubmed-integration-api/mp-rest/url=${PUBMED_INTEGRATION_API:http://pubmed-integration:8080}` in `src/main/resources/application.properties` with `knowledge-base-service-api/mp-rest/url=${KNOWLEDGE_BASE_SERVICE_URL:http://knowledge-base-service:8080}`, and update `@RegisterRestClient(configKey = "knowledge-base-service-api")` on `KnowledgeBaseServiceRestClient`.
- **Rationale**: Matches the ecosystem-wide service rename (`knowledge-base-service`) and Docker Compose service hostname (`http://knowledge-base-service:8080`), while providing a clear `*_URL` environment variable consistent with `INFERENCES_URL`.
- **Alternatives Considered**: Keeping `PUBMED_INTEGRATION_API` as an alias was rejected because this is a coordinated cross-service rename deployed simultaneously across `config-and-control`, `knowledge-base-service`, and `biopatternsg-ui` (per `REQ-CC-RENAME-01`).

### 2. Outbound REST Endpoint Paths
- **Decision**: Rename `PubmedRestClient` to `KnowledgeBaseServiceRestClient` and update all 6 `@Path` annotations from `/pubmed/...` to `/knowledge-base/...`.
- **Rationale**: Aligns with the renamed REST base path exposed by `knowledge-base-service` (`REQ-KBS-RENAME-01`).
- **Alternatives Considered**: None; exact path alignment is required for HTTP communication.

### 3. Domain Enum Renaming & MongoDB Backward Compatibility
- **Decision**: Rename `MicroService.PUBMED_INTEGRATION` -> `MicroService.KNOWLEDGE_BASE_SERVICE` and `PipelineStage.PUBMED_INTEGRATION` -> `PipelineStage.KNOWLEDGE_BASE_SERVICE`. Keep `PipelineSteps` enum constant names (`COMBINATIONS`, `SEARCH_PUBMED_IDS`, `SEARCH_PUBTATOR`, `BUILD_KNOWLEDGE_BASE`, `GENERATE_ALIGNED_OBJECTS`, `UPDATE_ALIGNED_OBJECTS`, `CONFIGURE_KNOWLEDGE_BASE`, `FIND_ROLES`, `UPDATE_BIOLOGICAL_OBJECTS`) unchanged, updating only their `PipelineStage` constructor argument to `PipelineStage.KNOWLEDGE_BASE_SERVICE`.
- **Rationale**: Verified in `PipelineCollection` and `PipelineMapper` that neither `MicroService` nor `PipelineStage` is persisted in MongoDB; `PipelineStage` is derived dynamically from `PipelineSteps.getStage()`. Keeping `PipelineSteps` constants unchanged guarantees 100% compatibility with existing MongoDB documents without migration.
- **Alternatives Considered**: Renaming `SEARCH_PUBMED_IDS` / `SEARCH_PUBTATOR` was explicitly ruled out because they represent PubMed/PubTator scientific steps and are persisted in MongoDB.

### 4. Outbound Port & Adapter Naming
- **Decision**: Rename `TriggerPubmedIntegration` -> `TriggerKnowledgeBaseService` (`domain.port.out`) and `PubmedIntegrationAdapter` -> `KnowledgeBaseServiceAdapter` (`infrastructure.adapters.out.repositories`). Update `SearchPubmedIdsRequest`? Keep `SearchPubmedIdsRequest` unchanged as it represents the PubMed IDs search DTO.
- **Rationale**: Preserves the `*Adapter` suffix required by `ArchitectureLayerTest.adaptersNamingConventionTest` and clearly reflects the target microservice in domain and infrastructure layers.

### 5. Documentation & Governance Alignment
- **Decision**: Update `README.md`, `.agents/architecture.md`, `.agents/architecture-rules.md`, `.agents/use_cases/README.md`, and the 4 affected use case markdown files in English.
- **Rationale**: Required by Constitution Principle IV and verified automatically by `DocumentationGovernanceTest`.
