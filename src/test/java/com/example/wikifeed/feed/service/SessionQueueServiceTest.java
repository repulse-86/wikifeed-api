package com.example.wikifeed.feed.service;

import com.example.wikifeed.shared.cache.CacheKeys;
import com.example.wikifeed.wikipedia.client.WikipediaClient;
import com.example.wikifeed.feed.dto.FeedItem;
import com.example.wikifeed.wikipedia.dto.MediaWikiPage;
import com.example.wikifeed.wikipedia.dto.MediaWikiThumbnail;
import com.example.wikifeed.feed.model.SessionQueue;
import com.example.wikifeed.feed.service.FeedMapper;
import com.example.wikifeed.feed.service.FeedPoolService;
import com.example.wikifeed.feed.service.SessionQueueService;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Cache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SessionQueueServiceTest {

    @Mock
    private FeedPoolService feedPoolService;

    @Mock
    private WikipediaClient wikipediaClient;

    @Mock
    private FeedMapper feedMapper;

    private Cache<String, SessionQueue> sessionCache;
    private SessionQueueService service;

    @BeforeEach
    void setUp() {
        sessionCache = Caffeine.newBuilder().build();
        service = new SessionQueueService(
            feedPoolService,
            wikipediaClient,
            feedMapper,
            sessionCache
        );
    }

    @Test
    void getNextChunk_returns20DifferentArticlesAcross4Chunks() {
        List<FeedItem> poolItems = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            poolItems.add(new FeedItem(
                (long) i,
                "Article " + i,
                "Category",
                "Extract for article " + i + " that is long enough to be usable.",
                null,
                "https://en.wikipedia.org/wiki/Article" + i
            ));
        }
        when(feedPoolService.getFeed(
            ArgumentMatchers.anyString(),
            ArgumentMatchers.anyList(),
            ArgumentMatchers.anyInt(),
            ArgumentMatchers.anyBoolean()))
            .thenReturn(poolItems);

        List<FeedItem> chunk1 = service.getNextChunk(
            "en",
            null,
            "session-1",
            5
        );
        List<FeedItem> chunk2 = service.getNextChunk(
            "en",
            null,
            "session-1",
            5
        );
        List<FeedItem> chunk3 = service.getNextChunk(
            "en",
            null,
            "session-1",
            5
        );
        List<FeedItem> chunk4 = service.getNextChunk(
            "en",
            null,
            "session-1",
            5
        );

        assertThat(chunk1).hasSize(5);
        assertThat(chunk2).hasSize(5);
        assertThat(chunk3).hasSize(5);
        assertThat(chunk4).hasSize(5);

        List<FeedItem> all = new ArrayList<>();
        all.addAll(chunk1);
        all.addAll(chunk2);
        all.addAll(chunk3);
        all.addAll(chunk4);

        assertThat(all).extracting(FeedItem::id).containsExactly(1L, 2L, 3L, 4L, 5L,
            6L, 7L, 8L, 9L, 10L,
            11L, 12L, 13L, 14L, 15L,
            16L, 17L, 18L, 19L, 20L);
    }

    @Test
    void getNextChunk_concurrentAccessOnSameSessionNeverRepeats() throws Exception {
        List<FeedItem> allPoolItems = new ArrayList<>();
        for (int i = 1; i <= 40; i++) {
            allPoolItems.add(new FeedItem(
                (long) i,
                "Article " + i,
                "Category",
                "Extract for article " + i + " that is long enough to be usable.",
                null,
                "https://en.wikipedia.org/wiki/Article" + i
            ));
        }
        AtomicInteger nextIndex = new AtomicInteger(0);
        when(feedPoolService.getFeed(
            ArgumentMatchers.anyString(),
            ArgumentMatchers.anyList(),
            ArgumentMatchers.anyInt(),
            ArgumentMatchers.anyBoolean()))
            .thenAnswer(inv -> {
                int count = inv.getArgument(2);
                int start = nextIndex.getAndAdd(count);
                int end = Math.min(start + count, allPoolItems.size());
                if (start >= allPoolItems.size()) {
                    return List.of();
                }
                return allPoolItems.subList(start, end);
            });

        int threads = 10;
        CountDownLatch latch = new CountDownLatch(threads);
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        List<List<FeedItem>> results = Collections.synchronizedList(new ArrayList<>());

        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    results.add(service.getNextChunk(
                        "en",
                        null,
                        "shared-session",
                        4
                    ));
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        List<Long> allIds = new ArrayList<>();
        for (List<FeedItem> chunk : results) {
            for (FeedItem item : chunk) {
                allIds.add(item.id());
            }
        }

        assertThat(allIds).hasSize((int) allIds.stream().distinct().count());
    }

    @Test
    void getNextChunk_fallsBackToRandomPagesWhenCategoryIsExhausted() {
        when(feedPoolService.getFeed(
            ArgumentMatchers.anyString(),
            ArgumentMatchers.anyList(),
            ArgumentMatchers.anyInt(),
            ArgumentMatchers.anyBoolean())).thenReturn(List.of());
        when(wikipediaClient.sampleCategoryMembers(
            ArgumentMatchers.anyString(),
            ArgumentMatchers.anyString(),
            ArgumentMatchers.anyInt())).thenReturn(List.of());
        when(wikipediaClient.randomPages(
            ArgumentMatchers.anyString(),
            ArgumentMatchers.anyInt())).thenReturn(List.of("Fresh"));

        MediaWikiPage page = new MediaWikiPage(
            42L,
            "Fresh",
            "Fresh extract that is long enough to be a usable feed item in the WikiFeed test suite and pass the page rules.",
            "https://en.wikipedia.org/wiki/Fresh",
            null,
            List.of(),
            null
        );
        when(wikipediaClient.pagesByTitles(
            ArgumentMatchers.anyString(),
            ArgumentMatchers.anyList())).thenReturn(Map.of("42", page));
        FeedItem item = FeedMapper.map(page, null);

        List<FeedItem> result = service.getNextChunk(
            "en",
            List.of("Tiny Category"),
            "session-1",
            5
        );

        assertThat(result).containsExactly(item);
    }

    @Test
    void getNextChunk_returnsEmptyWhenNoItemsAvailable() {
        when(feedPoolService.getFeed(
            ArgumentMatchers.anyString(),
            ArgumentMatchers.anyList(),
            ArgumentMatchers.anyInt(),
            ArgumentMatchers.anyBoolean())).thenReturn(List.of());
        when(wikipediaClient.randomPages(ArgumentMatchers.anyString(), ArgumentMatchers.anyInt())).thenReturn(List.of());

        List<FeedItem> result = service.getNextChunk(
            "en",
            null,
            "session-1",
            5
        );

        assertThat(result).isEmpty();
    }
}
