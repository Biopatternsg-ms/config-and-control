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
package com.biopatternsg.infrastructure.dtos.keycloak;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;

import java.util.List;

@Builder
public record UserKeycloakResponse(

        @JsonProperty("id")
        String id,
        @JsonProperty("username")
        String username,
        @JsonProperty("firstName")
        String firstName,
        @JsonProperty("lastName")
        String lastName,
        @JsonProperty("enabled")
        boolean enabled,
        @JsonProperty("createdTimestamp")
        Long createdTimestamp,
        @JsonProperty("totp")
        boolean totp,
        @JsonProperty("emailVerified")
        boolean emailVerified,
        @JsonProperty("disableableCredentialTypes")
        List<String> disableableCredentialTypes,
        @JsonProperty("requiredActions")
        List<String> requiredActions
) {
}
