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

import com.biopatternsg.domain.models.PipelineConfig;
import com.biopatternsg.domain.models.pipeline_config.ExpertObjectConfig;
import com.biopatternsg.domain.port.out.TriggerKnowledgeBaseService;
import com.biopatternsg.infrastructure.adapters.mappers.PipelineMapper;
import com.biopatternsg.infrastructure.clients.KnowledgeBaseServiceRestClient;
import com.biopatternsg.infrastructure.dtos.BuildPairsRequest;
import com.biopatternsg.infrastructure.dtos.FindRolesRequest;
import com.biopatternsg.infrastructure.dtos.GenerateAlignedObjectsRequest;
import com.biopatternsg.infrastructure.dtos.GenerateKbRequest;
import com.biopatternsg.infrastructure.dtos.SearchPubmedIdsRequest;
import com.biopatternsg.infrastructure.dtos.SearchPubtatorRequest;
import com.biopatternsg.infrastructure.session.SessionUtil;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

@Slf4j
@ApplicationScoped
public class KnowledgeBaseServiceAdapter implements TriggerKnowledgeBaseService {

    private final KnowledgeBaseServiceRestClient knowledgeBaseServiceRestClient;
    private final SessionUtil sessionUtil;
    private static final int DEFAULT_LEVEL = 1;
    private static final int DEFAULT_RETMAX = 10;

    @Inject
    public KnowledgeBaseServiceAdapter(@RestClient KnowledgeBaseServiceRestClient knowledgeBaseServiceRestClient, SessionUtil sessionUtil) {
        this.knowledgeBaseServiceRestClient = knowledgeBaseServiceRestClient;
        this.sessionUtil = sessionUtil;
    }

    @Override
    public void executeBuildsPairs(PipelineConfig pipelineConfig) {
        int levels = pipelineConfig.getLevels() != null ? pipelineConfig.getLevels() : DEFAULT_LEVEL;
        BuildPairsRequest request = new BuildPairsRequest(
                pipelineConfig.getId(),
                pipelineConfig.isUseOnlyPrincipalName(),
                levels
        );
        try {
            String userId = sessionUtil.getUserId();
            knowledgeBaseServiceRestClient.buildPairs(request, userId);
            log.info("Knowledge Base Service API buildPairs called successfully for pipeline {}", pipelineConfig.getId());
        } catch (Exception e) {
            log.error("Error calling Knowledge Base Service API buildPairs for pipeline {}", pipelineConfig.getId(), e);
            throw e instanceof RuntimeException re ? re : new RuntimeException(e);
        }
    }

    @Override
    public void executeSearchPubmedIds(PipelineConfig pipelineConfig) {
        SearchPubmedIdsRequest request = new SearchPubmedIdsRequest(
                pipelineConfig.getId(),
                pipelineConfig.getRetMax() != 0 ? pipelineConfig.getRetMax() : DEFAULT_RETMAX
        );

        try {
            String userId = sessionUtil.getUserId();
            knowledgeBaseServiceRestClient.searchPubmedIds(request, userId);
            log.info("Knowledge Base Service API searchPubmedIds called successfully for pipeline {}", pipelineConfig.getId());
        } catch (Exception e) {
            log.error("Error calling Knowledge Base Service API searchPubmedIds for pipeline {}", pipelineConfig.getId(), e);
            throw e instanceof RuntimeException re ? re : new RuntimeException(e);
        }
    }

    @Override
    public void executeSearchPubtator(PipelineConfig pipelineConfig) {
        SearchPubtatorRequest request = new SearchPubtatorRequest(
                pipelineConfig.getId()
        );

        try {
            String userId = sessionUtil.getUserId();
            knowledgeBaseServiceRestClient.searchPubtator(request, userId);
            log.info("Knowledge Base Service API searchPubtator called successfully for pipeline {}", pipelineConfig.getId());
        } catch (Exception e) {
            log.error("Error calling Knowledge Base Service API searchPubtator for pipeline {}", pipelineConfig.getId(), e);
            throw e instanceof RuntimeException re ? re : new RuntimeException(e);
        }
    }

