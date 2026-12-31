# Data Model: Knowledge Base Service Rename Alignment

**Feature**: `010-rename-knowledge-base-service`  
**Date**: 2026-12-30

## 1. Domain Enums

### `MicroService` (`com.biopatternsg.domain.enums.MicroService`)
Identifies external microservices eligible to invoke `POST /config-and-control/pipelines/resume`.

| Previous Value | New Value | Notes |
|---|---|---|
| `SEARCH_BIOLOGICAL_OBJECTS` | `SEARCH_BIOLOGICAL_OBJECTS` | Unchanged |
| `PUBMED_INTEGRATION` | `KNOWLEDGE_BASE_SERVICE` | Renamed to match `knowledge-base-service` |

### `PipelineStage` (`com.biopatternsg.domain.enums.PipelineStage`)
Logical stage grouping derived from `PipelineSteps`.

| Previous Value | New Value | Notes |
|---|---|---|
| `INIT` | `INIT` | Unchanged |
| `BIOLOGICAL_OBJECT` | `BIOLOGICAL_OBJECT` | Unchanged |
| `PUBMED_INTEGRATION` | `KNOWLEDGE_BASE_SERVICE` | Renamed stage |
| `INFERENCES` | `INFERENCES` | Unchanged |

### `PipelineSteps` (`com.biopatternsg.domain.enums.PipelineSteps`)
Persisted step identifiers remain **unchanged** for MongoDB backward compatibility. The following 9 steps are mapped to `PipelineStage.KNOWLEDGE_BASE_SERVICE`:

- `COMBINATIONS("combinations", PipelineStage.KNOWLEDGE_BASE_SERVICE)`
- `SEARCH_PUBMED_IDS("search_pubmed_ids", PipelineStage.KNOWLEDGE_BASE_SERVICE)`
- `SEARCH_PUBTATOR("search_pubtator", PipelineStage.KNOWLEDGE_BASE_SERVICE)`
- `BUILD_KNOWLEDGE_BASE("build_knowledge_base", PipelineStage.KNOWLEDGE_BASE_SERVICE)`
- `GENERATE_ALIGNED_OBJECTS("generate_aligned_objects", PipelineStage.KNOWLEDGE_BASE_SERVICE)`
- `UPDATE_ALIGNED_OBJECTS("update_aligned_objects", PipelineStage.KNOWLEDGE_BASE_SERVICE)`
- `CONFIGURE_KNOWLEDGE_BASE("configure_knowledge_base", PipelineStage.KNOWLEDGE_BASE_SERVICE)`
- `FIND_ROLES("find_roles", PipelineStage.KNOWLEDGE_BASE_SERVICE)`
- `UPDATE_BIOLOGICAL_OBJECTS("update_biological_objects", PipelineStage.KNOWLEDGE_BASE_SERVICE)`

## 2. Persistence Impact

- **MongoDB `PipelineCollection`**: Zero schema changes. Existing documents store `PipelineSteps` values (e.g., `COMBINATIONS`, `SEARCH_PUBMED_IDS`, `BUILD_KNOWLEDGE_BASE`), which remain untouched.
