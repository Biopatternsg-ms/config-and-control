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
package com.biopatternsg.infrastructure.clients;

import com.biopatternsg.infrastructure.dtos.BuildPairsRequest;
import com.biopatternsg.infrastructure.dtos.FindRolesRequest;
import com.biopatternsg.infrastructure.dtos.GenerateKbRequest;
import com.biopatternsg.infrastructure.dtos.SearchPubmedIdsRequest;
import com.biopatternsg.infrastructure.dtos.SearchPubtatorRequest;
import com.biopatternsg.infrastructure.dtos.GenerateAlignedObjectsRequest;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

@RegisterRestClient(configKey = "knowledge-base-service-api")
public interface KnowledgeBaseServiceRestClient {

    @POST
    @Path("/knowledge-base/build-pairs")
    void buildPairs(BuildPairsRequest request, @HeaderParam("x-user-id") String userId);

    @POST
    @Path("/knowledge-base/search-pubmed-ids-by-pairs")
    void searchPubmedIds(SearchPubmedIdsRequest request, @HeaderParam("x-user-id") String userId);

    @POST
    @Path("/knowledge-base/search-pubtator-by-pmids")
    void searchPubtator(SearchPubtatorRequest request, @HeaderParam("x-user-id") String userId);

    @POST
    @Path("/knowledge-base/generate-kb")
    void generateKb(GenerateKbRequest request, @HeaderParam("x-user-id") String userId);

    @POST
    @Path("/knowledge-base/generate-aligned-objects")
    void generateAlignedObjects(GenerateAlignedObjectsRequest request, @HeaderParam("x-user-id") String userId);

    @POST
    @Path("/knowledge-base/find-roles")
    void findRoles(FindRolesRequest request, @HeaderParam("x-user-id") String userId);
}
