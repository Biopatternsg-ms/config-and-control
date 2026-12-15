# Feature Specification: Unificación del Identificador de Usuario con Keycloak

**Feature Branch**: `009-unify-user-keycloak-id`

**Created**: 2026-12-15

**Status**: Draft

**Input**: User description: "Actualiza el modelo UserConfig e UserCollection junto a flujo de trabajo para eliminar identityProviderId de ambas clases y se asigne el id de keycloak como clave primaria al guardar o actualizar los registros en base de datos"

## Clarifications

### Session 2026-12-15

- Q: Al dejar de derivarse la fecha de creación desde una clave primaria autogenerada, ¿cómo debe manejarse `createdAt` / `createdTimestamp`? → A: Opción A — Persistir un campo explícito `createdAt` en `UserCollection` al crear o sincronizar el usuario (tomando la fecha de creación reportada por Keycloak cuando esté disponible o el instante actual) y continuar devolviéndolo en las respuestas de usuario.
- Q: ¿Se requiere incluir migración o soporte de compatibilidad para registros existentes con el formato anterior, o no existen datos heredados que migrar? → A: Opción A — No se requiere migración de datos existentes; los entornos no tienen datos heredados a migrar o se regeneran mediante sincronización desde Keycloak.
- Q: ¿Qué unidad y formato debe utilizar la marca de tiempo de creación (`createdAt` / `createdTimestamp`) al almacenarla en `UserCollection` y exponerla en las respuestas de usuario? → A: Opción A — Segundos Unix (entero, formato actual del servicio), convirtiendo el `createdTimestamp` de Keycloak de milisegundos a segundos al sincronizar y usando el instante actual en segundos al registrar.
- Q: Durante la sincronización masiva desde Keycloak, ¿cómo debe comportarse el sistema con los usuarios cuyo identificador de Keycloak ya existe en la base de datos local? → A: Opción A — Solo crear usuarios faltantes, omitiendo los usuarios cuyo `id` ya existe en la base de datos local sin sobrescribir sus perfiles.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Registro y Persistencia de Usuarios con Identificador Único de Keycloak (Priority: P1)

Como administrador de la plataforma que registra nuevos usuarios, necesito que el identificador asignado por Keycloak sea utilizado directamente como la clave primaria del usuario tanto en el modelo `UserConfig` como en el registro almacenado `UserCollection`, eliminando el atributo redundante `identityProviderId`, para mantener una única fuente de verdad de identidad entre Keycloak y la base de datos local.

**Why this priority**: Es la base estructural del cambio. Sin asignar el identificador de Keycloak como clave primaria al crear registros y eliminar `identityProviderId`, ningún flujo posterior de consulta, actualización o sincronización puede operar sobre un identificador unificado.

**Independent Test**: Puede probarse registrando un nuevo usuario y verificando que: (a) el usuario queda creado en Keycloak con un identificador único, (b) el registro persistido en la base de datos usa exactamente ese identificador de Keycloak como su clave primaria, (c) el atributo `identityProviderId` ya no existe en `UserConfig` ni en `UserCollection`, y (d) el correo de verificación se envía utilizando ese mismo identificador.

**Acceptance Scenarios**:

1. **Given** un administrador proporciona los datos válidos de un nuevo usuario (correo/nombre de usuario, nombre y apellido), **When** ejecuta el flujo de registro de usuario, **Then** el sistema crea el usuario en Keycloak, obtiene el identificador generado por Keycloak, lo asigna como clave primaria (`id`) del usuario, guarda el registro en base de datos con dicha clave primaria y su marca de tiempo de creación (`createdAt`) sin ningún atributo `identityProviderId`, y solicita a Keycloak el envío del correo de verificación usando ese identificador.
2. **Given** un usuario recién registrado y guardado en base de datos, **When** se consulta el listado de usuarios con o sin filtros, **Then** el usuario devuelto expone el identificador de Keycloak como su `id` principal junto con su marca de tiempo de creación (`createdTimestamp`), y no expone ni depende de ningún campo secundario de proveedor de identidad.
3. **Given** un intento de guardar o actualizar un registro de usuario cuyo identificador de Keycloak es nulo o vacío, **When** el sistema procesa la operación de persistencia, **Then** rechaza la operación para impedir la creación de registros con claves primarias autogeneradas o inconsistentes.

---

### User Story 2 - Actualización de Estado y Verificación de Correo por Clave Primaria Unificada (Priority: P1)

Como administrador o sistema receptor de eventos de identidad, necesito que la activación/desactivación de usuarios y el procesamiento de eventos de verificación de correo electrónico localicen y actualicen al usuario utilizando directamente su clave primaria (el identificador de Keycloak), para eliminar traducciones entre identificadores internos y externos y evitar desincronizaciones al guardar cambios.

