# Contract: Knowledge Base Service Outbound REST Client

**Client Interface**: `com.biopatternsg.infrastructure.clients.KnowledgeBaseServiceRestClient`  
**Config Key**: `knowledge-base-service-api`  
**Base URL Property**: `knowledge-base-service-api/mp-rest/url=${KNOWLEDGE_BASE_SERVICE_URL:http://knowledge-base-service:8080}`

## Endpoints

All endpoints use HTTP `POST` and include `@HeaderParam("x-user-id") String userId`.

| Method | Path | Request DTO |
|---|---|---|
| `buildPairs` | `/knowledge-base/build-pairs` | `BuildPairsRequest` |
| `searchPubmedIds` | `/knowledge-base/search-pubmed-ids-by-pairs` | `SearchPubmedIdsRequest` |
| `searchPubtator` | `/knowledge-base/search-pubtator-by-pmids` | `SearchPubtatorRequest` |
| `generateKb` | `/knowledge-base/generate-kb` | `GenerateKbRequest` |
| `generateAlignedObjects` | `/knowledge-base/generate-aligned-objects` | `GenerateAlignedObjectsRequest` |
| `findRoles` | `/knowledge-base/find-roles` | `FindRolesRequest` |
