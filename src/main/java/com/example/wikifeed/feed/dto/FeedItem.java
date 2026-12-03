package com.example.wikifeed.feed.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FeedItem(
    long id,
    String title,
    @JsonInclude(JsonInclude.Include.ALWAYS) String category,
    String extract,
    @JsonInclude(JsonInclude.Include.ALWAYS) String thumbnail,
    @JsonInclude(JsonInclude.Include.ALWAYS) String url
) {
}
