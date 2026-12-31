# Contract: Pipeline Resumption Inbound Endpoint

**Endpoint**: `POST /config-and-control/pipelines/resume`  
**Controller**: `PipelineController.resume(ResumePipelineRequest)`

## Request Payload

```json
{
  "microService": "KNOWLEDGE_BASE_SERVICE"
}
```

- Accepted `microService` enum values: `SEARCH_BIOLOGICAL_OBJECTS`, `KNOWLEDGE_BASE_SERVICE`.
- Sending the retired `PUBMED_INTEGRATION` value results in JSON deserialization / validation error (`400 Bad Request`).

## Response Payload (`200 OK`)

```json
{
  "microService": "KNOWLEDGE_BASE_SERVICE",
  "totalFound": 2,
  "resumedCount": 2,
  "failedCount": 0,
  "resumedPipelineIds": ["..."],
  "failedPipelineIds": [],
  "errors": {}
}
```
