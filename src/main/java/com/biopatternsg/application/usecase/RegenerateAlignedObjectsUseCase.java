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

import com.biopatternsg.domain.enums.PipelineSteps;
import com.biopatternsg.domain.enums.Status;
import com.biopatternsg.domain.exceptions.UnprocessableEntityException;
import com.biopatternsg.domain.port.in.RegenerateAlignedObjects;
import com.biopatternsg.domain.port.out.TriggerKnowledgeBaseService;
import com.biopatternsg.domain.port.out.repositories.PipelineRepository;
import com.biopatternsg.application.services.PipelineService;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

@ApplicationScoped
@RequiredArgsConstructor
public class RegenerateAlignedObjectsUseCase implements RegenerateAlignedObjects {

    private final PipelineRepository pipelineRepository;
    private final PipelineService pipelineService;
    private final TriggerKnowledgeBaseService triggerKnowledgeBaseService;

    @Override
    public void execute(String pipelineId) {
        var pipeline = pipelineRepository.findById(pipelineId);
        if (pipeline == null) {
            throw new UnprocessableEntityException("The pipeline don't exists");
        }
        pipelineService.updateStep(pipelineId, PipelineSteps.UPDATE_ALIGNED_OBJECTS, Status.PENDING);
        pipelineService.updateStep(pipelineId, PipelineSteps.CONFIGURE_KNOWLEDGE_BASE, Status.PENDING);
        pipelineService.updateStep(pipelineId, PipelineSteps.FIND_ROLES, Status.PENDING);
        pipelineService.updateStep(pipelineId, PipelineSteps.UPDATE_BIOLOGICAL_OBJECTS, Status.PENDING);
        pipelineService.updateStep(pipelineId, PipelineSteps.CONFIGURE_INFERENCES, Status.PENDING);
        pipelineService.updateStep(pipelineId, PipelineSteps.SELECT_CLOSING_OBJECTS, Status.PENDING);
        pipelineService.updateStep(pipelineId, PipelineSteps.INFER_PATHWAYS, Status.PENDING);
        triggerKnowledgeBaseService.executeGenerateAlignedObjects(pipeline);
    }
}
