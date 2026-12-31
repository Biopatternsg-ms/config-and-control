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

import com.biopatternsg.application.services.PipelineService;
import com.biopatternsg.application.usecase.RegenerateAlignedObjectsUseCase;
import com.biopatternsg.domain.enums.PipelineSteps;
import com.biopatternsg.domain.enums.Status;
import com.biopatternsg.domain.exceptions.UnprocessableEntityException;
import com.biopatternsg.domain.models.PipelineConfig;
import com.biopatternsg.domain.models.PipelineStatus;
import com.biopatternsg.domain.models.ReportFormat;
import com.biopatternsg.domain.port.out.TriggerKnowledgeBaseService;
import com.biopatternsg.domain.port.out.repositories.PipelineRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class RegenerateAlignedObjectsUseCaseTest {

    static class FakePipelineRepository implements PipelineRepository {
        PipelineConfig stored;

        @Override
        public PipelineConfig save(PipelineConfig pipelineConfig) {
            this.stored = pipelineConfig;
            return pipelineConfig;
        }

        @Override
        public PipelineConfig findById(String id) {
            return (stored != null && stored.getId().equals(id)) ? stored : null;
        }

        @Override
        public PipelineConfig findByName(String name) {
            return null;
        }

        @Override
        public PipelineConfig findByNameExists(String networkId, String name) {
            return null;
        }

        @Override
        public ReportFormat<PipelineConfig> findByFilters(PipelineConfig findPipeline, int page, int size) {
            return null;
        }

        @Override
        public List<PipelineConfig> findInProgressBySteps(List<PipelineSteps> steps) {
            return Collections.emptyList();
        }
    }

    static class FakePipelineService implements PipelineService {
        final List<PipelineSteps> resetSteps = new ArrayList<>();
        final List<Status> resetStatuses = new ArrayList<>();

        @Override
        public PipelineConfig updateStep(String id, PipelineSteps step, Status status) {
            resetSteps.add(step);
            resetStatuses.add(status);
            return PipelineConfig.builder().id(id).build();
        }

        @Override
        public PipelineConfig updateStep(String id, PipelineStatus statusUpdate) {
            return PipelineConfig.builder().id(id).build();
        }
    }

    static class FakeTriggerKnowledgeBaseService implements TriggerKnowledgeBaseService {
        final AtomicBoolean generateAlignedObjectsCalled = new AtomicBoolean(false);

        @Override
        public void executeBuildsPairs(PipelineConfig pipelineConfig) {
        }

        @Override
        public void executeSearchPubmedIds(PipelineConfig pipelineConfig) {
        }

        @Override
        public void executeSearchPubtator(PipelineConfig pipelineConfig) {
        }

        @Override
        public void executeBuildKnowledgeBase(PipelineConfig pipelineConfig) {
        }

        @Override
        public void executeGenerateAlignedObjects(PipelineConfig pipelineConfig) {
            generateAlignedObjectsCalled.set(true);
        }

        @Override
        public void executeFindRoles(PipelineConfig pipelineConfig) {
        }
    }

    private FakePipelineRepository pipelineRepository;
    private FakePipelineService pipelineService;
    private FakeTriggerKnowledgeBaseService triggerKnowledgeBaseService;
    private RegenerateAlignedObjectsUseCase useCase;

    @BeforeEach
    void setUp() {
        pipelineRepository = new FakePipelineRepository();
        pipelineService = new FakePipelineService();
        triggerKnowledgeBaseService = new FakeTriggerKnowledgeBaseService();
        useCase = new RegenerateAlignedObjectsUseCase(pipelineRepository, pipelineService, triggerKnowledgeBaseService);
    }

    @Test
    @DisplayName("execute should cascade reset 7 steps from UPDATE_ALIGNED_OBJECTS through INFER_PATHWAYS to PENDING and trigger aligned objects generation")
    void execute_resetsSevenStepsAndTriggersGeneration() {
        pipelineRepository.stored = PipelineConfig.builder().id("pipe-regen").build();

        useCase.execute("pipe-regen");

        assertEquals(List.of(
                PipelineSteps.UPDATE_ALIGNED_OBJECTS,
                PipelineSteps.CONFIGURE_KNOWLEDGE_BASE,
                PipelineSteps.FIND_ROLES,
                PipelineSteps.UPDATE_BIOLOGICAL_OBJECTS,
                PipelineSteps.CONFIGURE_INFERENCES,
                PipelineSteps.SELECT_CLOSING_OBJECTS,
                PipelineSteps.INFER_PATHWAYS
        ), pipelineService.resetSteps);
        assertTrue(pipelineService.resetStatuses.stream().allMatch(s -> s == Status.PENDING));
        assertTrue(triggerKnowledgeBaseService.generateAlignedObjectsCalled.get());
    }

    @Test
    @DisplayName("execute should throw UnprocessableEntityException when pipeline does not exist")
    void execute_pipelineNotFound_throwsException() {
        assertThrows(UnprocessableEntityException.class, () -> useCase.execute("missing-id"));
        assertTrue(pipelineService.resetSteps.isEmpty());
        assertFalse(triggerKnowledgeBaseService.generateAlignedObjectsCalled.get());
    }
}
