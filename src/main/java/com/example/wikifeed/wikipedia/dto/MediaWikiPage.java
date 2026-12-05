package com.example.wikifeed.wikipedia.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MediaWikiPage(
    Long pageid,
    String title,
    String extract,
    String fullurl,
    MediaWikiThumbnail thumbnail,
    List<MediaWikiCategory> categories,
    String missing
) {
}
