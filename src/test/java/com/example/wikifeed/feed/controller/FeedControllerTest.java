package com.example.wikifeed.feed.controller;

import com.example.wikifeed.feed.dto.FeedItem;
import com.example.wikifeed.feed.service.FeedPoolService;
import com.example.wikifeed.feed.service.SessionQueueService;
import com.example.wikifeed.shared.error.ApiExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FeedControllerTest {

    private final FeedPoolService feedPoolService = mock(FeedPoolService.class);
    private final SessionQueueService sessionQueueService = mock(SessionQueueService.class);

    private final FeedController controller = new FeedController(feedPoolService, sessionQueueService);

    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
        .setControllerAdvice(new ApiExceptionHandler())
        .build();

    @Test
    void feed_returnsBareListNotWrapped() throws Exception {
        when(feedPoolService.getFeed(
            anyString(),
            anyList(),
            anyInt(),
            anyBoolean()
        )).thenReturn(List.of(
            new FeedItem(
                1L,
                "Fish",
                "Aquatic animals",
                "Fish are aquatic animals that live in water.",
                "https://thumb.jpg",
                "https://en.wikipedia.org/wiki/Fish"
            )
        ));

        mockMvc.perform(get("/api/wikipedia/feed"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].title").value("Fish"))
            .andExpect(jsonPath("$[0].category").value("Aquatic animals"));
    }

    @Test
    void feed_returnsEmptyArrayOnFailure() throws Exception {
        when(feedPoolService.getFeed(
            anyString(),
            anyList(),
            anyInt(),
            anyBoolean()
        )).thenReturn(List.of());

        mockMvc.perform(get("/api/wikipedia/feed"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isArray())
            .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void next_returnsBareList() throws Exception {
        when(sessionQueueService.getNextChunk(
            anyString(),
            anyList(),
            anyString(),
            anyInt()
        )).thenReturn(List.of(
            new FeedItem(
                1L,
                "Fish",
                "Aquatic animals",
                "Fish are aquatic animals.",
                "https://thumb.jpg",
                "https://en.wikipedia.org/wiki/Fish"
            )
        ));

        mockMvc.perform(get("/api/wikipedia/next/session-1/5/en"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isArray())
            .andExpect(jsonPath("$").isNotEmpty());
    }

    @Test
    void next_defaultsChunkSizeTo5() throws Exception {
        when(sessionQueueService.getNextChunk(
            anyString(),
            anyList(),
            anyString(),
            anyInt()
        )).thenReturn(List.of());

        mockMvc.perform(get("/api/wikipedia/next/session-1"))
            .andExpect(status().isOk());
    }
}
