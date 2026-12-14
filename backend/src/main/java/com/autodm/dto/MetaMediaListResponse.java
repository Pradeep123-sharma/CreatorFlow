package com.autodm.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MetaMediaListResponse(
        List<MetaMediaItem> data,
        Paging paging
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MetaMediaItem(
            String id,
            String caption,
            @JsonProperty("media_type")
            String mediaType,
            @JsonProperty("media_product_type")
            String mediaProductType,
            @JsonProperty("media_url")
            String mediaUrl,
            @JsonProperty("thumbnail_url")
            String thumbnailUrl,
            String permalink,
            String timestamp,
            String username
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Paging(
            Cursors cursors,
            String next,
            String previous
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Cursors(
            String before,
            String after
    ) {
    }
}
