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
package com.biopatternsg.application.usecase;

import com.biopatternsg.domain.exceptions.UnprocessableEntityException;
import com.biopatternsg.domain.models.ReportFormat;
import com.biopatternsg.domain.models.UserConfig;
import com.biopatternsg.domain.port.in.UserManagement;
import com.biopatternsg.domain.port.out.repositories.KeycloakRepository;
import com.biopatternsg.domain.port.out.repositories.UserRepository;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@ApplicationScoped
@RequiredArgsConstructor
public class UserManagementUseCase implements UserManagement {

    private final UserRepository userRepository;
    private final KeycloakRepository keycloakRepository;

    @Override
    public void register(UserConfig userConfig) {

        String userId = keycloakRepository.register(userConfig);
        if (!hasValidId(userId)) {
            throw new IllegalArgumentException("Keycloak user id must not be null or blank");
        }
        userConfig.setId(userId);
        ensureCreatedAt(userConfig);
        userRepository.create(userConfig);

        keycloakRepository.sendEmail(userId, List.of("VERIFY_EMAIL"));
    }

    @Override
    public void syncUsers() {
        var keycloakList = keycloakRepository.listUsers(UserConfig.builder().build());
        var apiRestList = userRepository.list(UserConfig.builder().build(), 0, 0).list();

        Set<String> existingIds = apiRestList.stream()
                .map(UserConfig::getId)
                .filter(this::hasValidId)
                .collect(Collectors.toSet());

        for (UserConfig keycloakUser : keycloakList) {
            syncMissingUser(keycloakUser, existingIds);
        }
    }

    @Override
    public ReportFormat<UserConfig> listUsers(UserConfig filters, int page, int size) {
        return userRepository.list(filters, page, size);
    }

    @Override
    public void recoveryPassword(String email) {
        var user = userRepository.find(email);
        if (user != null) {
            keycloakRepository.sendEmail(user.getId(), List.of("UPDATE_PASSWORD"));
        }
    }

    @Override
    public UserConfig updateStatus(String id, boolean enabled) {

        var user = userRepository.findById(id);
        if (user == null) {
            throw new UnprocessableEntityException("The user doesn't exist");
        }

        user.setEnabled(enabled);
        keycloakRepository.updateEnabled(user.getId(), enabled);
        userRepository.update(user);

        return user;
    }

    @Override
    public void processEmailVerification(String keycloakId) {

        log.info("Processing email verification in database for keycloakId: {}", keycloakId);
        var user = findUserByIdOrUsername(keycloakId);
        if (user != null) {
            user.setEnabled(true);
            userRepository.update(user);
            log.info("User {} (keycloakId: {}) successfully marked as enabled", user.getUsername(), user.getId());
        } else {
            log.warn("No user found in database with keycloakId: {}", keycloakId);
        }
    }

    private void syncMissingUser(UserConfig keycloakUser, Set<String> existingIds) {
        if (keycloakUser == null || !hasValidId(keycloakUser.getId()) || existingIds.contains(keycloakUser.getId())) {
            return;
        }
        ensureCreatedAt(keycloakUser);
        userRepository.create(keycloakUser);
        existingIds.add(keycloakUser.getId());
    }

    private UserConfig findUserByIdOrUsername(String identifier) {
        var user = userRepository.findById(identifier);
        if (user == null) {
            user = userRepository.find(identifier);
        }
        return user;
    }

    private void ensureCreatedAt(UserConfig userConfig) {
        if (userConfig.getCreatedAt() <= 0) {
            userConfig.setCreatedAt((int) Instant.now().getEpochSecond());
        }
    }

    private boolean hasValidId(String id) {
        return id != null && !id.isBlank();
    }
}
