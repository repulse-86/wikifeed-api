package com.example.wikifeed.feed.service;

import com.example.wikifeed.shared.cache.CacheKeys;
import com.example.wikifeed.wikipedia.client.WikipediaClient;
import com.example.wikifeed.feed.dto.FeedItem;
import com.example.wikifeed.feed.util.PageRules;
import com.example.wikifeed.wikipedia.dto.MediaWikiPage;
import com.example.wikifeed.shared.config.ObservabilityConfig.WikipediaMetrics;
import com.example.wikifeed.shared.config.WikipediaProperties;
import com.github.benmanes.caffeine.cache.Cache;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class FeedPoolService {

    private static final int MAX_POOL_SIZE = 100;
    private static final int BATCH_SIZE = 20;

    private static final int CANDIDATE_FACTOR = 2;

    private final WikipediaClient wikipediaClient;
    private final Cache<String, List<FeedItem>> poolCache;
    private final Cache<String, List<FeedItem>> stalePoolCache;
    private final BiFunction<MediaWikiPage, String, FeedItem> feedMapper;
    private final WikipediaMetrics metrics;

    public List<FeedItem> getFeed(
        String lang,
        List<String> tags,
        int count,
        boolean vary
    ) {
        count = Math.max(1, Math.min(MAX_POOL_SIZE, count));
        String tagKey = CacheKeys.tagKey(tags);
        String key = CacheKeys.poolKey(lang, tagKey);
        String staleKey = CacheKeys.stalePoolKey(lang, tagKey);

        List<FeedItem> items = poolCache.getIfPresent(key);
        if (items == null) {
            metrics.cache("pool", "miss");
            items = poolCache.get(key, k -> {
                List<FeedItem> built = buildPool(lang, tags);
                if (!built.isEmpty()) {
                    stalePoolCache.put(staleKey, built);
                }
                return built;
            });
            if (items == null || items.isEmpty()) {
                items = stalePoolCache.getIfPresent(staleKey);
                if (items == null) {
                    items = List.of();
                } else {
                    metrics.cache("pool", "stale");
                    log.info("Serving stale pool for lang={} tagKey={}", lang, tagKey);
                }
            }
        } else {
            metrics.cache("pool", "hit");
        }

        if (items.isEmpty()) {
            return List.of();
        }

        int toReturn = Math.min(count, items.size());
        if (vary && items.size() > count) {
            int start = ThreadLocalRandom.current().nextInt(items.size() - count + 1);
            return new ArrayList<>(items.subList(start, start + count));
        }
        return new ArrayList<>(items.subList(0, toReturn));
    }

    private List<FeedItem> buildPool(String lang, List<String> tags) {
        log.info("Wikipedia cache build started for lang={} tags={}", lang, tags);
        List<String> titles;
        Map<String, String> titleToTag = new HashMap<>();
        int candidateTarget = MAX_POOL_SIZE * CANDIDATE_FACTOR;

        if (tags == null || tags.isEmpty()) {
            titles = wikipediaClient.randomPages(lang, candidateTarget);
        } else {
            titles = fetchTitlesForTags(
                lang,
                tags,
                titleToTag,
                candidateTarget
            );
        }

        if (titles.isEmpty()) {
            metrics.cache("pool", "failed");
            log.warn("Wikipedia cache build failed for lang={} tags={}: no titles", lang, tags);
            return List.of();
        }

        Collections.shuffle(titles);
        int candidateCount = Math.min(titles.size(), candidateTarget);
        List<String> candidates = titles.subList(0, candidateCount);

        List<FeedItem> items = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i += BATCH_SIZE) {
            List<String> batch = candidates.subList(i, Math.min(i + BATCH_SIZE, candidates.size()));
            Map<String, MediaWikiPage> pages = wikipediaClient.pagesByTitles(lang, batch);
            for (MediaWikiPage page : pages.values()) {
                if (!PageRules.isUsable(page)) {
                    continue;
                }
                String tagName = titleToTag.get(page.title());
                FeedItem item = feedMapper.apply(page, tagName);
                if (item != null) {
                    items.add(item);
                }
            }
            if (items.size() >= MAX_POOL_SIZE) {
                break;
            }
        }

        Collections.shuffle(items);

        if (items.size() > MAX_POOL_SIZE) {
            items = new ArrayList<>(items.subList(0, MAX_POOL_SIZE));
        }

        metrics.cache("pool", "build");
        log.info("Wikipedia cache build finished for lang={}, items={}", lang, items.size());
        return items;
    }

    private List<String> fetchTitlesForTags(
        String lang,
        List<String> tags,
        Map<String, String> titleToTag,
        int limitPerTag
    ) {
        List<CompletableFuture<List<String>>> futures = new ArrayList<>();

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (String tag : tags) {
                CompletableFuture<List<String>> future = CompletableFuture.supplyAsync(
                    () -> {
                        try {
                            return wikipediaClient.sampleCategoryMembers(
                                lang,
                                tag,
                                limitPerTag
                            );
                        } catch (Exception e) {
                            log.warn("Failed to fetch titles for tag={}", tag, e);
                            return List.of();
                        }
                    }, executor);
                futures.add(future);
            }
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        }

        List<String> allTitles = new ArrayList<>();
        for (int i = 0; i < tags.size(); i++) {
            String tag = tags.get(i);
            List<String> tagTitles = futures.get(i).join();
            for (String title : tagTitles) {
                allTitles.add(title);
                titleToTag.putIfAbsent(title, tag);
            }
        }

        return allTitles;
    }
}
