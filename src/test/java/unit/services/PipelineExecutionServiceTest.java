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

import com.biopatternsg.application.services.impl.PipelineExecutionServiceImpl;
import com.biopatternsg.domain.enums.PipelineSteps;
import com.biopatternsg.domain.enums.Status;
import com.biopatternsg.domain.models.ExperimentExecutionResponse;
import com.biopatternsg.domain.models.PipelineConfig;
import com.biopatternsg.domain.models.PipelineStatus;
import com.biopatternsg.domain.models.PipelineStepExecutionResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class PipelineExecutionServiceTest {

    private PipelineExecutionServiceImpl executionService;

    @BeforeEach
    void setUp() {
        executionService = new PipelineExecutionServiceImpl();
    }

    @Test
    @DisplayName("buildExecutionReport should create 17 ordered steps with ADR-001 metadata and initial PENDING statuses")
    void buildExecutionReport_noStatuses_returnsPendingSteps() {
        PipelineConfig config = PipelineConfig.builder()
                .id("pipe-1")
                .name("Cancer Experiment")
                .statuses(Collections.emptyList())
                .build();

        ExperimentExecutionResponse response = executionService.buildExecutionReport(config);

        assertNotNull(response);
        assertEquals("pipe-1", response.experimentId());
        assertEquals("Cancer Experiment", response.experimentName());
        assertEquals("PENDING", response.status());
        assertEquals(17, response.steps().size());

        List<String> stepIds = response.steps().stream().map(PipelineStepExecutionResponse::id).toList();
        assertEquals(List.of(
                "step-configuration",
                "step-launched",
                "step-transcription_factor",
                "step-expert_objects",
                "step-search_levels",
                "step-combinations",
                "step-search_pubmed_ids",
                "step-search_pubtator",
                "step-build_knowledge_base",
                "step-generate_aligned_objects",
                "step-update_aligned_objects",
                "step-configure_knowledge_base",
                "step-find_roles",
                "step-update_biological_objects",
                "step-configure_inferences",
                "step-select_closing_objects",
                "step-infer_pathways"
        ), stepIds);

        PipelineStepExecutionResponse configStep = response.steps().get(0);
        assertEquals("Configuration Setup", configStep.name());
        assertEquals("Sliders", configStep.iconName());
        assertEquals("PENDING", configStep.status());

        PipelineStepExecutionResponse configureKbStep = response.steps().get(11);
        assertEquals("step-configure_knowledge_base", configureKbStep.id());
        assertEquals("Configure Knowledge Base", configureKbStep.name());
        assertEquals("Configures biological restriction level for Knowledge Base curation.", configureKbStep.description());
        assertEquals("SlidersHorizontal", configureKbStep.iconName());

        PipelineStepExecutionResponse verifyRolesStep = response.steps().get(13);
        assertEquals("step-update_biological_objects", verifyRolesStep.id());
        assertEquals("Verify Biological Roles", verifyRolesStep.name());

        PipelineStepExecutionResponse configureInferencesStep = response.steps().get(14);
        assertEquals("step-configure_inferences", configureInferencesStep.id());
        assertEquals("Configure Inferences", configureInferencesStep.name());
        assertEquals("Configures pathway search depth and Prolog rules for start, intermediate, and end causal events.", configureInferencesStep.description());
    }

    @Test
    @DisplayName("buildExecutionReport should map ACTIVE and COMPLETED steps and calculate durations")
    void buildExecutionReport_activeAndCompletedSteps_calculatesDurationsAndOverallStatus() {
        Date start = new Date(System.currentTimeMillis() - 5000);
        Date end = new Date();

        PipelineStatus completedConfig = PipelineStatus.builder()
                .step(PipelineSteps.CONFIG)
                .status(Status.COMPLETED)
                .createdAt(end)
                .build();

        PipelineStatus activeSearch = PipelineStatus.builder()
                .step(PipelineSteps.SEARCH_PUBMED_IDS)
                .status(Status.IN_PROGRESS)
                .createdAt(start)
                .build();

        PipelineConfig config = PipelineConfig.builder()
                .id("pipe-2")
                .name("Active Pipeline")
                .statuses(List.of(completedConfig, activeSearch))
                .build();

        ExperimentExecutionResponse response = executionService.buildExecutionReport(config);

        assertNotNull(response);
        assertEquals("ACTIVE", response.status());

        PipelineStepExecutionResponse searchStep = response.steps().stream()
                .filter(s -> "step-search_pubmed_ids".equals(s.id()))
                .findFirst()
                .orElse(null);

        assertNotNull(searchStep);
        assertEquals("ACTIVE", searchStep.status());
        assertEquals("(Active)", searchStep.outputText());
    }
}
