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
package unit.usecase;

import com.biopatternsg.application.usecase.UserManagementUseCase;
import com.biopatternsg.domain.exceptions.UnprocessableEntityException;
import com.biopatternsg.domain.models.ReportFormat;
import com.biopatternsg.domain.models.UserAuth;
import com.biopatternsg.domain.models.UserConfig;
import com.biopatternsg.domain.port.out.repositories.KeycloakRepository;
import com.biopatternsg.domain.port.out.repositories.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class UserManagementUseCaseTest {

    private FakeUserRepository userRepository;
    private FakeKeycloakRepository keycloakRepository;
    private UserManagementUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepository = new FakeUserRepository();
        keycloakRepository = new FakeKeycloakRepository();
        useCase = new UserManagementUseCase(userRepository, keycloakRepository);
    }

    @Test
    @DisplayName("register should obtain userId from KeycloakRepository, assign id and createdAt, create user and send VERIFY_EMAIL")
    void testRegisterSuccess() {
        String expectedUserId = "kc-user-uuid-12345";
        keycloakRepository.userIdToReturn = expectedUserId;

        UserConfig userConfig = UserConfig.builder()
                .username("researcher@biopatternsg.org")
                .firstName("Ada")
                .lastName("Lovelace")
                .build();

        useCase.register(userConfig);

        assertEquals(expectedUserId, userConfig.getId(),
                "id should match the Keycloak ID returned by KeycloakRepository");
        assertTrue(userConfig.getCreatedAt() > 0,
                "createdAt should be assigned in Unix seconds during registration");
        assertEquals(1, userRepository.createdUsers.size(),
                "UserRepository.create should be called once");
        assertEquals(expectedUserId, userRepository.createdUsers.getFirst().getId());
        assertEquals(expectedUserId, keycloakRepository.lastEmailUserId);
        assertEquals(List.of("VERIFY_EMAIL"), keycloakRepository.lastEmailActions);
    }

    @Test
    @DisplayName("register should throw IllegalArgumentException without persisting or emailing when Keycloak returns blank id")
    void testRegisterBlankKeycloakIdRejected() {
        keycloakRepository.userIdToReturn = "   ";

        UserConfig userConfig = UserConfig.builder()
                .username("invalid@biopatternsg.org")
                .firstName("Invalid")
                .lastName("User")
                .build();

        assertThrows(IllegalArgumentException.class, () -> useCase.register(userConfig));
        assertTrue(userRepository.createdUsers.isEmpty());
        assertNull(keycloakRepository.lastEmailUserId);
    }

    @Test
    @DisplayName("updateStatus should update Keycloak and DB using Keycloak id while preserving id and createdAt")
    void testUpdateStatusSuccess() {
        String keycloakId = "kc-uuid-status-1";
        userRepository.seed(UserConfig.builder()
                .id(keycloakId)
                .username("ada@biopatternsg.org")
                .firstName("Ada")
                .lastName("Lovelace")
                .enabled(false)
                .createdAt(1734200000)
                .build());

        UserConfig result = useCase.updateStatus(keycloakId, true);

        assertNotNull(result);
        assertEquals(keycloakId, result.getId());
        assertTrue(result.isEnabled());
        assertEquals(1734200000, result.getCreatedAt());
        assertEquals(keycloakId, keycloakRepository.lastUpdatedEnabledUserId);
        assertEquals(Boolean.TRUE, keycloakRepository.lastUpdatedEnabledValue);
        assertEquals(1, userRepository.updatedUsers.size());
        assertEquals(keycloakId, userRepository.updatedUsers.getFirst().getId());
        assertEquals(1734200000, userRepository.updatedUsers.getFirst().getCreatedAt());
    }

    @Test
    @DisplayName("updateStatus should throw UnprocessableEntityException for unknown user id")
    void testUpdateStatusUserNotFound() {
        assertThrows(UnprocessableEntityException.class,
                () -> useCase.updateStatus("unknown-kc-id", true));
        assertNull(keycloakRepository.lastUpdatedEnabledUserId);
        assertTrue(userRepository.updatedUsers.isEmpty());
    }

    @Test
    @DisplayName("processEmailVerification should resolve user by Keycloak id, enable account, and preserve createdAt")
    void testProcessEmailVerificationById() {
        String keycloakId = "kc-uuid-verify-1";
        userRepository.seed(UserConfig.builder()
                .id(keycloakId)
                .username("verify@biopatternsg.org")
                .enabled(false)
                .createdAt(1734210000)
                .build());

        useCase.processEmailVerification(keycloakId);

        assertEquals(1, userRepository.updatedUsers.size());
        UserConfig updated = userRepository.updatedUsers.getFirst();
        assertEquals(keycloakId, updated.getId());
        assertTrue(updated.isEnabled());
        assertEquals(1734210000, updated.getCreatedAt());
    }

    @Test
    @DisplayName("processEmailVerification should fall back to username lookup when id lookup returns null")
    void testProcessEmailVerificationByUsernameFallback() {
        String keycloakId = "kc-uuid-verify-2";
        userRepository.seed(UserConfig.builder()
                .id(keycloakId)
                .username("fallback@biopatternsg.org")
                .enabled(false)
                .createdAt(1734220000)
                .build());

        useCase.processEmailVerification("fallback@biopatternsg.org");

        assertEquals(1, userRepository.updatedUsers.size());
        UserConfig updated = userRepository.updatedUsers.getFirst();
        assertEquals(keycloakId, updated.getId());
        assertTrue(updated.isEnabled());
        assertEquals(1734220000, updated.getCreatedAt());
    }

    @Test
    @DisplayName("processEmailVerification should safely no-op when identifier does not match any user")
    void testProcessEmailVerificationUnknownIdentifier() {
        assertDoesNotThrow(() -> useCase.processEmailVerification("missing-user"));
        assertTrue(userRepository.updatedUsers.isEmpty());
    }

    @Test
    @DisplayName("syncUsers should create only missing Keycloak users without overwriting existing users and remain idempotent")
    void testSyncUsersInsertOnlyAndIdempotent() {
        UserConfig existingLocal = UserConfig.builder()
                .id("kc-existing")
                .username("existing@biopatternsg.org")
                .firstName("OriginalLocalName")
                .enabled(true)
                .createdAt(1734000000)
                .build();
        userRepository.seed(existingLocal);

        keycloakRepository.usersToList = List.of(
                UserConfig.builder()
                        .id("kc-existing")
                        .username("existing@biopatternsg.org")
                        .firstName("ModifiedInKeycloak")
                        .enabled(false)
                        .createdAt(1734000000)
                        .build(),
                UserConfig.builder()
                        .id("kc-new-with-ts")
                        .username("new1@biopatternsg.org")
                        .firstName("NewOne")
                        .enabled(true)
                        .createdAt(1734230000)
                        .build(),
                UserConfig.builder()
                        .id("kc-new-without-ts")
                        .username("new2@biopatternsg.org")
                        .firstName("NewTwo")
                        .enabled(false)
                        .createdAt(0)
                        .build()
        );

        useCase.syncUsers();

        assertEquals(2, userRepository.createdUsers.size(), "Only missing users should be created");
        assertEquals(3, userRepository.store.size());
        assertEquals("OriginalLocalName", userRepository.store.get("kc-existing").getFirstName(),
                "Existing user must not be overwritten");
        assertEquals(1734230000, userRepository.store.get("kc-new-with-ts").getCreatedAt());
        assertTrue(userRepository.store.get("kc-new-without-ts").getCreatedAt() > 0,
                "Missing createdAt must default to current Unix seconds");

        // Second consecutive execution must be completely idempotent
        useCase.syncUsers();
        assertEquals(2, userRepository.createdUsers.size(), "Repeated sync must not create duplicates");
        assertEquals(3, userRepository.store.size());
    }

    @Test
    @DisplayName("recoveryPassword should send UPDATE_PASSWORD using user.getId() when found and no-op when absent")
    void testRecoveryPassword() {
        String keycloakId = "kc-uuid-recovery-1";
        userRepository.seed(UserConfig.builder()
                .id(keycloakId)
                .username("recover@biopatternsg.org")
                .enabled(true)
                .createdAt(1734240000)
                .build());

        useCase.recoveryPassword("unknown@biopatternsg.org");
        assertNull(keycloakRepository.lastEmailUserId);

        useCase.recoveryPassword("recover@biopatternsg.org");
        assertEquals(keycloakId, keycloakRepository.lastEmailUserId);
        assertEquals(List.of("UPDATE_PASSWORD"), keycloakRepository.lastEmailActions);
    }

    static class FakeKeycloakRepository implements KeycloakRepository {
        String userIdToReturn = "default-user-id";
        List<UserConfig> usersToList = List.of();
        String lastEmailUserId;
        List<String> lastEmailActions;
        String lastUpdatedEnabledUserId;
        Boolean lastUpdatedEnabledValue;

        @Override
        public UserAuth login(String user, String pass) {
            return null;
        }

        @Override
        public UserAuth refreshToken(String refreshToken) {
            return null;
        }

        @Override
        public String register(UserConfig newUser) {
            return userIdToReturn;
        }

        @Override
        public List<UserConfig> listUsers(UserConfig userFilters) {
            return usersToList;
        }

        @Override
        public void sendEmail(String userId, List<String> actions) {
            this.lastEmailUserId = userId;
            this.lastEmailActions = actions;
        }

        @Override
        public void updateEnabled(String userId, boolean enabled) {
            this.lastUpdatedEnabledUserId = userId;
            this.lastUpdatedEnabledValue = enabled;
        }
    }

    static class FakeUserRepository implements UserRepository {
        final Map<String, UserConfig> store = new LinkedHashMap<>();
        final List<UserConfig> createdUsers = new ArrayList<>();
        final List<UserConfig> updatedUsers = new ArrayList<>();

        void seed(UserConfig userConfig) {
            store.put(userConfig.getId(), userConfig);
        }

        @Override
        public void create(UserConfig userConfig) {
            createdUsers.add(userConfig);
            store.put(userConfig.getId(), userConfig);
        }

        @Override
        public void update(UserConfig userConfig) {
            updatedUsers.add(userConfig);
            store.put(userConfig.getId(), userConfig);
        }

        @Override
        public UserConfig find(String username) {
            return store.values().stream()
                    .filter(u -> username != null && username.equals(u.getUsername()))
                    .findFirst()
                    .orElse(null);
        }

        @Override
        public UserConfig findById(String id) {
            return store.get(id);
        }

        @Override
        public ReportFormat<UserConfig> list(UserConfig userFilters, int page, int size) {
            List<UserConfig> list = new ArrayList<>(store.values());
            return new ReportFormat<>((long) list.size(), list);
        }
    }
}
