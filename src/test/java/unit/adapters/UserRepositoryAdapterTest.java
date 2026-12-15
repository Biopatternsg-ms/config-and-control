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
package unit.adapters;

import com.biopatternsg.domain.models.ReportFormat;
import com.biopatternsg.domain.models.UserConfig;
import com.biopatternsg.infrastructure.adapters.out.repositories.UserRepositoryAdapter;
import com.biopatternsg.infrastructure.mongo_db.collections.UserCollection;
import com.biopatternsg.infrastructure.mongo_db.repositories.UserRepositoryDB;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class UserRepositoryAdapterTest {

    private FakeUserRepositoryDB fakeRepositoryDB;
    private UserRepositoryAdapter adapter;

    @BeforeEach
    void setUp() {
        fakeRepositoryDB = new FakeUserRepositoryDB();
        adapter = new UserRepositoryAdapter(fakeRepositoryDB);
    }

    @Test
    @DisplayName("create should persist UserCollection using Keycloak String id and default createdAt when <= 0")
    void create_shouldPersistWithKeycloakIdAndDefaultCreatedAt() {
        String keycloakId = "f47ac10b-58cc-4372-a567-0e02b2c3d479";
        UserConfig userConfig = UserConfig.builder()
                .id(keycloakId)
                .username("ada@biopatternsg.org")
                .firstName("Ada")
                .lastName("Lovelace")
                .enabled(false)
                .build();

        adapter.create(userConfig);

        assertEquals(1, fakeRepositoryDB.persistedCalls);
        UserCollection saved = fakeRepositoryDB.store.get(keycloakId);
        assertNotNull(saved);
        assertEquals(keycloakId, saved.getId());
        assertEquals("ada@biopatternsg.org", saved.getUsername());
        assertTrue(saved.getCreatedAt() > 0, "createdAt should default to current Unix seconds");
        assertEquals(saved.getCreatedAt(), userConfig.getCreatedAt());
    }

    @Test
    @DisplayName("create should preserve explicit createdAt when already provided")
    void create_shouldPreserveExplicitCreatedAt() {
        String keycloakId = "kc-uuid-explicit-ts";
        UserConfig userConfig = UserConfig.builder()
                .id(keycloakId)
                .username("grace@biopatternsg.org")
                .enabled(true)
                .createdAt(1734290000)
                .build();

        adapter.create(userConfig);

        UserCollection saved = fakeRepositoryDB.store.get(keycloakId);
        assertNotNull(saved);
        assertEquals(1734290000, saved.getCreatedAt());
    }

    @Test
    @DisplayName("create and update should reject null or blank Keycloak id without touching database")
    void createAndUpdate_shouldRejectNullOrBlankId() {
        UserConfig nullId = UserConfig.builder().username("no-id@example.com").build();
        UserConfig blankId = UserConfig.builder().id("   ").username("blank-id@example.com").build();

        assertThrows(IllegalArgumentException.class, () -> adapter.create(null));
        assertThrows(IllegalArgumentException.class, () -> adapter.create(nullId));
        assertThrows(IllegalArgumentException.class, () -> adapter.create(blankId));
        assertThrows(IllegalArgumentException.class, () -> adapter.update(null));
        assertThrows(IllegalArgumentException.class, () -> adapter.update(nullId));
        assertThrows(IllegalArgumentException.class, () -> adapter.update(blankId));

        assertEquals(0, fakeRepositoryDB.persistedCalls);
    }

    @Test
    @DisplayName("update should overwrite existing document in place preserving Keycloak id and createdAt")
    void update_shouldPreserveKeycloakIdAndCreatedAt() {
        String keycloakId = "kc-uuid-update-1";
        fakeRepositoryDB.store.put(keycloakId, UserCollection.builder()
                .id(keycloakId)
                .username("alan@biopatternsg.org")
                .firstName("Alan")
                .lastName("Turing")
                .enabled(false)
                .createdAt(1734200000)
                .build());

        UserConfig updated = UserConfig.builder()
                .id(keycloakId)
                .username("alan@biopatternsg.org")
                .firstName("Alan")
                .lastName("Turing")
                .enabled(true)
                .createdAt(1734200000)
                .build();

        adapter.update(updated);

        assertEquals(1, fakeRepositoryDB.store.size(), "update must not duplicate records");
        UserCollection stored = fakeRepositoryDB.store.get(keycloakId);
        assertNotNull(stored);
        assertEquals(keycloakId, stored.getId());
        assertTrue(stored.isEnabled());
        assertEquals(1734200000, stored.getCreatedAt());
    }

    @Test
    @DisplayName("findById should accept String Keycloak UUID directly and return null for null or blank id")
    void findById_shouldLookupByStringKeycloakId() {
        String keycloakId = "kc-uuid-lookup-1";
        fakeRepositoryDB.store.put(keycloakId, UserCollection.builder()
                .id(keycloakId)
                .username("marie@biopatternsg.org")
                .firstName("Marie")
                .lastName("Curie")
                .enabled(true)
                .createdAt(1734250000)
                .build());

        assertNull(adapter.findById(null));
        assertNull(adapter.findById("   "));
        assertNull(adapter.findById("non-existent-uuid"));

        UserConfig found = adapter.findById(keycloakId);
        assertNotNull(found);
        assertEquals(keycloakId, found.getId());
        assertEquals("marie@biopatternsg.org", found.getUsername());
        assertEquals(1734250000, found.getCreatedAt());
        assertTrue(found.isEnabled());
    }

    static class FakeUserRepositoryDB extends UserRepositoryDB {
        final Map<String, UserCollection> store = new HashMap<>();
        int persistedCalls = 0;

        @Override
        public void persistOrUpdate(UserCollection entity) {
            persistedCalls++;
            store.put(entity.getId(), entity);
        }

        @Override
        public UserCollection findById(String id) {
            return store.get(id);
        }

        @Override
        public UserCollection findUsername(String username) {
            return store.values().stream()
                    .filter(u -> username != null && username.equals(u.getUsername()))
                    .findFirst()
                    .orElse(null);
        }

        @Override
        public ReportFormat<UserCollection> findByFilters(UserConfig filters, int page, int size) {
            List<UserCollection> list = new ArrayList<>(store.values());
            return new ReportFormat<>((long) list.size(), list);
        }
    }
}
