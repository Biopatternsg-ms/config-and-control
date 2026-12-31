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
package unit.services;

import com.biopatternsg.application.services.PipelineStepOrchestrator;
import com.biopatternsg.application.services.impl.PipelineStepOrchestratorImpl;
import com.biopatternsg.domain.enums.MicroService;
import com.biopatternsg.domain.enums.PipelineSteps;
import com.biopatternsg.domain.enums.Status;
import com.biopatternsg.domain.models.PipelineConfig;
import com.biopatternsg.domain.models.PipelineStatus;
import com.biopatternsg.domain.port.out.TriggerInferences;
import com.biopatternsg.domain.port.out.TriggerKnowledgeBaseService;
import com.biopatternsg.domain.port.out.repositories.BiologicalObjectRepository;
import com.biopatternsg.application.services.PipelineService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class PipelineStepOrchestratorTest {

    static class FakeTriggerInferences implements TriggerInferences {
        AtomicBoolean executeInferPathwaysCalled = new AtomicBoolean(false);
        AtomicReference<PipelineConfig> capturedConfig = new AtomicReference<>();

        @Override
        public void executeInferPathways(PipelineConfig pipelineConfig) {
            executeInferPathwaysCalled.set(true);
            capturedConfig.set(pipelineConfig);
        }
    }

    static class FakeTriggerKnowledgeBaseService implements TriggerKnowledgeBaseService {
        AtomicBoolean executeBuildsPairsCalled = new AtomicBoolean(false);
        AtomicBoolean executeSearchPubmedIdsCalled = new AtomicBoolean(false);
        AtomicBoolean executeSearchPubtatorCalled = new AtomicBoolean(false);
        AtomicBoolean executeBuildKnowledgeBaseCalled = new AtomicBoolean(false);
        AtomicBoolean executeGenerateAlignedObjectsCalled = new AtomicBoolean(false);
        AtomicBoolean executeFindRolesCalled = new AtomicBoolean(false);
        AtomicReference<PipelineConfig> capturedFindRolesConfig = new AtomicReference<>();
        boolean failFindRoles = false;

        @Override
        public void executeBuildsPairs(PipelineConfig pipelineConfig) {
            executeBuildsPairsCalled.set(true);
        }

        @Override
        public void executeSearchPubmedIds(PipelineConfig pipelineConfig) {
            executeSearchPubmedIdsCalled.set(true);
        }

        @Override
        public void executeSearchPubtator(PipelineConfig pipelineConfig) {
            executeSearchPubtatorCalled.set(true);
        }

        @Override
        public void executeBuildKnowledgeBase(PipelineConfig pipelineConfig) {
            executeBuildKnowledgeBaseCalled.set(true);
        }

        @Override
        public void executeGenerateAlignedObjects(PipelineConfig pipelineConfig) {
            executeGenerateAlignedObjectsCalled.set(true);
        }

        @Override
        public void executeFindRoles(PipelineConfig pipelineConfig) {
            executeFindRolesCalled.set(true);
            capturedFindRolesConfig.set(pipelineConfig);
            if (failFindRoles) {
                throw new RuntimeException("Knowledge Base Service findRoles failed");
            }
        }
    }

    static class FakeBiologicalObjectRepository implements BiologicalObjectRepository {
        AtomicBoolean launchConsoleCalled = new AtomicBoolean(false);
        AtomicReference<String> capturedUserId = new AtomicReference<>();

        @Override
        public String launch(PipelineConfig pipelineConfig) {
            return null;
        }

        @Override
        public String launchConsole(PipelineConfig pipelineConfig, String userId) {
            launchConsoleCalled.set(true);
            capturedUserId.set(userId);
            return "OK";
        }
    }

    static class StepRecord {
        final String id;
        final PipelineSteps step;
        final Status status;

        StepRecord(String id, PipelineSteps step, Status status) {
            this.id = id;
            this.step = step;
            this.status = status;
        }
    }

    static class FakePipelineService implements PipelineService {
        final List<StepRecord> stepRecords = new ArrayList<>();

        

        @Override
        public PipelineConfig updateStep(String id, PipelineSteps step, Status status) {
            stepRecords.add(new StepRecord(id, step, status));
            return PipelineConfig.builder().id(id).build();
        }

        @Override
        public PipelineConfig updateStep(String id, PipelineStatus statusUpdate) {
            stepRecords.add(new StepRecord(id, statusUpdate.getStep(), statusUpdate.getStatus()));
            return PipelineConfig.builder().id(id).build();
        }
    }

    private FakeTriggerInferences triggerInferences;
    private FakeTriggerKnowledgeBaseService triggerKnowledgeBaseService;
    private FakeBiologicalObjectRepository biologicalObjectRepository;
    private FakePipelineService pipelineService;
    private PipelineStepOrchestrator orchestrator;

    @BeforeEach
    void setUp() {
        triggerInferences = new FakeTriggerInferences();
        triggerKnowledgeBaseService = new FakeTriggerKnowledgeBaseService();
        biologicalObjectRepository = new FakeBiologicalObjectRepository();
        pipelineService = new FakePipelineService();

        orchestrator = new PipelineStepOrchestratorImpl(
                triggerKnowledgeBaseService,
                triggerInferences,
                biologicalObjectRepository,
                pipelineService
        );
    }

    @Test
    @DisplayName("When CONFIGURE_KNOWLEDGE_BASE completes, orchestrator resets downstream steps, sets FIND_ROLES IN_PROGRESS and triggers Knowledge Base Service executeFindRoles")
    void orchestrate_configureKnowledgeBase_resetsDownstreamAndTriggersFindRoles() {
        PipelineConfig config = PipelineConfig.builder().id("pipe-100").build();

        orchestrator.orchestrate(config, PipelineSteps.CONFIGURE_KNOWLEDGE_BASE);

        assertEquals(5, pipelineService.stepRecords.size());
        assertEquals(PipelineSteps.UPDATE_BIOLOGICAL_OBJECTS, pipelineService.stepRecords.get(0).step);
        assertEquals(Status.PENDING, pipelineService.stepRecords.get(0).status);
        assertEquals(PipelineSteps.CONFIGURE_INFERENCES, pipelineService.stepRecords.get(1).step);
        assertEquals(Status.PENDING, pipelineService.stepRecords.get(1).status);
        assertEquals(PipelineSteps.SELECT_CLOSING_OBJECTS, pipelineService.stepRecords.get(2).step);
        assertEquals(Status.PENDING, pipelineService.stepRecords.get(2).status);
        assertEquals(PipelineSteps.INFER_PATHWAYS, pipelineService.stepRecords.get(3).step);
        assertEquals(Status.PENDING, pipelineService.stepRecords.get(3).status);
        assertEquals(PipelineSteps.FIND_ROLES, pipelineService.stepRecords.get(4).step);
        assertEquals(Status.IN_PROGRESS, pipelineService.stepRecords.get(4).status);

        assertTrue(triggerKnowledgeBaseService.executeFindRolesCalled.get(),
                "executeFindRoles must be invoked on TriggerKnowledgeBaseService when CONFIGURE_KNOWLEDGE_BASE completes");
        assertEquals("pipe-100", triggerKnowledgeBaseService.capturedFindRolesConfig.get().getId());
    }

    @Test
    @DisplayName("When CONFIGURE_KNOWLEDGE_BASE completes and Knowledge Base Service executeFindRoles fails, FIND_ROLES is marked FAILED")
    void orchestrate_configureKnowledgeBase_findRolesFails_marksFailed() {
        triggerKnowledgeBaseService.failFindRoles = true;
        PipelineConfig config = PipelineConfig.builder().id("pipe-100-err").build();

        orchestrator.orchestrate(config, PipelineSteps.CONFIGURE_KNOWLEDGE_BASE);

        StepRecord lastRecord = pipelineService.stepRecords.get(pipelineService.stepRecords.size() - 1);
        assertEquals(PipelineSteps.FIND_ROLES, lastRecord.step);
        assertEquals(Status.FAILED, lastRecord.status);
    }

    @Test
    @DisplayName("When CONFIGURE_INFERENCES completes, orchestrator resets only INFER_PATHWAYS, sets SELECT_CLOSING_OBJECTS IN_PROGRESS and does NOT trigger findRoles")
    void orchestrate_configureInferences_resetsOnlyInferPathwaysAndDoesNotTriggerFindRoles() {
        PipelineConfig config = PipelineConfig.builder().id("pipe-100-inf").build();

        orchestrator.orchestrate(config, PipelineSteps.CONFIGURE_INFERENCES);

        assertEquals(2, pipelineService.stepRecords.size());
        assertEquals(PipelineSteps.INFER_PATHWAYS, pipelineService.stepRecords.get(0).step);
        assertEquals(Status.PENDING, pipelineService.stepRecords.get(0).status);
        assertEquals(PipelineSteps.SELECT_CLOSING_OBJECTS, pipelineService.stepRecords.get(1).step);
        assertEquals(Status.IN_PROGRESS, pipelineService.stepRecords.get(1).status);
        assertFalse(triggerKnowledgeBaseService.executeFindRolesCalled.get(),
                "executeFindRoles must NOT be invoked when CONFIGURE_INFERENCES completes");
    }

    @Test
    @DisplayName("When FIND_ROLES completes, orchestrator sets UPDATE_BIOLOGICAL_OBJECTS to IN_PROGRESS")
    void orchestrate_findRoles_setsUpdateBiologicalObjectsInProgress() {
        PipelineConfig config = PipelineConfig.builder().id("pipe-101").build();

        orchestrator.orchestrate(config, PipelineSteps.FIND_ROLES);

        assertEquals(1, pipelineService.stepRecords.size());
        StepRecord record = pipelineService.stepRecords.get(0);
        assertEquals("pipe-101", record.id);
        assertEquals(PipelineSteps.UPDATE_BIOLOGICAL_OBJECTS, record.step);
        assertEquals(Status.IN_PROGRESS, record.status);
    }

    @Test
    @DisplayName("When UPDATE_BIOLOGICAL_OBJECTS completes, orchestrator resets INFER_PATHWAYS and sets CONFIGURE_INFERENCES to IN_PROGRESS")
    void orchestrate_updateBiologicalObjects_resetsInferPathwaysAndSetsConfigureInferencesInProgress() {
        PipelineConfig config = PipelineConfig.builder().id("pipe-101-bio").build();

        orchestrator.orchestrate(config, PipelineSteps.UPDATE_BIOLOGICAL_OBJECTS);

        assertEquals(2, pipelineService.stepRecords.size());
        assertEquals(PipelineSteps.INFER_PATHWAYS, pipelineService.stepRecords.get(0).step);
        assertEquals(Status.PENDING, pipelineService.stepRecords.get(0).status);
        assertEquals(PipelineSteps.CONFIGURE_INFERENCES, pipelineService.stepRecords.get(1).step);
        assertEquals(Status.IN_PROGRESS, pipelineService.stepRecords.get(1).status);
    }

    @Test
    @DisplayName("When SELECT_CLOSING_OBJECTS completes, orchestrator handles it gracefully")
    void orchestrate_selectClosingObjects_handledGracefully() {
        PipelineConfig config = PipelineConfig.builder().id("pipe-101-closing").build();

        assertDoesNotThrow(() -> orchestrator.orchestrate(config, PipelineSteps.SELECT_CLOSING_OBJECTS));
    }

    @Test
    @DisplayName("When INFER_PATHWAYS completes, orchestrator handles it gracefully")
    void orchestrate_inferPathways_handledGracefully() {
        PipelineConfig config = PipelineConfig.builder().id("pipe-101-infer").build();

        assertDoesNotThrow(() -> orchestrator.orchestrate(config, PipelineSteps.INFER_PATHWAYS));
    }


    @Test
    @DisplayName("When GENERATE_ALIGNED_OBJECTS completes, orchestrator sets UPDATE_ALIGNED_OBJECTS to IN_PROGRESS")
    void orchestrate_generateAlignedObjects_setsUpdateAlignedInProgress() {
        PipelineConfig config = PipelineConfig.builder().id("pipe-102").build();

        orchestrator.orchestrate(config, PipelineSteps.GENERATE_ALIGNED_OBJECTS);

        assertEquals(1, pipelineService.stepRecords.size());
        StepRecord record = pipelineService.stepRecords.get(0);
        assertEquals("pipe-102", record.id);
        assertEquals(PipelineSteps.UPDATE_ALIGNED_OBJECTS, record.step);
        assertEquals(Status.IN_PROGRESS, record.status);
    }

    @Test
    @DisplayName("When UPDATE_ALIGNED_OBJECTS completes, orchestrator sets CONFIGURE_KNOWLEDGE_BASE to IN_PROGRESS")
    void orchestrate_updateAlignedObjects_setsConfigureKnowledgeBaseInProgress() {
        PipelineConfig config = PipelineConfig.builder().id("pipe-103").build();

        orchestrator.orchestrate(config, PipelineSteps.UPDATE_ALIGNED_OBJECTS);

        assertEquals(1, pipelineService.stepRecords.size());
        StepRecord record = pipelineService.stepRecords.get(0);
        assertEquals("pipe-103", record.id);
        assertEquals(PipelineSteps.CONFIGURE_KNOWLEDGE_BASE, record.step);
        assertEquals(Status.IN_PROGRESS, record.status);
    }

    @Test
    @DisplayName("resumePipeline with SEARCH_BIOLOGICAL_OBJECTS invokes biologicalObjectRepository.launchConsole")
    void resumePipeline_biologicalObjects_invokesLaunchConsole() {
        PipelineConfig config = PipelineConfig.builder().id("pipe-bio").step(PipelineSteps.TRANSCRIPTION_FACTOR).build();

        orchestrator.resumePipeline(config, "user-42", MicroService.SEARCH_BIOLOGICAL_OBJECTS);

        assertTrue(biologicalObjectRepository.launchConsoleCalled.get());
        assertEquals("user-42", biologicalObjectRepository.capturedUserId.get());
    }

    @Test
    @DisplayName("resumePipeline with KNOWLEDGE_BASE_SERVICE resolves predecessor step and orchestrates")
    void resumePipeline_knowledgeBaseService_resolvesPredecessorAndOrchestrates() {
        PipelineConfig config = PipelineConfig.builder().id("pipe-kb").step(PipelineSteps.SEARCH_PUBMED_IDS).build();

        orchestrator.resumePipeline(config, "user-42", MicroService.KNOWLEDGE_BASE_SERVICE);

        assertTrue(triggerKnowledgeBaseService.executeSearchPubmedIdsCalled.get());
    }

    @Test
    @DisplayName("resumePipeline with KNOWLEDGE_BASE_SERVICE for FIND_ROLES resolves CONFIGURE_KNOWLEDGE_BASE and triggers executeFindRoles")
    void resumePipeline_knowledgeBaseService_findRoles_resolvesConfigureKnowledgeBase() {
        PipelineConfig config = PipelineConfig.builder().id("pipe-kb-roles").step(PipelineSteps.FIND_ROLES).build();

        orchestrator.resumePipeline(config, "user-42", MicroService.KNOWLEDGE_BASE_SERVICE);

        assertTrue(triggerKnowledgeBaseService.executeFindRolesCalled.get());
        assertEquals("pipe-kb-roles", triggerKnowledgeBaseService.capturedFindRolesConfig.get().getId());
    }

    @Test
    @DisplayName("resumePipeline with unknown predecessor step throws IllegalStateException")
    void resumePipeline_unknownPredecessor_throwsException() {
        PipelineConfig config = PipelineConfig.builder().id("pipe-err").step(PipelineSteps.CONFIG).build();

        assertThrows(IllegalStateException.class, () ->
                orchestrator.resumePipeline(config, "user-42", MicroService.KNOWLEDGE_BASE_SERVICE)
        );
    }
}
