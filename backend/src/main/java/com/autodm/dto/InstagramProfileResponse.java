package com.autodm.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record InstagramProfileResponse(

        @JsonProperty("user_id")
        String userId,

        @JsonProperty("username")
        String username

) {}