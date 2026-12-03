package com.example.wikifeed.wikipedia.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MediaWikiCategory(int ns, String title) {
}
