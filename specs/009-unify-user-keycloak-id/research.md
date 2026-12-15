# Technical Research: Unificación del Identificador de Usuario con Keycloak

**Feature**: `009-unify-user-keycloak-id`  
**Date**: 2026-12-15  
**Spec**: [spec.md](./spec.md)

## Research Findings & Technical Decisions

### 1. Clave Primaria Textual Personalizada (`_id`) en Quarkus MongoDB Panache

- **Decision**: Migrar `UserCollection` de `extends PanacheMongoEntity` a `extends PanacheMongoEntityBase` declarando explícitamente `@BsonId private String id;` (de `org.bson.codecs.pojo.annotations.BsonId`), y cambiar `UserRepositoryDB` de `implements PanacheMongoRepository<UserCollection>` a `implements PanacheMongoRepositoryBase<UserCollection, String>`.
- **Rationale**:
  - `PanacheMongoEntity` hereda un campo fijo `public ObjectId id`, lo que obliga a MongoDB a generar un `ObjectId` y rechaza cadenas UUID provenientes de Keycloak.
  - `PanacheMongoEntityBase` es el mecanismo oficial de Quarkus MongoDB Panache para entidades con clave primaria de tipo personalizado (`String`). Anotar `private String id` con `@BsonId` garantiza su serialización como `_id` en MongoDB y habilita además `.id(...)` directamente en el `@Builder` de Lombok.
  - `PanacheMongoRepositoryBase<UserCollection, String>` permite invocar `findById(String)` nativamente sin conversiones a `ObjectId`, eliminando `IllegalArgumentException` al recibir UUIDs de Keycloak.
  - `persistOrUpdate(UserCollection)` con `_id` no nulo ejecuta `replaceOne` con `upsert=true` sobre `_id`, asegurando que `create` y `update` operen siempre sobre el documento exacto sin duplicación.
- **Alternatives considered**:
  - *POJO plano sin herencia de `PanacheMongoEntityBase`*: funcional con `PanacheMongoRepositoryBase`, pero `PanacheMongoEntityBase` mantiene coherencia estructural con el resto de colecciones del proyecto (`NetworkCollection`, `PipelineCollection`) y sigue siendo la convención idiomática de Quarkus Panache.
  - *Mantener `ObjectId` como `_id` y agregar índice único en `identityProviderId`*: descartado porque viola el requisito central de eliminar `identityProviderId` y usar el ID de Keycloak como clave primaria.

### 2. Eliminación de `findByKeycloakId` y Respaldo por Nombre de Usuario en Verificación de Correo

- **Decision**: Eliminar `findByKeycloakId(String keycloakId)` del puerto de salida `UserRepository`, del adaptador `UserRepositoryAdapter` y del repositorio `UserRepositoryDB`. En `UserManagementUseCase.processEmailVerification(String keycloakId)`, buscar primero mediante `userRepository.findById(keycloakId)` y, si el resultado es `null`, realizar la búsqueda alternativa mediante `userRepository.find(keycloakId)` (búsqueda por `username`).
- **Rationale**:
  - Anteriormente `findByKeycloakId` existía únicamente porque la clave primaria `_id` difería de `identityProviderId`. Al unificarse ambos en `_id`, `findById(String)` ya resuelve la búsqueda por identificador de Keycloak.
  - `KeycloakEventMapper.extractEmailVerificationTargetId` puede extraer `username` cuando `event.userId()` viene vacío; trasladar el respaldo `findById` → `find(username)` a `UserManagementUseCase` preserva exactamente la resiliencia exigida por `FR-007` sin contaminar `UserRepositoryDB` con consultas heredadas sobre `identityProviderId`.
  - Ningún otro caso de uso ni adaptador en el repositorio invoca `findByKeycloakId`.
- **Alternatives considered**:
  - *Mantener `findByKeycloakId` delegando internamente a `findById` + `findUsername`*: descartado porque mantiene terminología redundante en el puerto de salida cuando `id` ya es el identificador de Keycloak.

### 3. Persistencia y Conversión de `createdAt` / `createdTimestamp` en Segundos Unix

- **Decision**:
  1. Agregar `private int createdAt;` a `UserCollection` (almacenado en segundos Unix).
  2. Descomentar y habilitar `@JsonProperty("createdTimestamp") Long createdTimestamp` (boxed `Long` para tolerar ausencia o `null`) en `UserKeycloakResponse`.
  3. En `UserMapper.keycloakToModel(UserKeycloakResponse)`, convertir `createdTimestamp` de milisegundos a segundos Unix mediante un método auxiliar estático privado `toUnixSeconds(Long millis)` (`millis != null && millis > 0 ? (int) (millis / 1000L) : 0`) manteniendo el mapper 100% puro y determinista.
  4. En `UserManagementUseCase.register`, `UserManagementUseCase.syncUsers` y defensivamente en `UserRepositoryAdapter.create`, asignar `(int) Instant.now().getEpochSecond()` cuando `userConfig.getCreatedAt() <= 0`.
  5. En `UserMapper.modelToCollection` y `UserMapper.collectionToModel`, mapear `createdAt` directamente sin depender de `ObjectId.getTimestamp()`, garantizando que `update` (que recarga el `UserConfig` existente antes de persistirlo) conserve intacto `createdAt`.