    @Override
    public void executeBuildKnowledgeBase(PipelineConfig pipelineConfig) {
        GenerateKbRequest request = new GenerateKbRequest(
                pipelineConfig.getId()
        );

        try {
            String userId = sessionUtil.getUserId();
            knowledgeBaseServiceRestClient.generateKb(request, userId);
            log.info("Knowledge Base Service API generateKb called successfully for pipeline {}", pipelineConfig.getId());
        } catch (Exception e) {
            log.error("Error calling Knowledge Base Service API generateKb for pipeline {}", pipelineConfig.getId(), e);
            throw e instanceof RuntimeException re ? re : new RuntimeException(e);
        }
    }

    @Override
    public void executeGenerateAlignedObjects(PipelineConfig pipelineConfig) {
        List<ExpertObjectConfig> expertObjects = (pipelineConfig.getAlignedExpertObjects() != null && !pipelineConfig.getAlignedExpertObjects().isEmpty())
                ? PipelineMapper.symbolsToExpertObjects(pipelineConfig.getAlignedExpertObjects())
                : pipelineConfig.getExpertObjects();

        GenerateAlignedObjectsRequest request = new GenerateAlignedObjectsRequest(
                pipelineConfig.getId(),
                expertObjects
        );

        try {
            String userId = sessionUtil.getUserId();
            knowledgeBaseServiceRestClient.generateAlignedObjects(request, userId);
            log.info("Knowledge Base Service API generateAlignedObjects called successfully for pipeline {}", pipelineConfig.getId());
        } catch (Exception e) {
            log.error("Error calling Knowledge Base Service API generateAlignedObjects for pipeline {}", pipelineConfig.getId(), e);
            throw e instanceof RuntimeException re ? re : new RuntimeException(e);
        }
    }

    @Override
    public void executeFindRoles(PipelineConfig pipelineConfig) {
        String userId = resolveSessionUserId(pipelineConfig.getId());
        if (userId == null || userId.isBlank()) {
            log.error("Cannot trigger FIND_ROLES for pipeline {}: userId is missing or empty in session context", pipelineConfig.getId());
            throw new IllegalStateException("userId is missing or empty in session context for pipeline " + pipelineConfig.getId());
        }

        List<String> alignedObjects = resolveAlignedObjects(pipelineConfig);

        log.info("Triggering FIND_ROLES in Knowledge Base Service for pipeline {} with {} aligned objects: {}",
                pipelineConfig.getId(), alignedObjects.size(), alignedObjects);

        FindRolesRequest request = new FindRolesRequest(
                pipelineConfig.getId(),
                alignedObjects
        );

        try {
            knowledgeBaseServiceRestClient.findRoles(request, userId);
            log.info("Knowledge Base Service API findRoles called successfully for pipeline {}", pipelineConfig.getId());
        } catch (Exception e) {
            log.error("Error calling Knowledge Base Service API findRoles for pipeline {}", pipelineConfig.getId(), e);
            throw e instanceof RuntimeException re ? re : new RuntimeException(e);
        }
    }

    private String resolveSessionUserId(String pipelineId) {
        try {
            if (sessionUtil != null && sessionUtil.getContext() != null && sessionUtil.getContext().containsKey("x-user-id")) {
                return sessionUtil.getUserId();
            }
        } catch (Exception e) {
            log.warn("Could not retrieve userId from sessionUtil for pipeline {}: {}", pipelineId, e.getMessage());
        }
        return null;
    }

    private List<String> resolveAlignedObjects(PipelineConfig pipelineConfig) {
        List<String> alignedObjects = pipelineConfig.getAlignedExpertObjects();
        if (alignedObjects != null && !alignedObjects.isEmpty()) {
            return alignedObjects;
        }
        if (pipelineConfig.getExpertObjects() == null) {
            return Collections.emptyList();
        }
        return pipelineConfig.getExpertObjects().stream()
                .map(ExpertObjectConfig::getSymbol)
                .filter(Objects::nonNull)
                .toList();
    }
}
