package com.example.wikifeed.feed.controller;

import com.example.wikifeed.feed.dto.FeedItem;
import com.example.wikifeed.feed.service.FeedPoolService;
import com.example.wikifeed.feed.service.SessionQueueService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/wikipedia")
public class FeedController {

    private final FeedPoolService feedPoolService;
    private final SessionQueueService sessionQueueService;

    @GetMapping("/feed")
    public List<FeedItem> getFeed(
        @RequestParam(required = false) List<String> tags,
        @RequestParam(defaultValue = "10") int count,
        @RequestParam(defaultValue = "en") String lang
    ) {
        return feedPoolService.getFeed(
            lang,
            tags != null ? tags : List.of(),
            count,
            true
        );
    }

    @GetMapping({"/next/{sessionKey}", "/next/{sessionKey}/{chunkSize}",
        "/next/{sessionKey}/{chunkSize}/{lang}"})
    public List<FeedItem> getNextChunk(
        @PathVariable String sessionKey,
        @PathVariable(required = false) Integer chunkSize,
        @PathVariable(required = false) String lang,
        @RequestParam(required = false) List<String> tags
    ) {
        int size = chunkSize != null ? chunkSize : 5;
        String language = lang != null && !lang.isBlank() ? lang : "en";
        return sessionQueueService.getNextChunk(
            language,
            tags != null ? tags : List.of(),
            sessionKey,
            size
        );
    }
}
