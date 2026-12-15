/*
 * Copyright © 2026 biopatternsg (biopatternsg@gmail.com)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package unit.mappers;

import com.biopatternsg.domain.models.ReportFormat;
import com.biopatternsg.domain.models.UserConfig;
import com.biopatternsg.infrastructure.adapters.mappers.UserMapper;
import com.biopatternsg.infrastructure.dtos.UserFiltersRequest;
import com.biopatternsg.infrastructure.dtos.UserRequest;
import com.biopatternsg.infrastructure.dtos.UserResponse;
import com.biopatternsg.infrastructure.dtos.keycloak.UserKeycloakResponse;
import com.biopatternsg.infrastructure.mongo_db.collections.UserCollection;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UserMapperTest {

    @Test
    @DisplayName("UserMapper should have private constructor preventing instantiation")
    void constructor_shouldBePrivateAndThrowException() throws Exception {
        Constructor<UserMapper> constructor = UserMapper.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(constructor.getModifiers()));

        constructor.setAccessible(true);
        InvocationTargetException exception = assertThrows(InvocationTargetException.class, constructor::newInstance);
        assertInstanceOf(UnsupportedOperationException.class, exception.getCause());
    }

    @Test
    @DisplayName("collectionToModel and modelToCollection should map Keycloak String id and createdAt directly")
    void collectionAndModel_shouldMapCorrectly() {
        assertNull(UserMapper.collectionToModel(null));
        assertNull(UserMapper.modelToCollection(null));

        String keycloakId = "f47ac10b-58cc-4372-a567-0e02b2c3d479";
        UserCollection collection = UserCollection.builder()
                .id(keycloakId)
                .username("john.doe@example.com")
                .firstName("John")
                .lastName("Doe")
                .enabled(true)
                .createdAt(1734290000)
                .build();

        UserConfig model = UserMapper.collectionToModel(collection);
        assertNotNull(model);
        assertEquals(keycloakId, model.getId());
        assertEquals("john.doe@example.com", model.getUsername());
        assertEquals("John", model.getFirstName());
        assertEquals("Doe", model.getLastName());
        assertTrue(model.isEnabled());
        assertEquals(1734290000, model.getCreatedAt());

        UserCollection mappedBack = UserMapper.modelToCollection(model);
        assertNotNull(mappedBack);
        assertEquals(keycloakId, mappedBack.getId());
        assertEquals("john.doe@example.com", mappedBack.getUsername());
        assertEquals("John", mappedBack.getFirstName());
        assertEquals("Doe", mappedBack.getLastName());
        assertTrue(mappedBack.isEnabled());
        assertEquals(1734290000, mappedBack.getCreatedAt());
    }

    @Test
    @DisplayName("modelToResponse should map user domain model to response DTO with Keycloak id and createdTimestamp")
    void modelToResponse_shouldMapCorrectly() {
        assertNull(UserMapper.modelToResponse(null));

        String keycloakId = "kc-user-uuid-alice";
        UserConfig model = UserConfig.builder()
                .id(keycloakId)
                .username("alice@example.com")
                .firstName("Alice")
                .lastName("Smith")
                .enabled(true)
                .createdAt(1734295432)
                .build();

        UserResponse response = UserMapper.modelToResponse(model);
        assertNotNull(response);
        assertEquals(keycloakId, response.id());
        assertEquals("alice@example.com", response.username());
        assertEquals("Alice", response.firstName());
        assertEquals("Smith", response.lastName());
        assertTrue(response.enabled());
        assertEquals(1734295432, response.createdAt());
    }

    @Test
    @DisplayName("toDomainReport should transform database report envelope to domain report envelope")
    void toDomainReport_shouldTransformCorrectly() {
        ReportFormat<UserConfig> nullReport = UserMapper.toDomainReport(null);
        assertNotNull(nullReport);
        assertEquals(0L, nullReport.count());
        assertTrue(nullReport.list().isEmpty());

        String keycloakId = "kc-user-uuid-bob";
        UserCollection collection = UserCollection.builder()
                .id(keycloakId)
                .username("bob@example.com")
                .firstName("Bob")
                .createdAt(1734290100)
                .build();

        ReportFormat<UserCollection> dbReport = new ReportFormat<>(3L, List.of(collection));
        ReportFormat<UserConfig> domainReport = UserMapper.toDomainReport(dbReport);
        assertNotNull(domainReport);
        assertEquals(3L, domainReport.count());
        assertEquals(1, domainReport.list().size());
        assertEquals(keycloakId, domainReport.list().getFirst().getId());
        assertEquals("bob@example.com", domainReport.list().getFirst().getUsername());
        assertEquals(1734290100, domainReport.list().getFirst().getCreatedAt());
    }

    @Test
    @DisplayName("requestToModel and keycloakToModel should map Keycloak id and convert createdTimestamp ms to Unix seconds")
    void requestToModel_shouldMapSafely() {
        assertNull(UserMapper.requestToModel((UserRequest) null));
        assertNull(UserMapper.requestToModel((UserFiltersRequest) null));
        assertNull(UserMapper.keycloakToModel(null));

        UserRequest request = new UserRequest("carol@example.com", "Carol", "Danvers");
        UserConfig userConfig = UserMapper.requestToModel(request);
        assertEquals("carol@example.com", userConfig.getUsername());
        assertEquals("Carol", userConfig.getFirstName());

        UserFiltersRequest filters = new UserFiltersRequest("carol", "Carol", null, true, 0, 10);
        UserConfig filterConfig = UserMapper.requestToModel(filters);
        assertEquals("carol", filterConfig.getUsername());
        assertEquals("Carol", filterConfig.getFirstName());

        UserKeycloakResponse kcWithTimestamp = UserKeycloakResponse.builder()
                .id("kc-999")
                .username("dan")
                .firstName("Dan")
                .lastName("V")
                .enabled(true)
                .createdTimestamp(1734290000123L)
                .build();
        UserConfig kcConfig = UserMapper.keycloakToModel(kcWithTimestamp);
        assertEquals("kc-999", kcConfig.getId());
        assertEquals("dan", kcConfig.getUsername());
        assertEquals(1734290000, kcConfig.getCreatedAt());

        UserKeycloakResponse kcWithoutTimestamp = UserKeycloakResponse.builder()
                .id("kc-1000")
                .username("eve")
                .enabled(false)
                .createdTimestamp(null)
                .build();
        UserConfig kcConfigNoTs = UserMapper.keycloakToModel(kcWithoutTimestamp);
        assertEquals("kc-1000", kcConfigNoTs.getId());
        assertEquals(0, kcConfigNoTs.getCreatedAt());
    }
}