- **Rationale**:
  - Preserva la compatibilidad exacta con `UserResponse.createdTimestamp` (`int`, segundos Unix), consistente con `NetworkConfig.createdAt` y `PipelineConfig.createdAt`.
  - Usar `Long` en `UserKeycloakResponse` evita fallos de deserialización si Keycloak omite `createdTimestamp` en algún escenario o payload de pruebas.
  - Separar la conversión pura en `UserMapper` del valor por defecto del reloj (`Instant.now()`) en la capa de aplicación/adaptador evita pruebas unitarias frágiles en `UserMapperTest`.
- **Alternatives considered**:
  - *Cambiar `createdAt` a `long` (milisegundos) o `Instant`*: descartado por decisión explícita de clarificación (`Q1: A`) para no romper contratos existentes.
  - *Calcular `Instant.now()` dentro de `UserMapper`*: descartado para mantener los mappers estáticos completamente deterministas y libres de efectos temporales.

### 4. Validación Estricta del Identificador al Persistir o Actualizar y Limpieza de `UserRepositoryAdapter`

- **Decision**:
  - Validar en `UserManagementUseCase.register` que el identificador retornado por `keycloakRepository.register(userConfig)` no sea nulo ni en blanco antes de persistir en base de datos o enviar correos.
  - Validar en `UserRepositoryAdapter.create` y `UserRepositoryAdapter.update` mediante un método privado auxiliar (`requireValidId`) que `userConfig != null`, `userConfig.getId() != null` y `!userConfig.getId().isBlank()`, lanzando `IllegalArgumentException` en caso contrario (`FR-004`).
  - Validar en `UserRepositoryAdapter.findById(String id)` que si `id == null || id.isBlank()`, retorne `null` sin consultar MongoDB.
  - Eliminar la sentencia muerta `Response.ok().build();` y la importación innecesaria `jakarta.ws.rs.core.Response` en `UserRepositoryAdapter`.
  - Adoptar inyección por constructor (`@RequiredArgsConstructor` + `private final UserRepositoryDB userRepositoryDB;`) en `UserRepositoryAdapter` para facilitar pruebas unitarias limpias sin reflexión y alinear el estilo con el resto del proyecto.
- **Rationale**:
  - Garantiza que nunca se inserte un documento con `_id` nulo o autogenerado.
  - Cumple estrictamente con `FR-004`, `FR-005` y `SC-003`.
- **Alternatives considered**:
  - *Dejar la validación solo en `UserManagementUseCase`*: descartado porque una llamada directa al puerto `UserRepository.create/update` sin `id` aún podría persistir un `_id` inválido si el adaptador no valida su precondición.

### 5. Cumplimiento de Gobernanza Constitucional (Clean Code & Documentación)

- **Decision**:
  - Agregar `@ToString` a `UserConfig` (excluyendo campos sensibles si los hubiera; ninguno es secreto aquí) para cumplir con el Principio V de la Constitución.
  - Eliminar la referencia a `UserConfig::getIdentityProviderId` en `UserManagementUseCase.syncUsers` reemplazándola por `UserConfig::getId` (con filtrado de nulos/vacíos a través de helpers privados claros para mantener lambdas puras según Principio V).
  - Actualizar `.agents/use_cases/UserManagementUseCase.md` (en inglés, conforme al Principio IV) para reflejar la eliminación de `identityProviderId`, el uso del Keycloak ID como clave primaria `_id`, la persistencia de `createdAt`, y el flujo actualizado de `register`, `syncUsers`, `recoveryPassword`, `updateStatus` y `processEmailVerification`.
  - Actualizar la línea de `UserCollection` en `.agents/architecture.md` (sección 6) indicando que utiliza el ID de Keycloak como clave primaria.
- **Rationale**:
  - Asegura cumplimiento íntegro de los Principios I–VI de la Constitución y pasa `ArchitectureLayerTest` y `DocumentationGovernanceTest` sin violaciones.
- **Alternatives considered**:
  - *Posponer la actualización documental*: prohibido por el Principio IV (Mandatory Synchronous Use Case Documentation — NON-NEGOTIABLE).
