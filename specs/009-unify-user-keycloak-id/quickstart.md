# Quickstart Validation Guide: Unificación del Identificador de Usuario con Keycloak

**Feature**: `009-unify-user-keycloak-id`  
**Date**: 2026-12-15  
**References**: [spec.md](./spec.md) · [data-model.md](./data-model.md) · [contracts/user-management-contracts.md](./contracts/user-management-contracts.md)

## 1. Prerequisites

- Java 21 instalado y disponible en `PATH` (`java -version`).
- Maven Wrapper del repositorio (`./mvnw` en Unix/Git Bash o `.\mvnw.cmd` en PowerShell).
- (Opcional para pruebas de integración manuales en entorno local) Instancia de MongoDB y Keycloak configuradas mediante variables de entorno en `src/main/resources/application.properties`.

## 2. Compilation & Automated Verification

Ejecutar desde la raíz del repositorio `config-and-control`:

```bash
# 1. Compilación limpia (verifica eliminación completa de identityProviderId y referencias a ObjectId en flujos de usuario)
./mvnw clean compile

# 2. Pruebas unitarias enfocadas en el flujo de usuarios
./mvnw test -Dtest=UserMapperTest,UserManagementUseCaseTest,UserRepositoryAdapterTest,UserControllerTest

# 3. Compuertas obligatorias de arquitectura hexagonal y gobernanza documental
./mvnw test -Dtest=ArchitectureLayerTest,DocumentationGovernanceTest

# 4. Suite completa de pruebas
./mvnw test
```

> En Windows PowerShell, sustituir `./mvnw` por `.\mvnw.cmd`.

## 3. End-to-End Validation Scenarios

| # | Scenario | Verification Focus | Expected Outcome |
|---|----------|--------------------|------------------|
| 1 | **Registro de usuario** (`FR-001`..`FR-004`, `FR-011`) | Ejecutar registro con datos válidos y Keycloak retornando UUID (`kc-user-uuid-12345`). | `UserConfig.id` y `UserCollection.id` (`_id`) toman exactamente el UUID de Keycloak; `createdAt > 0` (segundos Unix); sin campo `identityProviderId`; correo `VERIFY_EMAIL` enviado con el mismo UUID. |
| 2 | **Validación de clave primaria nula/vacía** (`FR-004`, `SC-003`) | Invocar creación o actualización en `UserRepositoryAdapter` con `id` nulo o en blanco. | Se rechaza con `IllegalArgumentException` y no se invoca `persistOrUpdate` en `UserRepositoryDB`. |
| 3 | **Actualización de estado** (`FR-005`, `FR-006`, `FR-011`) | Invocar `updateStatus` con UUID existente y luego con UUID inexistente. | Para UUID existente: actualiza en Keycloak con el UUID, actualiza en MongoDB preservando `_id` y `createdAt` sin duplicar. Para UUID inexistente: lanza `UnprocessableEntityException("The user doesn't exist")`. |
| 4 | **Verificación de correo vía webhook** (`FR-007`) | Procesar evento `VERIFY_EMAIL` con UUID de Keycloak, luego con `username` como respaldo y luego con identificador desconocido. | Resuelve por `findById(uuid)` o respaldo `find(username)`, marca `enabled = true` preservando `_id` y `createdAt`; ignora de forma segura si el usuario no existe. |
| 5 | **Sincronización masiva idempotente** (`FR-009`, `FR-011`, `SC-004`) | Ejecutar `syncUsers` con mezcla de usuarios nuevos y ya existentes en MongoDB, y repetir una segunda ejecución. | Crea únicamente los usuarios faltantes con `_id = keycloakId` y `createdAt` convertido de ms a s Unix (o instante actual si ausente); omite existentes sin sobrescribir ni duplicar. |
| 6 | **Recuperación de contraseña** (`FR-008`) | Invocar `recoveryPassword` para usuario existente y para correo inexistente. | Para usuario existente: envía `UPDATE_PASSWORD` a Keycloak usando `user.getId()`. Para inexistente: finaliza sin invocar Keycloak. |
| 7 | **Auditoría estática de limpieza** (`FR-001`, `FR-002`, `FR-012`) | Buscar `identityProviderId` y `findByKeycloakId` en `src/` y `.agents/use_cases/UserManagementUseCase.md`. | 0 ocurrencias en `src/` y documentación sincronizada en inglés. |

## 4. Static Cleanliness Check Command

```powershell
Select-String -Path (Get-ChildItem -Recurse -File src | Select-Object -ExpandProperty FullName) -Pattern "identityProviderId|findByKeycloakId"
```

**Expected Output**: Sin resultados (0 coincidencias).