**Why this priority**: Las operaciones de actualización de estado y verificación de correo son flujos críticos de seguridad y ciclo de vida de cuenta; cualquier desajuste en la clave primaria al buscar o actualizar provocaría errores de usuario no encontrado o duplicación de registros en base de datos.

**Independent Test**: Puede probarse de forma independiente sobre un usuario existente almacenado con su identificador de Keycloak como clave primaria: (a) cambiando su estado habilitado/deshabilitado mediante ese identificador y comprobando la actualización en Keycloak y en base de datos sin duplicar el registro, y (b) procesando una notificación de verificación de correo para confirmar que el registro existente se marca como habilitado conservando la misma clave primaria.

**Acceptance Scenarios**:

1. **Given** un usuario existente en base de datos cuya clave primaria es su identificador de Keycloak, **When** un administrador actualiza el estado (`enabled`) enviando dicho identificador, **Then** el sistema localiza al usuario por su clave primaria, actualiza su estado en Keycloak usando ese mismo identificador, actualiza el registro existente en base de datos conservando exactamente la misma clave primaria y su marca de tiempo de creación original (sin crear un registro duplicado) y devuelve el usuario actualizado.
2. **Given** un identificador que no corresponde a ningún usuario registrado en base de datos, **When** un administrador solicita actualizar su estado, **Then** el sistema rechaza la operación indicando que el usuario no existe y no realiza modificaciones en Keycloak ni en la base de datos.
3. **Given** un usuario registrado y aún deshabilitado cuya clave primaria es su identificador de Keycloak, **When** el sistema recibe una notificación de verificación de correo desde Keycloak con ese identificador, **Then** localiza al usuario por su clave primaria, marca su estado como habilitado y actualiza el registro en base de datos conservando la misma clave primaria.
4. **Given** una notificación de verificación de correo de Keycloak que no incluye el identificador de usuario pero sí el nombre de usuario, **When** el sistema procesa la verificación, **Then** localiza al usuario mediante búsqueda alternativa por nombre de usuario, lo marca como habilitado y actualiza el registro conservando su clave primaria original.

---

### User Story 3 - Sincronización Masiva desde Keycloak y Recuperación de Contraseña (Priority: P2)

Como administrador o usuario final que solicita recuperar su contraseña, necesito que la sincronización masiva de usuarios desde Keycloak y el envío de correos de recuperación operen únicamente sobre la clave primaria unificada (`id`), para garantizar que los usuarios faltantes se importen sin duplicados y que las acciones hacia Keycloak siempre utilicen el identificador correcto.

**Why this priority**: Mantiene consistencia en los flujos secundarios pero esenciales de operación (reconciliación con Keycloak y autoservicio de recuperación de contraseña), corrigiendo además discrepancias derivadas de mantener dos identificadores distintos.

**Independent Test**: Puede probarse ejecutando la sincronización masiva cuando existen usuarios en Keycloak ausentes en la base de datos local (y repitiéndola para verificar idempotencia), así como solicitando recuperación de contraseña para un usuario existente y verificando que la solicitud a Keycloak utiliza el `id` principal del usuario.

**Acceptance Scenarios**:

1. **Given** usuarios existentes en Keycloak que aún no están registrados en la base de datos local y otros usuarios que ya existen localmente con su identificador de Keycloak como clave primaria, **When** un administrador ejecuta la sincronización masiva de usuarios, **Then** el sistema compara los identificadores principales (`id`) de ambos orígenes y crea en la base de datos local únicamente los usuarios faltantes, asignando el identificador de Keycloak como clave primaria y registrando la marca de tiempo de creación (`createdAt`) de cada nuevo registro (tomando la fecha de creación reportada por Keycloak cuando esté disponible o el instante actual).
2. **Given** una base de datos local previamente sincronizada con todos los usuarios de Keycloak, **When** se vuelve a ejecutar la sincronización masiva, **Then** no se crean registros duplicados ni se alteran las claves primarias existentes.
3. **Given** un usuario registrado con su identificador de Keycloak como clave primaria, **When** solicita la recuperación de contraseña indicando su correo/nombre de usuario, **Then** el sistema encuentra al usuario por nombre de usuario y solicita a Keycloak el envío del correo de actualización de contraseña usando el `id` principal del usuario.
4. **Given** una solicitud de recuperación de contraseña para un correo/nombre de usuario que no existe en la base de datos, **When** el sistema procesa la solicitud, **Then** completa la operación sin revelar si el usuario existe y sin invocar el envío de correo en Keycloak.

