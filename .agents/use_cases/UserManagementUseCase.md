# Use Case: `UserManagementUseCase`

- **Class:** `com.biopatternsg.application.usecase.UserManagementUseCase`
- **Inbound Port:** `com.biopatternsg.domain.port.in.UserManagement`
- **Outbound Ports:**
  - `com.biopatternsg.domain.port.out.repositories.UserRepository`
  - `com.biopatternsg.domain.port.out.repositories.KeycloakRepository`
- **Invoking Controllers:**
  - `com.biopatternsg.infrastructure.adapters.in.restcontrollers.UserController`
  - `com.biopatternsg.infrastructure.adapters.in.restcontrollers.AdminController`

---

## 1. Purpose
Orchestrates the complete user lifecycle across the platform, maintaining synchronization between the external identity provider (**Keycloak**) and the local database (**MongoDB**). Both `UserConfig` and `UserCollection` use the **Keycloak user ID** directly as the unified primary key (`_id` in MongoDB, `id` in domain and response contracts) without any secondary `identityProviderId` field, and store an explicit Unix-second `createdAt` timestamp. Covers user registration, email verification, password recovery, paginated listing, account activation/deactivation, and idempotent insert-only bulk user synchronization.

---

## 2. Core Operations

1. **`register(UserConfig userConfig)`:**
   - Registers the user in Keycloak via `KeycloakRepository.register(userConfig)` and obtains the generated Keycloak `userId`.
   - Validates that `userId` is non-null and non-blank (throws `IllegalArgumentException` otherwise without persisting or sending emails).
   - Assigns `userConfig.setId(userId)`, ensures `createdAt` is populated in Unix seconds (defaulting to current epoch seconds if `<= 0`), and persists the profile in MongoDB (`UserRepository.create`) using `userId` as `_id`.
   - Triggers the initial verification email via Keycloak (`VERIFY_EMAIL`) using `userId`.
2. **`processEmailVerification(String keycloakId)`:**
   - Webhook callback handler invoked when a user verifies their email in Keycloak.
   - Looks up the local user by primary key (`UserRepository.findById(keycloakId)`), falling back to username lookup (`UserRepository.find(keycloakId)`) when the event carries a username instead of a user ID.
   - If found, sets `enabled = true` and updates MongoDB (`UserRepository.update`) while preserving the Keycloak `_id` and original `createdAt`; otherwise logs a warning and exits safely.
3. **`recoveryPassword(String email)`:**
   - Looks up the user by email/username in MongoDB (`UserRepository.find(email)`). If found, requests Keycloak to send an `UPDATE_PASSWORD` action email using `user.getId()`.
4. **`updateStatus(String id, boolean enabled)`:**
   - Looks up the user by unified Keycloak primary key (`UserRepository.findById(id)`). Throws `UnprocessableEntityException("The user doesn't exist")` if not found.
   - Updates `enabled` in both Keycloak (`KeycloakRepository.updateEnabled(user.getId(), enabled)`) and MongoDB (`UserRepository.update(user)`), preserving `_id` and `createdAt`.
5. **`syncUsers()`:**
   - Idempotent insert-only reconciliation task: fetches users from Keycloak (mapping each user's Keycloak `id` directly to `UserConfig.id` and converting Keycloak `createdTimestamp` milliseconds to Unix seconds), compares against existing local `UserConfig::getId` values, skips existing users without overwriting them, and persists only missing users in MongoDB with their Keycloak ID as `_id` (defaulting `createdAt` to current Unix seconds if absent).
6. **`listUsers(UserConfig filters, int page, int size)`:**
   - Paginated filtered query delegated to `UserRepository.list(filters, page, size)`, exposing the unified Keycloak `id` and `createdAt` (`createdTimestamp` in REST responses).

---

## 3. Sequence Diagram: User Registration (Mermaid)

```mermaid
sequenceDiagram
    autonumber
    actor Admin as Admin / Client
    participant Controller as AdminController
    participant UseCase as UserManagementUseCase
    participant KeycloakRepo as KeycloakRepository
    participant Keycloak as Keycloak Server
    participant UserRepo as UserRepository (MongoDB)

    Admin->>Controller: POST /config-and-control/admin/users (UserRequest)
    Controller->>UseCase: register(userConfig)
    UseCase->>KeycloakRepo: register(userConfig)
    KeycloakRepo->>Keycloak: POST /admin/realms/{realm}/users
    Keycloak-->>KeycloakRepo: 201 Created (Location: .../users/{userId})
    KeycloakRepo-->>UseCase: userId (Keycloak ID)
    UseCase->>UseCase: validate userId, set id & createdAt (Unix s)
    UseCase->>UserRepo: create(userConfig with _id = userId)
    UserRepo-->>UseCase: void
    UseCase->>KeycloakRepo: sendEmail(userId, ["VERIFY_EMAIL"])
    KeycloakRepo->>Keycloak: PUT /execute-actions-email
    Keycloak-->>KeycloakRepo: 204 No Content
    UseCase-->>Controller: void
    Controller-->>Admin: 201 Created
```

---

## 4. Error Cases

- **Invalid or Blank Keycloak ID:** Throws `IllegalArgumentException` if Keycloak returns a `null`/blank user ID during registration, or if `UserRepository.create`/`update` is invoked with a `null`/blank `id`.
- **User Not Found on Status Update:** Throws `UnprocessableEntityException("The user doesn't exist")` when `updateStatus` is called with an unknown Keycloak user ID.
- **Keycloak Communication Error:** Throws `KeycloakServiceException` if Keycloak rejects registration, role assignment, status update, or email dispatch.
