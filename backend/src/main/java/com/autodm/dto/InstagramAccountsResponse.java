
package com.autodm.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record InstagramAccountsResponse(

        List<InstagramProfileResponse> data

) {}
