# Data Model: Unificación del Identificador de Usuario con Keycloak

**Feature**: `009-unify-user-keycloak-id`  
**Date**: 2026-12-15  
**Spec**: [spec.md](./spec.md)

## 1. Domain Model: `UserConfig`

**Package**: `com.biopatternsg.domain.models`  
**Annotations**: `@AllArgsConstructor`, `@Getter`, `@Setter`, `@Builder`, `@ToString`

| Field | Type | Nullable | Description & Validation Rules |
|-------|------|----------|--------------------------------|
| `id` | `String` | No (al persistir/actualizar) | Identificador único del usuario asignado por Keycloak (ej. UUID). Clave primaria unificada. Reemplaza por completo a `identityProviderId`. |
| `firstName` | `String` | Sí (en filtros) | Nombre del usuario. |
| `lastName` | `String` | Sí (en filtros) | Apellido del usuario. |
| `username` | `String` | No (en registro) | Nombre de usuario / correo electrónico del usuario. |
| `email` | `String` | Sí | Correo electrónico utilizado al registrar en Keycloak. |
| `enabled` | `Boolean` | Sí (default `false` vía `isEnabled()`) | Estado de habilitación de la cuenta (`true` cuando verificada/activa, `false` cuando pendiente o deshabilitada). |
| `createdAt` | `int` | No (primitivo, `> 0` al persistir) | Marca de tiempo de creación del usuario en **segundos Unix** (epoch seconds). |

**Removed Fields**:
- `identityProviderId` (`String`) — **ELIMINADO** (`FR-001`).

**Helper Methods**:
- `isEnabled()`: retorna `enabled != null && enabled`.

---

## 2. Persistence Entity: `UserCollection`

**Package**: `com.biopatternsg.infrastructure.mongo_db.collections`  
**Superclass**: `PanacheMongoEntityBase` (antes `PanacheMongoEntity`)  
**Collection**: `@MongoEntity(collection = "user")`  
**Annotations**: `@NoArgsConstructor`, `@AllArgsConstructor`, `@Getter`, `@Setter`, `@Builder`

| Field | BSON Field | Type | Constraints | Description |
|-------|------------|------|-------------|-------------|
| `id` | `_id` (`@BsonId`) | `String` | Primary Key, non-null, non-blank | Identificador de Keycloak asignado explícitamente por la aplicación. Nunca autogenerado por MongoDB. |
| `username` | `username` | `String` | Required on create | Correo electrónico / nombre de usuario. |
| `firstName` | `firstName` | `String` | Optional | Nombre del usuario. |
| `lastName` | `lastName` | `String` | Optional | Apellido del usuario. |
| `enabled` | `enabled` | `boolean` | Default `false` | Estado de habilitación sincronizado con Keycloak. |
| `createdAt` | `createdAt` | `int` | `> 0` on create; immutable on update | Marca de tiempo de creación en **segundos Unix** (`FR-011`). |

**Removed Fields**:
- `identityProviderId` (`String`) — **ELIMINADO** (`FR-002`).
- `id` heredado (`org.bson.types.ObjectId` de `PanacheMongoEntity`) — **REEMPLAZADO** por `@BsonId private String id`.

---

## 3. External DTOs Impacted

### `UserKeycloakResponse` (Inbound from Keycloak Admin API)

**Package**: `com.biopatternsg.infrastructure.dtos.keycloak`  
**Kind**: Java `record` (`@Builder`)

| Field | JSON Property | Type | Change |
|-------|---------------|------|--------|
| `id` | `"id"` | `String` | Mapeado a `UserConfig.id` (antes mapeado a `identityProviderId`). |
| `username` | `"username"` | `String` | Sin cambio. |
| `firstName` | `"firstName"` | `String` | Sin cambio. |
| `lastName` | `"lastName"` | `String` | Sin cambio. |
| `enabled` | `"enabled"` | `boolean` | Sin cambio. |
| `createdTimestamp` | `"createdTimestamp"` | `Long` | **Habilitado** (antes comentado). Epoch en milisegundos reportado por Keycloak; se convierte a segundos Unix (`int`) al mapear a `UserConfig.createdAt`. |
| `totp` | `"totp"` | `boolean` | Sin cambio. |
| `emailVerified` | `"emailVerified"` | `boolean` | Sin cambio. |
| `disableableCredentialTypes` | `"disableableCredentialTypes"` | `List<String>` | Sin cambio. |
| `requiredActions` | `"requiredActions"` | `List<String>` | Sin cambio. |