---

### Edge Cases

- **Formato de identificador proveniente de Keycloak**: Los identificadores generados por Keycloak (como UUIDs u otros identificadores textuales) no siguen el formato de identificadores autogenerados tradicionales de la base de datos; todas las operaciones de creación, consulta por identificador y actualización deben aceptar y preservar cualquier identificador textual no vacío de Keycloak sin fallos de conversión de formato.
- **Actualización sin duplicación de documentos**: Al actualizar un usuario existente (por cambio de estado o verificación de correo), el sistema debe modificar el registro cuya clave primaria coincide con el identificador de Keycloak y nunca insertar un segundo registro.
- **Intento de guardar o actualizar sin identificador**: Si una operación intenta persistir o actualizar un `UserConfig` sin identificador (nulo o en blanco), el sistema debe fallar de forma controlada en lugar de generar una clave primaria sustituta.
- **Evento de verificación de correo para usuario inexistente**: Si llega un evento de verificación desde Keycloak con un identificador o nombre de usuario que no existe en la base de datos local, el sistema debe registrar la situación de forma segura sin interrumpir el procesamiento ni lanzar errores inesperados.
- **Fallo en la creación en Keycloak durante el registro**: Si Keycloak rechaza el registro de un nuevo usuario o no devuelve un identificador válido, el sistema no debe crear ningún registro parcial en la base de datos local ni intentar enviar correos de verificación.
- **Sin datos heredados a migrar**: Dado que los entornos no requieren conservar ni migrar registros anteriores almacenados con claves primarias autogeneradas y atributo `identityProviderId`, no se contempla lógica transitoria de migración ni lectura dual; cualquier entorno limpio puede poblarse nuevamente mediante el flujo de sincronización desde Keycloak.
- **Preservación de `createdAt` en actualizaciones**: Al actualizar un usuario existente (por cambio de estado o verificación de correo), el valor persistido de `createdAt` debe conservarse intacto y no sobrescribirse con cero ni con la fecha de actualización.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: El modelo de dominio `UserConfig` DEBE eliminar por completo el atributo `identityProviderId` y utilizar su atributo `id` como único identificador del usuario, correspondiente al identificador asignado por Keycloak.
- **FR-002**: La entidad persistente `UserCollection` DEBE eliminar por completo el atributo `identityProviderId` y definir como clave primaria el identificador textual asignado por Keycloak en lugar de una clave autogenerada por el motor de base de datos.
- **FR-003**: Al registrar un nuevo usuario, el sistema DEBE crear el usuario en Keycloak, asignar el identificador retornado por Keycloak como `id` de `UserConfig`, persistir el registro en la base de datos usando ese identificador como clave primaria y solicitar el correo de verificación de Keycloak con ese mismo identificador.
- **FR-004**: Al guardar o actualizar cualquier registro de usuario en la base de datos, el sistema DEBE exigir que el identificador (`id`) esté presente y no esté vacío, y DEBE almacenar/actualizar el registro utilizando exactamente dicho identificador como clave primaria sin autogenerar ni reemplazar la clave.
- **FR-005**: Todas las consultas de usuario por identificador principal DEBEN aceptar identificadores textuales de Keycloak directamente y devolver el `UserConfig` con dicho valor en `id`.
- **FR-006**: Al actualizar el estado (`enabled`) de un usuario, el sistema DEBE localizarlo por su clave primaria (identificador de Keycloak), rechazar la operación con error de negocio si no existe, propagar el nuevo estado a Keycloak usando ese mismo `id` y actualizar el registro existente en la base de datos preservando la clave primaria.
- **FR-007**: Al procesar una notificación de verificación de correo electrónico proveniente de Keycloak, el sistema DEBE localizar al usuario por su clave primaria (`id`) y, si no se encuentra y el dato recibido corresponde a un nombre de usuario, intentar la búsqueda alternativa por nombre de usuario; si el usuario existe, DEBE marcarlo como habilitado y actualizar el registro conservando su clave primaria.
- **FR-008**: Al procesar una solicitud de recuperación de contraseña por nombre de usuario/correo, el sistema DEBE utilizar el `id` principal del usuario encontrado para solicitar a Keycloak el envío del correo de restablecimiento de contraseña.
- **FR-009**: Al sincronizar usuarios desde Keycloak, el sistema DEBE mapear el identificador de cada usuario de Keycloak directamente al atributo `id` de `UserConfig`, comparar contra los valores de `id` ya almacenados en la base de datos local, omitir sin sobrescribir los usuarios cuyo `id` ya exista localmente y persistir únicamente los usuarios ausentes con su identificador de Keycloak como clave primaria.
- **FR-010**: Al listar o consultar usuarios en el sistema, el identificador expuesto en la salida de usuario DEBE corresponder al identificador unificado de Keycloak almacenado como clave primaria.
- **FR-011**: El sistema DEBE almacenar explícitamente la marca de tiempo de creación (`createdAt`) en **segundos Unix (entero)** en `UserCollection` al crear un nuevo usuario (asignando el instante actual en segundos Unix si no viene informado) o al sincronizarlo desde Keycloak (convirtiendo el `createdTimestamp` reportado por Keycloak de milisegundos a segundos Unix cuando esté disponible, o usando el instante actual en segundos Unix en caso contrario), conservar dicho valor sin alterarlo en actualizaciones posteriores y exponerlo en segundos Unix en `UserConfig` y en la salida de usuario (`createdTimestamp`).
- **FR-012**: El sistema DEBE operar exclusivamente bajo el modelo unificado sin `identityProviderId` y sin lógica de compatibilidad ni migración retroactiva para registros heredados con claves primarias anteriores.

