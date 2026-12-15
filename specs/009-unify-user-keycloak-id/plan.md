# Implementation Plan: Unificación del Identificador de Usuario con Keycloak

**Branch**: `009-unify-user-keycloak-id` | **Date**: 2026-12-15 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/009-unify-user-keycloak-id/spec.md`

## Summary

Eliminar el atributo redundante `identityProviderId` del modelo de dominio `UserConfig` y de la colección MongoDB `UserCollection`, y unificar la clave primaria (`_id`) de los registros de usuario con el identificador textual asignado por Keycloak (UUID) al guardar o actualizar en base de datos. Para lograrlo:
1. Migrar `UserCollection` a `PanacheMongoEntityBase` con `@BsonId private String id` y agregar `private int createdAt` (segundos Unix), eliminando `identityProviderId`.
2. Cambiar `UserRepositoryDB` a `PanacheMongoRepositoryBase<UserCollection, String>` y eliminar `findByKeycloakId` (del puerto `UserRepository`, del adaptador `UserRepositoryAdapter` y de `UserRepositoryDB`).
3. Eliminar `identityProviderId` de `UserConfig` y agregar `@ToString` (Principio V de la Constitución).
4. Actualizar `UserKeycloakResponse` para capturar `createdTimestamp` (`Long`, milisegundos) y `UserMapper` para mapear directamente `id` (`String`) y `createdAt` (segundos Unix, convirtiendo ms → s desde Keycloak) sin ninguna dependencia de `ObjectId`.
5. Actualizar `UserManagementUseCase` y `UserRepositoryAdapter` para exigir `id` no nulo/no vacío en persistencia y actualización, preservar `createdAt` en actualizaciones, usar `id` unificado en `register`, `syncUsers` (solo inserción de faltantes), `recoveryPassword`, `updateStatus` y `processEmailVerification` (con respaldo `findById` → `find(username)`).
6. Actualizar pruebas unitarias (`UserMapperTest`, `UserManagementUseCaseTest`, nueva `UserRepositoryAdapterTest`) y sincronizar documentación obligatoria en `.agents/use_cases/UserManagementUseCase.md` (en inglés) y `.agents/architecture.md`.

## Technical Context

**Language/Version**: Java 21  
**Primary Dependencies**: Quarkus 3.30.4 (`quarkus-mongodb-panache`, `quarkus-rest-jackson`, `quarkus-rest-client-jackson`, `quarkus-arc`, `quarkus-hibernate-validator`), MongoDB BSON POJO (`@BsonId`), Lombok 1.18.36  
**Storage**: MongoDB vía Quarkus MongoDB with Panache (`PanacheMongoEntityBase` + `PanacheMongoRepositoryBase<UserCollection, String>`), colección `user`, sin migración de datos históricos (`FR-012`)  
**Testing**: JUnit 5 (`quarkus-junit5`), ArchUnit 1.4.1 (`ArchitectureLayerTest`), Governance Tests (`DocumentationGovernanceTest`) ejecutados vía `./mvnw test`  
**Target Platform**: Linux server / Contenedor Quarkus (ecosistema de microservicios BioPatternsG)  
**Project Type**: Microservicio REST (Arquitectura Hexagonal)  
**Performance Goals**: Consistente con el servicio existente; se elimina la consulta secundaria sobre `identityProviderId` pasando a búsqueda directa por clave primaria indexada `_id`  
**Constraints**: Adherencia estricta a la Constitución (`config-and-control` v1.1.0), compatibilidad del contrato `UserResponse` (`createdTimestamp` en segundos Unix `int`), rechazo controlado ante `id` nulo/vacío al persistir o actualizar, cero lógica de negocio en controladores y lambdas  
**Scale/Scope**: 1 microservicio (`config-and-control`), 8 archivos de código fuente principal, 3 archivos de pruebas unitarias (2 actualizados + 1 nuevo), 2 archivos de documentación (`.agents/use_cases/UserManagementUseCase.md` y `.agents/architecture.md`)

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Gate Requirement | Pre-Design Status | Post-Design Status |
|-----------|------------------|-------------------|--------------------|
| **I. Strict Hexagonal Architecture & Layer Isolation** | `UserConfig` y `UserRepository` permanecen puros en `com.biopatternsg.domain.*` sin dependencias de BSON, Panache ni frameworks; `UserManagementUseCase` depende solo del dominio; convenciones `*UseCase`, `*Controller`, `*Adapter` preservadas. | PASS | PASS |
| **II. Use Cases as Lightweight Orchestrators** | `UserManagementUseCase` mantiene <=3 parámetros por método, solo orquesta validaciones, Keycloak y `UserRepository` (incluyendo respaldo `findById` → `find` en `processEmailVerification`). | PASS | PASS |
| **III. Application Services Encapsulation** | No se requiere crear servicios de aplicación nuevos ni bypass desde controladores; `AdminController` y `UserController` siguen accediendo únicamente al puerto `UserManagement`. | PASS | PASS |
| **IV. Mandatory Synchronous Use Case Documentation** | `.agents/use_cases/UserManagementUseCase.md` será actualizado en inglés en el mismo change set (operaciones, diagrama Mermaid y flujos sin `identityProviderId`); `.agents/architecture.md` reflejará `UserCollection` con Keycloak ID como clave primaria. | PASS | PASS |
| **V. Clean Code & Zero Business Logic in Delivery & Lambdas** | `AdminController` y `UserController` no incorporan lógica de negocio; `UserMapper` permanece `final` con métodos estáticos puros y helper privado `toUnixSeconds`; `UserConfig` declara `@ToString`; lambdas en `UserManagementUseCase.syncUsers` permanecen simples y legibles. | PASS | PASS |
| **VI. ArchUnit & Quality Gates Enforcement** | `./mvnw clean compile && ./mvnw test` incluyendo `ArchitectureLayerTest` y `DocumentationGovernanceTest` deben aprobar con 0 violaciones. | PASS | PASS |

## Project Structure

### Documentation (this feature)

```text
specs/009-unify-user-keycloak-id/
├── plan.md                                  # This file (/speckit-plan command output)
├── research.md                              # Phase 0 output (/speckit-plan command)
├── data-model.md                            # Phase 1 output (/speckit-plan command)
├── quickstart.md                            # Phase 1 output (/speckit-plan command)
├── contracts/
│   └── user-management-contracts.md         # Phase 1 output (/speckit-plan command)
├── checklists/
│   └── requirements.md                      # Spec quality checklist (/speckit-specify output)
└── tasks.md                                 # Phase 2 output (/speckit-tasks command - NOT created by /speckit-plan)
```

### Source Code (repository root)

```text
src/
├── main/java/com/biopatternsg/
│   ├── domain/
│   │   ├── models/
│   │   │   └── UserConfig.java                                         # Remove identityProviderId; add @ToString; id is unified Keycloak ID
│   │   └── port/out/repositories/
│   │       └── UserRepository.java                                     # Remove redundant findByKeycloakId(String)
│   ├── application/
│   │   └── usecase/
│   │       └── UserManagementUseCase.java                              # Use id across register, syncUsers, recoveryPassword, updateStatus, processEmailVerification (with findById -> find fallback) & ensure createdAt
│   └── infrastructure/
│       ├── dtos/keycloak/
│       │   └── UserKeycloakResponse.java                               # Enable @JsonProperty("createdTimestamp") Long createdTimestamp
│       ├── adapters/
│       │   ├── mappers/
│       │   │   └── UserMapper.java                                     # Remove ObjectId & identityProviderId; map id & createdAt (ms -> s conversion helper)
│       │   └── out/repositories/
│       │       └── UserRepositoryAdapter.java                          # Constructor injection; require non-blank id on create/update; String findById; remove findByKeycloakId & dead Response.ok().build()
│       └── mongo_db/
│           ├── collections/
│           │   └── UserCollection.java                                 # Extend PanacheMongoEntityBase; @BsonId private String id; add private int createdAt; remove identityProviderId
│           └── repositories/
│               └── UserRepositoryDB.java                               # Implement PanacheMongoRepositoryBase<UserCollection, String>; remove findByKeycloakId
└── test/java/
    ├── unit/
    │   ├── adapters/
    │   │   └── UserRepositoryAdapterTest.java                          # New unit test for id validation, String findById, create/update with Keycloak ID & createdAt preservation
    │   ├── mappers/
    │   │   └── UserMapperTest.java                                     # Update for String id, createdAt mapping, Keycloak ms -> s conversion, and absence of identityProviderId
    │   └── usecase/
    │       └── UserManagementUseCaseTest.java                          # Expand unit tests for register, syncUsers (idempotent insert-only), recoveryPassword, updateStatus, processEmailVerification (id + username fallback)
    └── archtest/
        ├── ArchitectureLayerTest.java                                  # Mandatory hexagonal architecture gate
        └── DocumentationGovernanceTest.java                            # Mandatory use-case documentation sync gate

.agents/
├── architecture.md                                                     # Update Section 6 description of UserCollection primary key
└── use_cases/
    └── UserManagementUseCase.md                                        # Synchronize core operations and Mermaid sequence diagram in English without identityProviderId
```

**Structure Decision**: Se mantiene intacta la estructura de microservicio único con Arquitectura Hexagonal (`domain`, `application`, `infrastructure`, `src/test/java/unit`, `src/test/java/archtest` y `.agents/`). No se crean módulos nuevos ni capas adicionales; todos los cambios se confinan al contexto de usuarios y su persistencia.

## Complexity Tracking

No hay violaciones a la Constitución; no se requieren justificaciones de complejidad adicional.
