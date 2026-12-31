# Feature Specification: Knowledge Base Service Rename Alignment

**Feature Branch**: `010-rename-knowledge-base-service`

**Created**: 2026-12-30

**Status**: Draft

**Input**: User description: "/speckit-specify basado en /home/yacson/Proyectos/biopatternsg-ms/SDD/config-and-control/rename-pubmed-to-knowledge-base-service"

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Seamless Knowledge Base Workflow Orchestration (Priority: P1)

As a researcher running a biological pipeline, I want the control plane to communicate with the newly renamed Knowledge Base Service seamlessly so that my literature mining, knowledge base generation, and aligned-object workflows execute without interruption.

**Why this priority**: Pipeline orchestration is the core operational responsibility of the control plane. If the control plane continues targeting the retired service identity or routes, all automated knowledge-base workflow stages will fail.

**Independent Test**: Trigger any knowledge-base workflow step (such as initiating pair building, literature search, knowledge base generation, or aligned-object regeneration) and verify that the control plane routes requests to the renamed Knowledge Base Service and records normal step progression.

**Acceptance Scenarios**:

1. **Given** a pipeline has completed its biological-object search stage and transitions to knowledge-base processing, **When** the control plane triggers downstream knowledge-base tasks, **Then** all requests are routed to the Knowledge Base Service identity and endpoints without errors.
2. **Given** a researcher requests regeneration of aligned expert objects on an existing pipeline, **When** the control plane resets the alignment step and triggers regeneration, **Then** the request is delivered to the Knowledge Base Service and the pipeline continues its workflow normally.

---

### User Story 2 - Autonomous Startup Resumption for Knowledge Base Pipelines (Priority: P1)

As a platform operator, I want the Knowledge Base Service to be able to request autonomous resumption of interrupted in-progress pipelines using its new service identifier so that system recovery after restarts or deployments works reliably.

**Why this priority**: Coordinated cross-service deployment requires the renamed Knowledge Base Service to identify itself under its new name when requesting pipeline recovery at startup; otherwise interrupted workflows remain stuck indefinitely.

**Independent Test**: Submit a pipeline resumption request identifying the Knowledge Base Service by its new identifier while in-progress pipelines exist in knowledge-base stages, and verify that all eligible pipelines are identified and resumed.

**Acceptance Scenarios**:

1. **Given** one or more pipelines are in progress within knowledge-base processing stages, **When** a resumption request is received for the Knowledge Base Service identifier, **Then** the control plane identifies all eligible in-progress pipelines and resumes each one.
2. **Given** a pipeline is in progress in a non-knowledge-base stage, **When** a resumption request is received for the Knowledge Base Service identifier, **Then** that pipeline is not mistakenly resumed by this request.

---

### User Story 3 - Backward-Compatible Pipeline History & Ecosystem Consistency (Priority: P2)

As a researcher or platform maintainer, I want existing persisted pipelines to remain 100% readable and compatible after the service rename, and all service documentation and stage labels to consistently reflect the Knowledge Base Service name.

**Why this priority**: Existing experiments in production must continue working without data migration downtime, and accurate documentation ensures operators and future contributors configure and maintain the renamed service correctly.

**Independent Test**: Query an existing pipeline created prior to the rename and verify its execution progress, step statuses, and stage groupings are reported accurately under the Knowledge Base Service stage, while verifying environment configuration and documentation reflect the new service name.

**Acceptance Scenarios**:

1. **Given** an existing pipeline created before the rename has recorded steps for literature search or knowledge base construction, **When** its execution progress is queried after deployment, **Then** all historical steps remain intact and are grouped under the Knowledge Base Service stage.
2. **Given** a platform operator configures or inspects the control plane, **When** they review environment configuration and service documentation, **Then** all references, configuration keys, and use case descriptions consistently use the Knowledge Base Service name.

---

### Edge Cases

- What happens when a resumption request is sent using the retired service identifier after the coordinated deployment? The system rejects unrecognized service identifiers per standard input validation so stale callers are immediately surfaced.
- What happens if an existing pipeline in storage contains historical step identifiers such as literature search or annotation steps? Those individual step identifiers remain unchanged so historical data requires no migration and continues to map to the renamed stage.
- What happens if the Knowledge Base Service is temporarily unreachable during a step trigger? The control plane marks the affected step as failed and preserves pipeline state for subsequent recovery.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST route all outbound knowledge-base orchestration and alignment-regeneration requests to the renamed Knowledge Base Service address and route namespace, configurable via an updated service location setting with a sensible default matching the new service name.
- **FR-002**: System MUST recognize the new Knowledge Base Service identifier (`KNOWLEDGE_BASE_SERVICE`) across service identification and pipeline stage classification, replacing the retired `PUBMED_INTEGRATION` identifier.
- **FR-003**: System MUST map all existing knowledge-base pipeline steps (pair building, literature ID search, annotation search, knowledge base construction, aligned object generation/update, inference configuration, role discovery, and biological object updates) to the renamed Knowledge Base Service stage while preserving individual step identifiers for full backward compatibility with existing stored pipelines.
- **FR-004**: System MUST support autonomous startup pipeline resumption requests targeting the new Knowledge Base Service identifier and accurately select all in-progress pipelines belonging to its workflow stages.
- **FR-005**: System MUST maintain synchronized architectural, operational, and use-case documentation reflecting the Knowledge Base Service name, configuration settings, and workflows.

### Key Entities *(include if feature involves data)*

- **Microservice Identifier**: Represents a participating external service in the ecosystem capable of requesting autonomous pipeline resumption; updated to identify the Knowledge Base Service under its new name.
- **Pipeline Stage**: Logical grouping of workflow steps owned by a given service; updated to reflect the Knowledge Base Service stage while remaining derived dynamically from stored pipeline steps.
- **Pipeline Step**: Individual execution milestone within a biological experiment; retains its existing persisted identifiers so historical pipelines remain compatible without data migration.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of outbound knowledge-base workflow triggers and alignment-regeneration requests target the Knowledge Base Service identity and endpoints with zero references to the retired service address or route prefix.
- **SC-002**: 100% of interrupted in-progress pipelines in knowledge-base stages are detected and resumed when the Knowledge Base Service initiates a startup resumption request.
- **SC-003**: 100% of existing pre-rename pipelines load and report execution progress accurately with zero data migration errors or lost step history.
- **SC-004**: 100% of automated architecture, documentation governance, and unit verification checks pass with zero failures after the rename.

## Assumptions

- This change is deployed simultaneously with the corresponding renames in the Knowledge Base Service itself and the user interface so all three services agree on the new service identity, routes, and configuration keys.
- Individual pipeline step names related to PubMed and PubTator literature mining remain unchanged because they describe domain-specific scientific steps rather than the microservice name.
- No database schema changes, data backfills, or identity-provider configuration changes are required because stage and service groupings are derived from preserved step values.
