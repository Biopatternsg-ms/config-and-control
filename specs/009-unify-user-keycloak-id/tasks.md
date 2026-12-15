---

description: "Task list for Unificación del Identificador de Usuario con Keycloak"
---

# Tasks: Unificación del Identificador de Usuario con Keycloak

**Input**: Design documents from `/specs/009-unify-user-keycloak-id/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md), [data-model.md](./data-model.md), [user-management-contracts.md](./contracts/user-management-contracts.md), [quickstart.md](./quickstart.md)

**Tests**: Unit and architectural governance tests are included because existing tests reference `identityProviderId`, `ObjectId`, and `findByKeycloakId` (`UserMapperTest`, `UserManagementUseCaseTest`), and Constitution Principle VI requires zero test failures across unit tests, `ArchitectureLayerTest`, and `DocumentationGovernanceTest`.

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: Which user story this task belongs to (`US1`, `US2`, `US3`)
- Exact repository-relative file paths are included in every task description.

---

## Phase 1: Setup (Baseline Verification)

**Purpose**: Verify the existing project compiles and passes baseline tests before modifying user models, persistence entities, and workflows.

- [X] T001 Verify baseline compilation and test suite pass using `./mvnw test` (or `.\mvnw.cmd test` on Windows) at repository root `pom.xml`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Core domain model, MongoDB entity, repository port/implementation, Keycloak DTO, and static mapper updates that MUST be complete before any user story can compile or be verified.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T002 [P] Update domain model `src/main/java/com/biopatternsg/domain/models/UserConfig.java`: remove `identityProviderId`, add `@ToString` (Constitution Principle V), and keep `id` (`String`, non-null/non-blank when persisted/updated, Keycloak ID), `firstName`, `lastName`, `username`, `email`, `enabled` (`Boolean`), `createdAt` (`int`, Unix seconds, `> 0` when persisted), and `isEnabled()`
- [X] T003 [P] Update persistence entity `src/main/java/com/biopatternsg/infrastructure/mongo_db/collections/UserCollection.java`: extend `PanacheMongoEntityBase` instead of `PanacheMongoEntity`, remove `identityProviderId`, declare `@BsonId private String id` (Primary Key `_id`, non-null, non-blank Keycloak ID, never auto-generated), and add `private int createdAt` (Unix seconds, `> 0` on create, immutable on update)
- [X] T004 [P] Update outbound repository port `src/main/java/com/biopatternsg/domain/port/out/repositories/UserRepository.java`: remove `UserConfig findByKeycloakId(String keycloakId);` while preserving `create`, `update`, `find(String username)`, `findById(String id)`, and `list(UserConfig userFilters, int page, int size)`
- [X] T005 [P] Update Keycloak DTO `src/main/java/com/biopatternsg/infrastructure/dtos/keycloak/UserKeycloakResponse.java`: enable `@JsonProperty("createdTimestamp") Long createdTimestamp` (boxed `Long`, epoch milliseconds from Keycloak Admin API, nullable if absent)
- [X] T006 Update MongoDB repository `src/main/java/com/biopatternsg/infrastructure/mongo_db/repositories/UserRepositoryDB.java` (depends on T003): implement `PanacheMongoRepositoryBase<UserCollection, String>` instead of `PanacheMongoRepository<UserCollection>` and remove `findByKeycloakId(String keycloakId)` (preserving `findUsername` and `findByFilters`)
- [X] T007 Update static mapper `src/main/java/com/biopatternsg/infrastructure/adapters/mappers/UserMapper.java` (depends on T002, T003, T005): remove `org.bson.types.ObjectId` and all `identityProviderId` mappings; map `id` (`String`) and `createdAt` (`int`, Unix seconds) directly in `modelToCollection` and `collectionToModel`; map `userKeycloakResponse.id()` to `UserConfig.id` and convert `userKeycloakResponse.createdTimestamp()` from milliseconds to Unix seconds via a pure private helper `toUnixSeconds(Long millis)` (`millis != null && millis > 0 ? (int) (millis / 1000L) : 0`) in `keycloakToModel`

**Checkpoint**: Foundation ready — `UserConfig`, `UserCollection`, `UserRepository`, `UserRepositoryDB`, `UserKeycloakResponse`, and `UserMapper` operate exclusively on Keycloak `String` IDs and Unix-second `createdAt` with zero `identityProviderId` references.

---

## Phase 3: User Story 1 - Registro y Persistencia de Usuarios con Identificador Único de Keycloak (Priority: P1) 🎯 MVP

**Goal**: Persist newly registered users using the Keycloak-assigned ID directly as the database primary key (`_id`) along with an explicit Unix-second `createdAt`, expose both in user listings, and reject any persistence/update attempt with a null or blank ID.

**Independent Test**: Register a new user with Keycloak returning a UUID, verify `UserConfig.id` and persisted `UserCollection.id` (`_id`) equal that exact UUID, `createdAt > 0` (Unix seconds), `VERIFY_EMAIL` is triggered with the same UUID, `UserResponse` exposes that UUID as `id` and `createdTimestamp`, and calling `UserRepositoryAdapter.create` or `update` with a `null`/blank `id` throws `IllegalArgumentException` without writing to MongoDB.

### Implementation for User Story 1

- [X] T008 [US1] Update persistence adapter `src/main/java/com/biopatternsg/infrastructure/adapters/out/repositories/UserRepositoryAdapter.java`: use constructor injection (`@RequiredArgsConstructor`, `private final UserRepositoryDB userRepositoryDB;`), remove `findByKeycloakId`, `org.bson.types.ObjectId`, and dead `Response.ok().build()`; add private `requireValidId(UserConfig userConfig)` throwing `IllegalArgumentException` when `userConfig == null` or `userConfig.getId()` is `null`/blank in both `create` and `update`; in `create`, default `createdAt` to `(int) Instant.now().getEpochSecond()` when `<= 0` before mapping and calling `userRepositoryDB.persistOrUpdate(userCollection)`; in `update`, map directly preserving `id` and `createdAt` and call `userRepositoryDB.persistOrUpdate(userCollection)`; in `findById(String id)`, return `null` if `id == null || id.isBlank()`, otherwise call `userRepositoryDB.findById(id)`
- [X] T009 [US1] Update `register(UserConfig userConfig)` in `src/main/java/com/biopatternsg/application/usecase/UserManagementUseCase.java` (depends on T008): validate that `userId` returned by `keycloakRepository.register(userConfig)` is non-null and non-blank (throwing `IllegalArgumentException` otherwise without persisting or emailing), set `userConfig.setId(userId)` instead of `setIdentityProviderId`, set `userConfig.setCreatedAt((int) Instant.now().getEpochSecond())` when `userConfig.getCreatedAt() <= 0`, call `userRepository.create(userConfig)`, and call `keycloakRepository.sendEmail(userId, List.of("VERIFY_EMAIL"))`

### Tests for User Story 1

- [X] T010 [P] [US1] Update mapper unit tests in `src/test/java/unit/mappers/UserMapperTest.java` (depends on T007) to remove `ObjectId` and `identityProviderId` assertions and verify `collectionToModel`, `modelToCollection`, `modelToResponse`, `toDomainReport`, and `keycloakToModel` (including `createdTimestamp` ms → s Unix conversion and `null`/zero handling)
- [X] T011 [P] [US1] Create adapter unit tests in `src/test/java/unit/adapters/UserRepositoryAdapterTest.java` (depends on T008) verifying `create` persists with exact Keycloak `String` `_id` and defaults `createdAt <= 0` to Unix seconds, `update` persists preserving `_id` and `createdAt`, both reject `null`/blank `id` with `IllegalArgumentException` without calling `UserRepositoryDB`, and `findById` accepts UUID strings directly while returning `null` for `null`/blank inputs
- [X] T012 [P] [US1] Update registration unit tests in `src/test/java/unit/usecase/UserManagementUseCaseTest.java` (depends on T009) to remove `findByKeycloakId` from `FakeUserRepository` and verify `register` sets `userConfig.getId()` to the Keycloak UUID, sets `createdAt > 0`, persists via `UserRepository.create`, sends `VERIFY_EMAIL` with the Keycloak UUID, and throws `IllegalArgumentException` without persisting when Keycloak returns a blank/null ID

**Checkpoint**: User Story 1 is independently functional and verifiable (MVP).

---

## Phase 4: User Story 2 - Actualización de Estado y Verificación de Correo por Clave Primaria Unificada (Priority: P1)

**Goal**: Perform status updates (`updateStatus`) and Keycloak email verification callbacks (`processEmailVerification`) directly against the unified Keycloak primary key (`id`), preserving `_id` and `createdAt` without duplicating documents, while keeping username fallback for email verification events.

**Independent Test**: On an existing user stored with Keycloak UUID `_id` and known `createdAt`: (a) invoke `updateStatus(uuid, false/true)` and verify Keycloak and DB update using that UUID while preserving `_id` and `createdAt`, plus `UnprocessableEntityException` for unknown UUIDs; (b) invoke `processEmailVerification(uuid)` and `processEmailVerification(username)` and verify both resolve the user, set `enabled = true`, and update preserving `_id` and `createdAt`, while unknown identifiers log and exit safely.

### Implementation for User Story 2

- [X] T013 [US2] Update `updateStatus(String id, boolean enabled)` and `processEmailVerification(String keycloakId)` in `src/main/java/com/biopatternsg/application/usecase/UserManagementUseCase.java`: in `updateStatus`, call `keycloakRepository.updateEnabled(user.getId(), enabled)` and `userRepository.update(user)` preserving `id` and `createdAt` (throwing `UnprocessableEntityException("The user doesn't exist")` when `user == null`); in `processEmailVerification`, look up via `userRepository.findById(keycloakId)` and fall back to `userRepository.find(keycloakId)` (username) when `null`, then set `user.setEnabled(true)` and call `userRepository.update(user)` preserving `id` and `createdAt` (or log warning without error if not found)

### Tests for User Story 2

- [X] T014 [US2] Add unit tests in `src/test/java/unit/usecase/UserManagementUseCaseTest.java` (depends on T013) covering `updateStatus` success (updates Keycloak and DB preserving `id` and `createdAt`), `updateStatus` unknown ID (throws `UnprocessableEntityException` with no side effects), `processEmailVerification` resolved by Keycloak `id`, `processEmailVerification` resolved by `username` fallback, and `processEmailVerification` with unknown identifier (safe no-op)

**Checkpoint**: User Stories 1 and 2 are both independently functional and verified.

---

## Phase 5: User Story 3 - Sincronización Masiva desde Keycloak y Recuperación de Contraseña (Priority: P2)

**Goal**: Ensure bulk user synchronization (`syncUsers`) compares unified `id` values to create only missing Keycloak users with Keycloak `_id` and Unix-second `createdAt` (skipping existing local users without overwriting or duplicating), and ensure `recoveryPassword` triggers `UPDATE_PASSWORD` in Keycloak using `user.getId()`.

**Independent Test**: Run `syncUsers()` with a mix of new and existing Keycloak users and verify only missing users are created with their Keycloak `id` and Unix-second `createdAt`, existing users are untouched, and a second consecutive `syncUsers()` call creates 0 records; invoke `recoveryPassword` for an existing email and verify `sendEmail(user.getId(), ["UPDATE_PASSWORD"])`, and for an unknown email verify no Keycloak call is made.

### Implementation for User Story 3

- [X] T015 [US3] Update `syncUsers()` and `recoveryPassword(String email)` in `src/main/java/com/biopatternsg/application/usecase/UserManagementUseCase.java`: in `syncUsers`, build existing local ID set using `UserConfig::getId` (filtering non-null/non-blank), skip every Keycloak user whose `id` is already present locally (insert-only, no overwrite), skip blank Keycloak IDs, default `createdAt` to `(int) Instant.now().getEpochSecond()` when `<= 0`, and call `userRepository.create(keycloakUser)`; in `recoveryPassword`, invoke `keycloakRepository.sendEmail(user.getId(), List.of("UPDATE_PASSWORD"))` when `user != null`

### Tests for User Story 3

- [X] T016 [US3] Add unit tests in `src/test/java/unit/usecase/UserManagementUseCaseTest.java` (depends on T015) covering `syncUsers` (inserts only missing users with Keycloak `id` and Unix-second `createdAt`, defaults missing `createdAt` to current epoch seconds, preserves existing users untouched, produces 0 duplicates on repeated execution) and `recoveryPassword` (sends `UPDATE_PASSWORD` using `user.getId()` for existing user; no Keycloak invocation for unknown email)

**Checkpoint**: All 3 user stories are independently functional and verified.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: Mandatory synchronous documentation updates (Constitution Principle IV) and final build, cleanliness, and architecture gate verification (Constitution Principle VI).

- [X] T017 [P] Update English use case documentation in `.agents/use_cases/UserManagementUseCase.md` (Constitution Principle IV): remove all references to `identityProviderId` and `findByKeycloakId`, document unified Keycloak ID primary key (`_id`), explicit Unix-second `createdAt` persistence/preservation, `findById` → `find(username)` fallback in `processEmailVerification`, insert-only `syncUsers`, and update the Mermaid registration sequence diagram
- [X] T018 [P] Update architecture documentation in `.agents/architecture.md` (Section 6) to document that `UserCollection` stores local user profiles using the Keycloak user ID as its primary key (`_id`)
- [X] T019 Run static cleanliness check (confirm 0 occurrences of `identityProviderId` or `findByKeycloakId` under `src/`), full compilation, unit tests, `ArchitectureLayerTest`, and `DocumentationGovernanceTest` via `./mvnw clean compile && ./mvnw test` and validate all checks in `specs/009-unify-user-keycloak-id/quickstart.md`

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — starts immediately (`T001`).
- **Foundational (Phase 2)**: Depends on Setup (`T001`) — BLOCKS all user stories (`T002`–`T007`).
- **User Story 1 (Phase 3 - P1)**: Depends on Foundational (`T002`–`T007`) — delivers MVP (`T008`–`T012`).
- **User Story 2 (Phase 4 - P1)**: Depends on Foundational (`T002`–`T007`) and `T008` (adapter `update`/`findById`); edits `UserManagementUseCase.java` and `UserManagementUseCaseTest.java` sequentially after `T009`/`T012` (`T013`–`T014`).
- **User Story 3 (Phase 5 - P2)**: Depends on Foundational (`T002`–`T007`) and `T008`; edits `UserManagementUseCase.java` and `UserManagementUseCaseTest.java` sequentially after `T013`/`T014` (`T015`–`T016`).
- **Polish (Phase 6)**: Depends on Phases 3–5 (`T017`–`T019`).

### Parallel Opportunities

- **Phase 2 (Foundational)**: `T002`, `T003`, `T004`, and `T005` operate on 4 distinct files and can run in parallel; `T006` and `T007` can then run in parallel once their respective inputs finish.
- **Phase 3 (US1 Tests)**: `T010`, `T011`, and `T012` operate on 3 distinct test files (`UserMapperTest`, `UserRepositoryAdapterTest`, `UserManagementUseCaseTest`) and can run in parallel once `T007`–`T009` finish.
- **Phase 6 (Polish Docs)**: `T017` (`.agents/use_cases/UserManagementUseCase.md`) and `T018` (`.agents/architecture.md`) can run in parallel before final verification `T019`.

### Parallel Example: Phase 2 Foundational

```bash
# Run independent model, entity, port, and DTO updates in parallel:
Task: "T002 [P] Update UserConfig in src/main/java/com/biopatternsg/domain/models/UserConfig.java"
Task: "T003 [P] Update UserCollection in src/main/java/com/biopatternsg/infrastructure/mongo_db/collections/UserCollection.java"
Task: "T004 [P] Update UserRepository in src/main/java/com/biopatternsg/domain/port/out/repositories/UserRepository.java"
Task: "T005 [P] Update UserKeycloakResponse in src/main/java/com/biopatternsg/infrastructure/dtos/keycloak/UserKeycloakResponse.java"
```

### Parallel Example: User Story 1 Tests

```bash
# Run US1 unit test files in parallel after T008 & T009:
Task: "T010 [P] [US1] Update UserMapperTest in src/test/java/unit/mappers/UserMapperTest.java"
Task: "T011 [P] [US1] Create UserRepositoryAdapterTest in src/test/java/unit/adapters/UserRepositoryAdapterTest.java"
Task: "T012 [P] [US1] Update UserManagementUseCaseTest in src/test/java/unit/usecase/UserManagementUseCaseTest.java"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1: Baseline verification (`T001`).
2. Complete Phase 2: Foundational model, MongoDB entity, repository port/DB, Keycloak DTO, and mapper updates (`T002`–`T007`).
3. Complete Phase 3: User Story 1 (`T008`–`T012`).
4. **STOP and VALIDATE**: Run `./mvnw test -Dtest=UserMapperTest,UserRepositoryAdapterTest,UserManagementUseCaseTest` to confirm MVP registration and primary key persistence work independently.

### Incremental Delivery

1. Setup + Foundational (`T001`–`T007`) → Unified `String` primary key foundation ready.
2. Add User Story 1 (`T008`–`T012`) → Registration, listing, and primary-key guard verified (MVP).
3. Add User Story 2 (`T013`–`T014`) → Status updates and email verification webhook verified.
4. Add User Story 3 (`T015`–`T016`) → Idempotent bulk sync and password recovery verified.
5. Complete Phase 6 (`T017`–`T019`) → Synchronous English docs and ArchUnit/Governance gates verified.

---

## Notes

- `[P]` tasks touch different files and have no incomplete prerequisites.
- `[US1]`, `[US2]`, `[US3]` labels provide direct traceability to `spec.md`.
- Every task includes exact repository-relative file paths and data-model constraints verbatim so it can be executed directly by `/speckit-implement`.
- Remember to keep `ArchitectureLayerTest` and `DocumentationGovernanceTest` green before completing the feature.
