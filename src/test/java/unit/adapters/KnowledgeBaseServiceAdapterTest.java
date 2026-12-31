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

import com.biopatternsg.domain.models.PipelineConfig;
import com.biopatternsg.domain.models.pipeline_config.ExpertObjectConfig;
import com.biopatternsg.infrastructure.adapters.out.repositories.KnowledgeBaseServiceAdapter;
import com.biopatternsg.infrastructure.clients.KnowledgeBaseServiceRestClient;
import com.biopatternsg.infrastructure.dtos.BuildPairsRequest;
import com.biopatternsg.infrastructure.dtos.FindRolesRequest;
import com.biopatternsg.infrastructure.dtos.GenerateAlignedObjectsRequest;
import com.biopatternsg.infrastructure.dtos.GenerateKbRequest;
import com.biopatternsg.infrastructure.dtos.SearchPubmedIdsRequest;
import com.biopatternsg.infrastructure.dtos.SearchPubtatorRequest;
import com.biopatternsg.infrastructure.session.SessionUtil;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.MultivaluedMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class KnowledgeBaseServiceAdapterTest {

    static class FakeKnowledgeBaseServiceRestClient implements KnowledgeBaseServiceRestClient {
        final AtomicBoolean findRolesCalled = new AtomicBoolean(false);
        final AtomicReference<FindRolesRequest> capturedFindRolesRequest = new AtomicReference<>();
        final AtomicReference<String> capturedUserId = new AtomicReference<>();
        boolean shouldThrow = false;

        @Override
        public void buildPairs(BuildPairsRequest request, String userId) {
        }

        @Override
        public void searchPubmedIds(SearchPubmedIdsRequest request, String userId) {
        }

        @Override
        public void searchPubtator(SearchPubtatorRequest request, String userId) {
        }

        @Override
        public void generateKb(GenerateKbRequest request, String userId) {
        }

        @Override
        public void generateAlignedObjects(GenerateAlignedObjectsRequest request, String userId) {
        }

        @Override
        public void findRoles(FindRolesRequest request, String userId) {
            findRolesCalled.set(true);
            capturedFindRolesRequest.set(request);
            capturedUserId.set(userId);
            if (shouldThrow) {
                throw new RuntimeException("Knowledge Base Service microservice error");
            }
        }
    }

    private FakeKnowledgeBaseServiceRestClient restClient;
    private SessionUtil sessionUtil;
    private KnowledgeBaseServiceAdapter adapter;

    @BeforeEach
    void setUp() {
        restClient = new FakeKnowledgeBaseServiceRestClient();
        sessionUtil = new SessionUtil();
        MultivaluedMap<String, String> headers = new MultivaluedHashMap<>();
        headers.putSingle("x-user-id", "test-user-123");
        sessionUtil.setContext(headers);

        adapter = new KnowledgeBaseServiceAdapter(restClient, sessionUtil);
    }

    @Test
    @DisplayName("executeFindRoles should invoke KnowledgeBaseServiceRestClient.findRoles with pipelineId, alignedObjects and x-user-id")
    void executeFindRoles_callsKnowledgeBaseServiceRestClient() {
        PipelineConfig config = PipelineConfig.builder()
                .id("pipe-1")
                .alignedExpertObjects(List.of("CYP7A1", "FXR"))
                .build();

        adapter.executeFindRoles(config);

        assertTrue(restClient.findRolesCalled.get());
        assertEquals("pipe-1", restClient.capturedFindRolesRequest.get().pipelineId());
        assertEquals(List.of("CYP7A1", "FXR"), restClient.capturedFindRolesRequest.get().alignedObjects());
        assertEquals("test-user-123", restClient.capturedUserId.get());
    }

    @Test
    @DisplayName("executeFindRoles should fall back to expertObjects symbols when alignedExpertObjects is null or empty")
    void executeFindRoles_fallsBackToExpertObjects() {
        ExpertObjectConfig eo1 = new ExpertObjectConfig();
        eo1.setSymbol("IL6");
        ExpertObjectConfig eo2 = new ExpertObjectConfig();
        eo2.setSymbol("TNF");

        PipelineConfig config = PipelineConfig.builder()
                .id("pipe-fallback")
                .alignedExpertObjects(null)
                .expertObjects(List.of(eo1, eo2))
                .build();

        adapter.executeFindRoles(config);

        assertTrue(restClient.findRolesCalled.get());
        assertEquals(List.of("IL6", "TNF"), restClient.capturedFindRolesRequest.get().alignedObjects());
    }

    @Test
    @DisplayName("executeFindRoles should throw IllegalStateException when x-user-id is missing or blank")
    void executeFindRoles_missingOrBlankUserId_throwsException() {
        sessionUtil.setContext(new MultivaluedHashMap<>());
        PipelineConfig config = PipelineConfig.builder()
                .id("pipe-no-user")
                .alignedExpertObjects(List.of("CYP7A1"))
                .build();

        assertThrows(IllegalStateException.class, () -> adapter.executeFindRoles(config));
        assertFalse(restClient.findRolesCalled.get());

        MultivaluedMap<String, String> blankHeaders = new MultivaluedHashMap<>();
        blankHeaders.putSingle("x-user-id", "   ");
        sessionUtil.setContext(blankHeaders);

        assertThrows(IllegalStateException.class, () -> adapter.executeFindRoles(config));
        assertFalse(restClient.findRolesCalled.get());
    }

    @Test
    @DisplayName("executeFindRoles should propagate runtime exception when Knowledge Base Service REST client fails")
    void executeFindRoles_restClientFails_propagatesException() {
        restClient.shouldThrow = true;
        PipelineConfig config = PipelineConfig.builder()
                .id("pipe-err")
                .alignedExpertObjects(List.of("TP53"))
                .build();

        assertThrows(RuntimeException.class, () -> adapter.executeFindRoles(config));
    }
}
