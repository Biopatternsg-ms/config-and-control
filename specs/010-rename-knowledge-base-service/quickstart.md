# Quickstart Validation Guide: Knowledge Base Service Rename Alignment

**Feature**: `010-rename-knowledge-base-service`

## Prerequisites

- JDK 21 (`JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64`)
- Maven wrapper (`./mvnw`) in `services/config-and-control`

## Validation Steps

### 1. Verify Zero Stale References
Check that no active references to `pubmed-integration`, `PUBMED_INTEGRATION`, `PubmedRestClient`, `PubmedIntegrationAdapter`, or `TriggerPubmedIntegration` remain in `src/`, `.agents/`, or `README.md` (excluding preserved `PipelineSteps.SEARCH_PUBMED_IDS` / `SEARCH_PUBTATOR` constants and `SearchPubmedIdsRequest`):

```bash
cd /home/yacson/Proyectos/biopatternsg-ms/services/config-and-control
grep -rnE "pubmed-integration|PUBMED_INTEGRATION|PubmedRestClient|PubmedIntegrationAdapter|TriggerPubmedIntegration" src/ .agents/ README.md
```
**Expected outcome**: Zero matches (exit code `1`).

### 2. Compile the Service
```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw clean compile
```
**Expected outcome**: `BUILD SUCCESS` with 0 compilation errors.

### 3. Run Architecture & Documentation Governance Tests
```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw test -Dtest=ArchitectureLayerTest,DocumentationGovernanceTest
```
**Expected outcome**: All ArchUnit layer/naming rules and documentation synchronization checks pass with 0 failures.

### 4. Run Full Unit Test Suite
```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw test
```
**Expected outcome**: `BUILD SUCCESS` with 0 failures and 0 errors across all unit tests (including `KnowledgeBaseServiceAdapterTest`, `PipelineStepOrchestratorTest`, `RegenerateAlignedObjectsUseCaseTest`, `ResumePipelineUseCaseTest`, `PipelineControllerTest`, `PipelineServiceTest`, and `PipelineExecutionServiceTest`).
