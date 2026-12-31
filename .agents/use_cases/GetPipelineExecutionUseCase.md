# Use Case: `GetPipelineExecutionUseCase`

- **Class:** `com.biopatternsg.application.usecase.GetPipelineExecutionUseCase`
- **Inbound Port:** `com.biopatternsg.domain.port.in.GetPipelineExecution`
- **Outbound Port:** `com.biopatternsg.domain.port.out.repositories.PipelineRepository`
- **Injected Application Services:** `com.biopatternsg.application.services.PipelineExecutionService`
- **Invoking Controller:** `com.biopatternsg.infrastructure.adapters.in.restcontrollers.PipelineController`

---

## 1. Purpose
Acts as a **lightweight orchestrator** (Constitution Principle II) that coordinates querying the execution progress of an experiment/pipeline. It validates pipeline existence through the persistence repository and delegates metric aggregation, timeline calculation, step durations, and UI icon/description mapping to `PipelineExecutionService`.

---

## 2. Execution Flow

1. Retrieves the `PipelineConfig` entity via `PipelineRepository.findById(pipelineId)`.
2. If not found, throws `UnprocessableEntityException("The pipeline don't exists")`.
3. Delegates construction of the metric and timeline execution report to `PipelineExecutionService.buildExecutionReport(pipelineConfig)`, which iterates the 17 ordered steps of `PipelineSteps.values()` (preserving the flat step list structure: 9 steps under `KNOWLEDGE_BASE_SERVICE` ending in `CONFIGURE_KNOWLEDGE_BASE` `"Configure Knowledge Base"` with icon `"SlidersHorizontal"`, `FIND_ROLES`, and `UPDATE_BIOLOGICAL_OBJECTS` displayed as `"Verify Biological Roles"`, followed by 3 steps under `INFERENCES`: `CONFIGURE_INFERENCES`, `SELECT_CLOSING_OBJECTS`, `INFER_PATHWAYS`).
4. Returns the consolidated `ExperimentExecutionResponse` built by the service.

---

## 3. Sequence Diagram (Mermaid)

```mermaid
sequenceDiagram
    autonumber
    actor Frontend as Frontend UI / Monitor
    participant Controller as PipelineController
    participant UseCase as GetPipelineExecutionUseCase
    participant Repo as PipelineRepository
    participant Service as PipelineExecutionService

    Frontend->>Controller: GET /config-and-control/pipelines/{id}/execution
    Controller->>UseCase: execute(pipelineId)
    UseCase->>Repo: findById(pipelineId)
    alt Pipeline not found
        Repo-->>UseCase: null
        UseCase-->>Controller: throw UnprocessableEntityException
        Controller-->>Frontend: 422 Unprocessable Entity
    else Pipeline found
        Repo-->>UseCase: PipelineConfig (with statuses and configuration)
        UseCase->>Service: buildExecutionReport(pipelineConfig)
        Service->>Service: iterate PipelineSteps.values()
        Service->>Service: calculate step durations & phase metrics
        Service->>Service: resolve Lucide icons & descriptive labels
        Service-->>UseCase: ExperimentExecutionResponse
        UseCase-->>Controller: ExperimentExecutionResponse
        Controller-->>Frontend: 200 OK (Consolidated Execution State)
    end
```

---

## 4. Error Cases

- **Non-existent Pipeline:** Throws `UnprocessableEntityException` with message `"The pipeline don't exists"` if the repository returns `null`.
