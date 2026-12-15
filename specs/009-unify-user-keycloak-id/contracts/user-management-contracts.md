# Interface Contracts: Unificación del Identificador de Usuario con Keycloak

**Feature**: `009-unify-user-keycloak-id`  
**Date**: 2026-12-15  
**Spec**: [spec.md](./spec.md)

## 1. REST Endpoints (External HTTP Contracts)

Las rutas HTTP existentes no cambian, pero el significado del parámetro/campo `id` se unifica al identificador de Keycloak (UUID / cadena textual) en lugar del antiguo `ObjectId` de MongoDB.

### 1.1 `POST /config-and-control/admin/users` — Registrar usuario
- **Request Body** (`UserRequest`): `{ "username": string, "firstName": string, "lastName": string }`
- **Response**: `201 Created`
- **Behavior**:
  1. Registra usuario en Keycloak y obtiene `userId` (Keycloak ID).
  2. Asigna `userConfig.id = userId` y `userConfig.createdAt = nowEpochSeconds`.
  3. Persiste `UserCollection` con `_id = userId` y `createdAt`.
  4. Envía correo `VERIFY_EMAIL` a Keycloak con `userId`.

### 1.2 `GET /config-and-control/admin/users` — Listar usuarios
- **Query Params** (`UserFiltersRequest`): `username`, `firstName`, `lastName`, `enabled`, `page`, `size`
- **Response**: `200 OK` (`ReportFormat<UserResponse>`)
  ```json
  {
    "count": 1,
    "list": [
      {
        "id": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
        "username": "researcher@biopatternsg.org",
        "firstName": "Ada",
        "lastName": "Lovelace",
        "enabled": true,
        "createdTimestamp": 1734290000
      }
    ]
  }
  ```
- **Contract Guarantee**: `id` es el identificador de Keycloak y `createdTimestamp` es entero en segundos Unix.

### 1.3 `PUT /config-and-control/admin/user/{id}/status` — Actualizar estado
- **Path Param**: `id` — Identificador de Keycloak del usuario (cadena textual, ej. UUID).
- **Request Body** (`UpdateUserStatusRequest`): `{ "enabled": boolean }`
- **Response**:
  - `200 OK` con `UserResponse` actualizado (`id` y `createdTimestamp` preservados, `enabled` actualizado).
  - `422 Unprocessable Entity` si no existe un usuario con `_id = id` (`"The user doesn't exist"`).

### 1.4 `GET /config-and-control/admin/sync-users` — Sincronizar usuarios desde Keycloak
- **Response**: `200 OK` / `204 No Content` (void)
- **Behavior**: Crea localmente en MongoDB únicamente los usuarios presentes en Keycloak cuyo `id` no existe aún en la colección `user`, asignando `_id = keycloakUser.id` y `createdAt` en segundos Unix (convertido desde `createdTimestamp` de Keycloak en ms o instante actual si ausente). No modifica ni sobrescribe usuarios ya existentes.

### 1.5 `POST /config-and-control/users/recovery-password` — Recuperación de contraseña
- **Request Body** (`RecoveryPasswordRequest`): `{ "username": string }`
- **Response**: `200 OK` / `204 No Content` (void)
- **Behavior**: Busca al usuario por `username`; si existe, solicita a Keycloak `UPDATE_PASSWORD` usando `user.getId()`. Si no existe, retorna silenciosamente sin error.

### 1.6 `POST /config-and-control/users/keycloak-events` — Webhook de eventos Keycloak
- **Request Body** (`KeycloakEventNotification`): `{ "type": string, "userId": string, "details": object }`
- **Response**: `200 OK`
- **Behavior**: Al recibir `VERIFY_EMAIL` (o `CUSTOM_REQUIRED_ACTION` con `custom_required_action = VERIFY_EMAIL`), extrae el identificador objetivo (`userId` o respaldo `details.username`), busca el usuario por clave primaria `findById(targetId)` y con respaldo `find(targetId)` por `username`; si existe, actualiza `enabled = true` preservando `_id` y `createdAt`.

---

## 2. Internal Hexagonal Ports

### 2.1 Inbound Port: `com.biopatternsg.domain.port.in.UserManagement`
*Sin cambios de firma*:
- `void register(UserConfig request)`
- `void recoveryPassword(String email)`
- `UserConfig updateStatus(String id, boolean enabled)` — `id` ahora representa el identificador de Keycloak.
- `void syncUsers()`
- `ReportFormat<UserConfig> listUsers(UserConfig filters, int page, int size)`
- `void processEmailVerification(String keycloakId)`

### 2.2 Outbound Port: `com.biopatternsg.domain.port.out.repositories.UserRepository`
*Cambio en contrato interno*:
- `void create(UserConfig userConfig)` — Requiere `userConfig.getId()` no nulo/no vacío; persiste con `_id = userConfig.getId()`.
- `void update(UserConfig userConfig)` — Requiere `userConfig.getId()` no nulo/no vacío; actualiza el registro existente con `_id = userConfig.getId()`.
- `UserConfig find(String username)` — Sin cambio.
- `UserConfig findById(String id)` — Busca directamente por `_id` (`String`, Keycloak ID). Retorna `null` si `id` es nulo/vacío o no existe.
- ~~`UserConfig findByKeycloakId(String keycloakId)`~~ — **ELIMINADO** (reemplazado por `findById(String)` + respaldo `find(String)` en `UserManagementUseCase`).
- `ReportFormat<UserConfig> list(UserConfig userFilters, int page, int size)` — Sin cambio.

### 2.3 Persistence Repository: `com.biopatternsg.infrastructure.mongo_db.repositories.UserRepositoryDB`
- Implementa `PanacheMongoRepositoryBase<UserCollection, String>` (en lugar de `PanacheMongoRepository<UserCollection>`).
- Elimina `findByKeycloakId(String keycloakId)`.
- Conserva `findUsername(String username)` y `findByFilters(UserConfig filters, int page, int size)`.
- Hereda nativamente `findById(String id)` y `persistOrUpdate(UserCollection)` operando sobre `_id` tipo `String`.
