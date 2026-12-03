package com.example.wikifeed.wikipedia.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MediaWikiQuery(
    Map<String, MediaWikiPage> pages,
    List<MediaWikiCategoryMember> categorymembers
) {
}
