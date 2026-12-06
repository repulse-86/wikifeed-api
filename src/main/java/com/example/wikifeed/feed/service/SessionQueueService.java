package com.example.wikifeed.feed.service;

import com.example.wikifeed.shared.cache.CacheKeys;
import com.example.wikifeed.wikipedia.client.WikipediaClient;
import com.example.wikifeed.feed.dto.FeedItem;
import com.example.wikifeed.feed.util.PageRules;
import com.example.wikifeed.wikipedia.dto.MediaWikiPage;
import com.example.wikifeed.feed.model.SessionQueue;
import com.github.benmanes.caffeine.cache.Cache;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class SessionQueueService {

    private static final int MAX_SEEN_IDS = 500;

    private final FeedPoolService feedPoolService;
    private final WikipediaClient wikipediaClient;
    private final FeedMapper feedMapper;
    @Qualifier("sessionCache")
    private final Cache<String, SessionQueue> sessionCache;

    public List<FeedItem> getNextChunk(
        String lang,
        List<String> tags,
        String sessionKey,
        int chunkSize
    ) {
        chunkSize = Math.max(1, Math.min(20, chunkSize));
        String tagKey = CacheKeys.tagKey(tags);
        String key = CacheKeys.sessionKey(
            lang,
            tagKey,
            sessionKey
        );

        SessionQueue sq = sessionCache.getIfPresent(key);
        if (sq == null) {
            sq = new SessionQueue();
        }

        List<FeedItem> result;
        synchronized (sq) {
            result = takeChunk(
                sq,
                lang,
                tags != null ? tags : List.of(),
                chunkSize
            );
            sessionCache.put(key, sq);
        }
        return result;
    }

    private List<FeedItem> takeChunk(
        SessionQueue sq,
        String lang,
        List<String> tags,
        int chunkSize
    ) {

        if (sq.getQueue().size() < chunkSize * 2) {
            refillFromPool(
                sq,
                lang,
                tags,
                chunkSize * 3
            );
        }

        if (sq.getQueue().size() < chunkSize) {
            refillFromWikipedia(
                sq,
                lang,
                tags,
                chunkSize * 3
            );
        }

        int toTake = Math.min(chunkSize, sq.getQueue().size());
        List<FeedItem> taken = new ArrayList<>(sq.getQueue().subList(0, toTake));
        sq.getQueue().subList(0, toTake).clear();

        Set<Long> seenSet = new HashSet<>(sq.getSeen());
        for (FeedItem item : taken) {
            seenSet.add(item.id());
        }

        List<Long> seenList = new ArrayList<>(seenSet);
        if (seenList.size() > MAX_SEEN_IDS) {
            seenList = seenList.subList(seenList.size() - MAX_SEEN_IDS, seenList.size());
        }
        sq.setSeen(seenList);

        return taken;
    }

    private void refillFromPool(
        SessionQueue sq,
        String lang,
        List<String> tags,
        int needed
    ) {
        if (needed <= 0) return;
        List<FeedItem> poolItems = feedPoolService.getFeed(
            lang,
            tags,
            needed,
            true
        );
        Set<Long> seenIds = new HashSet<>(sq.getSeen());
        for (FeedItem item : poolItems) {
            if (!seenIds.contains(item.id())) {
                sq.getQueue().add(item);
                seenIds.add(item.id());
            }
        }
    }

    private void refillFromWikipedia(
        SessionQueue sq,
        String lang,
        List<String> tags,
        int needed
    ) {
        if (needed <= 0) return;

        int limit = Math.min(500, needed * 2);
        List<String> titles = new ArrayList<>();
        Map<String, String> titleToTag = new HashMap<>();
        boolean filtered = tags != null && !tags.isEmpty();

        if (!filtered) {
            titles.addAll(wikipediaClient.randomPages(lang, limit));
        } else {
            for (String tag : tags) {
                if (tag == null || tag.isBlank()) continue;
                for (String title : wikipediaClient.sampleCategoryMembers(
                    lang,
                    tag,
                    limit
                )) {
                    if (titleToTag.putIfAbsent(title, tag) == null) {
                        titles.add(title);
                    }
                }
            }
            Collections.shuffle(titles);
        }

        Set<Long> seenIds = new HashSet<>(sq.getSeen());
        List<FeedItem> added = new ArrayList<>();
        collectItems(titles, lang, titleToTag, seenIds, added);

        if (filtered && added.isEmpty()) {
            collectItems(
                wikipediaClient.randomPages(lang, limit),
                lang,
                titleToTag,
                seenIds,
                added
            );
        }

        Collections.shuffle(added);
        sq.getQueue().addAll(added);
    }

    private void collectItems(
        List<String> titles,
        String lang,
        Map<String, String> titleToTag,
        Set<Long> seenIds,
        List<FeedItem> target
    ) {
        int batchSize = 20;
        for (int i = 0; i < titles.size(); i += batchSize) {
            List<String> batch = titles.subList(i, Math.min(i + batchSize, titles.size()));
            var pages = wikipediaClient.pagesByTitles(lang, batch);
            for (MediaWikiPage page : pages.values()) {
                if (!PageRules.isUsable(page)) continue;
                if (seenIds.contains(page.pageid())) continue;
                FeedItem item = feedMapper.map(page, titleToTag.get(page.title()));
                if (item != null) {
                    target.add(item);
                    seenIds.add(page.pageid());
                }
            }
        }
    }
}
