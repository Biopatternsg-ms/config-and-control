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
package com.biopatternsg.infrastructure.adapters.out.repositories;

import com.biopatternsg.domain.models.ReportFormat;
import com.biopatternsg.domain.models.UserConfig;
import com.biopatternsg.domain.port.out.repositories.UserRepository;
import com.biopatternsg.infrastructure.adapters.mappers.UserMapper;
import com.biopatternsg.infrastructure.mongo_db.collections.UserCollection;
import com.biopatternsg.infrastructure.mongo_db.repositories.UserRepositoryDB;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

import java.time.Instant;

@ApplicationScoped
@RequiredArgsConstructor
public class UserRepositoryAdapter implements UserRepository {

    private final UserRepositoryDB userRepositoryDB;

    @Override
    public void create(UserConfig userConfig) {
        requireValidId(userConfig);
        if (userConfig.getCreatedAt() <= 0) {
            userConfig.setCreatedAt((int) Instant.now().getEpochSecond());
        }
        UserCollection userCollection = UserMapper.modelToCollection(userConfig);
        userRepositoryDB.persistOrUpdate(userCollection);
    }

    @Override
    public UserConfig find(String username) {
        var userCollection = userRepositoryDB.findUsername(username);
        return UserMapper.collectionToModel(userCollection);
    }

    @Override
    public UserConfig findById(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        var userCollection = userRepositoryDB.findById(id);
        return UserMapper.collectionToModel(userCollection);
    }

    @Override
    public void update(UserConfig userConfig) {
        requireValidId(userConfig);
        UserCollection userCollection = UserMapper.modelToCollection(userConfig);
        userRepositoryDB.persistOrUpdate(userCollection);
    }

    @Override
    public ReportFormat<UserConfig> list(UserConfig filters, int page, int size) {
        var reportCollection = userRepositoryDB.findByFilters(filters, page, size);
        return UserMapper.toDomainReport(reportCollection);
    }

    private void requireValidId(UserConfig userConfig) {
        if (userConfig == null || userConfig.getId() == null || userConfig.getId().isBlank()) {
            throw new IllegalArgumentException("User id (Keycloak ID) must not be null or blank");
        }
    }
}