### Key Entities *(include if feature involves data)*

- **`UserConfig` (Modelo de Usuario de Dominio)**: Representa un usuario de la plataforma con su identificador único (`id`, proveniente de Keycloak), nombre de usuario (`username`), correo electrónico (`email`), nombre (`firstName`), apellido (`lastName`), estado de habilitación (`enabled`) y marca de tiempo de creación en segundos Unix (`createdAt`). No posee `identityProviderId`.
- **`UserCollection` (Registro Persistido de Usuario)**: Representa el registro almacenado del usuario en la base de datos, identificado por clave primaria textual igual al identificador de Keycloak, junto con nombre de usuario (`username`), nombre (`firstName`), apellido (`lastName`), estado de habilitación (`enabled`) y marca de tiempo de creación en segundos Unix (`createdAt`). No posee `identityProviderId`.
- **Identidad de Keycloak**: Registro autoritativo del usuario en el proveedor de identidad externo, cuyo identificador único (`id`) actúa como clave primaria compartida con el almacenamiento local.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: El 100% de los usuarios creados mediante registro o sincronización masiva se almacenan en base de datos con una clave primaria exactamente igual a su identificador en Keycloak y con 0 referencias al atributo `identityProviderId`.
- **SC-002**: El 100% de las operaciones del ciclo de vida de usuario (registro, consulta/listado, actualización de estado, verificación de correo, recuperación de contraseña y sincronización) operan exitosamente utilizando únicamente el identificador de Keycloak como clave primaria, produciendo 0 registros duplicados tras actualizaciones o sincronizaciones repetidas.
- **SC-003**: El 100% de los intentos de actualizar un usuario inexistente o persistir un usuario sin identificador válido son rechazados de manera controlada sin crear registros huérfanos ni inconsistentes.
- **SC-004**: La sincronización masiva ejecutada múltiples veces consecutivas sobre el mismo conjunto de usuarios de Keycloak mantiene una tasa de duplicación del 0% y un 100% de coincidencia entre las claves primarias locales y los identificadores de Keycloak.
- **SC-005**: El 100% de los usuarios creados o sincronizados persisten y exponen una marca de tiempo de creación (`createdAt` / `createdTimestamp`) válida y conservada sin alteraciones tras operaciones de actualización de estado o verificación de correo.

## Assumptions

- **Sin migración de datos históricos**: No existen datos heredados que requieran migración; los entornos existentes no dependen de conversión retroactiva y pueden reconciliarse mediante la sincronización desde Keycloak.
- **Keycloak como fuente autoritativa del identificador**: Todo usuario administrado en el sistema existe previamente o se crea primero en Keycloak, garantizando la disponibilidad de un identificador único antes de persistirlo en la base de datos local.
- **Alcance de la sincronización masiva**: La sincronización masiva mantiene su responsabilidad actual de crear localmente los usuarios presentes en Keycloak que aún no existen en la base de datos local, sin sobrescribir perfiles ya existentes (salvo corrección de la comparación para usar el identificador unificado).
- **Resiliencia en eventos de verificación de correo**: Se conserva la capacidad de respaldo para localizar al usuario por nombre de usuario cuando una notificación de Keycloak no incluya el identificador de usuario.
- **Sincronización documental**: Conforme a las reglas de gobernanza del proyecto, la documentación del caso de uso de gestión de usuarios y de arquitectura se actualizará junto con la implementación para reflejar la eliminación de `identityProviderId` y el uso del identificador de Keycloak como clave primaria.
