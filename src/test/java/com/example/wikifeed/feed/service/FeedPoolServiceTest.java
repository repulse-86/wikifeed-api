package com.example.wikifeed.feed.service;

import com.example.wikifeed.shared.cache.CacheKeys;
import com.example.wikifeed.wikipedia.client.WikipediaClient;
import com.example.wikifeed.shared.config.ObservabilityConfig.WikipediaMetrics;
import com.example.wikifeed.feed.dto.FeedItem;
import com.example.wikifeed.wikipedia.dto.MediaWikiPage;
import com.example.wikifeed.wikipedia.dto.MediaWikiThumbnail;
import com.example.wikifeed.feed.service.FeedMapper;
import com.example.wikifeed.feed.service.FeedPoolService;
import com.example.wikifeed.feed.util.PageRules;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import com.github.benmanes.caffeine.cache.Cache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FeedPoolServiceTest {

    @Mock
    private WikipediaClient wikipediaClient;

    private Cache<String, List<FeedItem>> poolCache;
    private Cache<String, List<FeedItem>> stalePoolCache;
    private FeedPoolService service;

    @BeforeEach
    void setUp() {
        poolCache = Caffeine.newBuilder().build();
        stalePoolCache = Caffeine.newBuilder().build();
        service = new FeedPoolService(
            wikipediaClient,
            poolCache,
            stalePoolCache,
            (page, tagName) -> FeedMapper.map(page, tagName),
            new WikipediaMetrics(new SimpleMeterRegistry())
        );
    }

    @Test
    void getFeed_clampsCountToMaxPoolSize() {
        when(wikipediaClient.randomPages(ArgumentMatchers.anyString(), ArgumentMatchers.anyInt())).thenReturn(List.of());

        List<FeedItem> result = service.getFeed(
            "en",
            null,
            100,
            false
        );

        assertThat(result).isEmpty();
        // Twice the pool size, so PageRules drops cannot leave the pool short.
        verify(wikipediaClient).randomPages("en", 200);
    }

    @Test
    void getFeed_returnsEmptyOnNoTagsAndNoPages() {
        when(wikipediaClient.randomPages(ArgumentMatchers.anyString(), ArgumentMatchers.anyInt())).thenReturn(List.of());

        List<FeedItem> result = service.getFeed(
            "en",
            null,
            5,
            false
        );

        assertThat(result).isEmpty();
    }

    @Test
    void getFeed_warmCacheHitDoesNotCallWikipedia() {
        FeedItem item = new FeedItem(
            1L,
            "Fish",
            "Aquatic animals",
            "Fish extract",
            "https://thumb.jpg",
            "https://en.wikipedia.org/wiki/Fish"
        );
        poolCache.put(CacheKeys.poolKey("en", "all"), List.of(item));

        List<FeedItem> result = service.getFeed(
            "en",
            null,
            5,
            false
        );

        assertThat(result).containsExactly(item);
        verify(wikipediaClient, never()).randomPages(ArgumentMatchers.anyString(), ArgumentMatchers.anyInt());
    }

    @Test
    void getFeed_oneBuildUnderConcurrency() throws Exception {
        when(wikipediaClient.randomPages(ArgumentMatchers.anyString(), ArgumentMatchers.anyInt())).thenReturn(List.of("Fish"));
        Map<String, MediaWikiPage> pages = Map.of(
            "1",
            new MediaWikiPage(
                1L,
                "Fish",
                "Fish are aquatic animals that live in water and have gills.",
                "https://en.wikipedia.org/wiki/Fish",
                new MediaWikiThumbnail("https://thumb.jpg"),
                List.of(),
                null
            )
        );
        when(wikipediaClient.pagesByTitles(ArgumentMatchers.anyString(), ArgumentMatchers.anyList())).thenReturn(pages);

        int threads = 20;
        CountDownLatch latch = new CountDownLatch(threads);
        ExecutorService executor = Executors.newFixedThreadPool(threads);

        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    service.getFeed(
                        "en",
                        null,
                        5,
                        false
                    );
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        verify(wikipediaClient, times(1)).randomPages(ArgumentMatchers.anyString(), ArgumentMatchers.anyInt());
    }

    @Test
    void getFeed_stalePoolServedOnFailure() {
        FeedItem staleItem = new FeedItem(
            1L,
            "Stale",
            "Category",
            "Stale extract that is long enough for testing.",
            null,
            "https://en.wikipedia.org/wiki/Stale"
        );
        stalePoolCache.put(CacheKeys.stalePoolKey("en", "all"), List.of(staleItem));

        when(wikipediaClient.randomPages(ArgumentMatchers.anyString(), ArgumentMatchers.anyInt())).thenReturn(List.of());

        List<FeedItem> result = service.getFeed(
            "en",
            null,
            5,
            false
        );

        assertThat(result).containsExactly(staleItem);
    }

    @Test
    void getFeed_shortPoolServedAsIs() {
        FeedItem item = new FeedItem(
            1L,
            "Fish",
            null,
            "Fish are aquatic animals that live in water and have gills to breathe underwater.",
            "https://thumb.jpg",
            "https://en.wikipedia.org/wiki/Fish"
        );
        when(wikipediaClient.randomPages(ArgumentMatchers.anyString(), ArgumentMatchers.anyInt())).thenReturn(List.of("Fish"));
        Map<String, MediaWikiPage> pages = Map.of(
            "1",
            new MediaWikiPage(
                1L,
                "Fish",
                "Fish are aquatic animals that live in water and have gills to breathe underwater.",
                "https://en.wikipedia.org/wiki/Fish",
                new MediaWikiThumbnail("https://thumb.jpg"),
                List.of(),
                null
            )
        );
        when(wikipediaClient.pagesByTitles(ArgumentMatchers.anyString(), ArgumentMatchers.anyList())).thenReturn(pages);

        List<FeedItem> result = service.getFeed(
            "en",
            null,
            10,
            false
        );

        assertThat(result).containsExactly(item);
    }
}