### `UserResponse` (Outbound REST Response)

**Package**: `com.biopatternsg.infrastructure.dtos`  
**Kind**: Java `record` (`@Builder`)

- **Sin cambios de estructura**: sigue exponiendo `id` (`String`), `username`, `firstName`, `lastName`, `enabled` y `createdTimestamp` (`int`, segundos Unix).
- **Cambio semántico**: `id` ahora corresponde directamente al identificador de Keycloak (`_id` de `UserCollection`), y `createdTimestamp` proviene del campo explícito `UserCollection.createdAt`.

---

## 4. Field Mapping Matrix (`UserMapper`)

| Flow | Source Field | Target Field | Transformation |
|------|--------------|--------------|----------------|
| `modelToCollection` | `UserConfig.id` | `UserCollection.id` (`_id`) | Copia directa (`String`), sin `ObjectId`. |
| `modelToCollection` | `UserConfig.createdAt` | `UserCollection.createdAt` | Copia directa (`int`, segundos Unix). |
| `collectionToModel` | `UserCollection.id` | `UserConfig.id` | Copia directa (`String`). |
| `collectionToModel` | `UserCollection.createdAt` | `UserConfig.createdAt` | Copia directa (`int`, segundos Unix), sin `ObjectId.getTimestamp()`. |
| `keycloakToModel` | `UserKeycloakResponse.id()` | `UserConfig.id` | Copia directa (`String`). |
| `keycloakToModel` | `UserKeycloakResponse.createdTimestamp()` | `UserConfig.createdAt` | `(millis != null && millis > 0) ? (int) (millis / 1000L) : 0`. |
| `modelToResponse` | `UserConfig.id` | `UserResponse.id()` | Copia directa (`String`, identificador de Keycloak). |
| `modelToResponse` | `UserConfig.createdAt` | `UserResponse.createdTimestamp` | Copia directa (`int`, segundos Unix). |

---

## 5. Lifecycle & Validation Invariants

1. **Keycloak-First Identity (`register`)**:
   - `KeycloakRepository.register(userConfig)` debe retornar un `userId` no nulo ni en blanco antes de persistir.
   - `userConfig.setId(userId)` asigna la clave primaria; si `userConfig.getCreatedAt() <= 0`, se asigna `(int) Instant.now().getEpochSecond()`.
   - `UserRepository.create(userConfig)` guarda el documento con `_id = userId`.
2. **Strict Primary Key Enforcement (`create` & `update`)**:
   - Si `userConfig == null` o `userConfig.getId() == null || userConfig.getId().isBlank()`, `UserRepositoryAdapter` lanza `IllegalArgumentException`.
3. **Immutable `createdAt` on Updates (`updateStatus`, `processEmailVerification`)**:
   - Las actualizaciones cargan primero el `UserConfig` existente desde MongoDB (que incluye su `id` y su `createdAt`), modifican únicamente `enabled` y persisten de nuevo con `update(user)`, preservando `_id` y `createdAt`.
4. **Idempotent Insert-Only Sync (`syncUsers`)**:
   - Compara el conjunto de `UserConfig::getId` locales contra cada `keycloakUser.getId()`.
   - Omite todos los usuarios ya presentes localmente sin sobrescribirlos y crea únicamente los ausentes asignando `createdAt` en segundos Unix (desde Keycloak o `Instant.now().getEpochSecond()` si faltara).
5. **No Legacy Migration**:
   - No existen campos ni consultas para `identityProviderId` ni conversiones desde `ObjectId` en `UserCollection`, `UserRepositoryDB`, `UserRepositoryAdapter` o `UserMapper` (`FR-012`).
