package com.example.wikifeed.article.service;

import com.example.wikifeed.shared.cache.CacheKeys;
import com.example.wikifeed.shared.config.ObservabilityConfig.WikipediaMetrics;
import com.example.wikifeed.wikipedia.client.WikipediaClient;
import com.example.wikifeed.article.dto.ArticleText;
import com.example.wikifeed.article.exception.ArticleUnavailableException;
import com.example.wikifeed.article.util.ArticleTitleValidator;
import com.github.benmanes.caffeine.cache.Cache;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ArticleService {

    private final WikipediaClient wikipediaClient;
    private final Cache<String, ArticleText> extractCache;
    private final WikipediaMetrics metrics;

    public ArticleText getArticle(String lang, String title) {
        ArticleTitleValidator.validate(title);

        String key = CacheKeys.extractKey(lang, title);
        ArticleText cached = extractCache.getIfPresent(key);
        if (cached != null) {
            metrics.cache("extract", "hit");
            return cached;
        }
        metrics.cache("extract", "miss");

        ArticleText article = wikipediaClient.fullExtract(lang, title);
        if (article == null || article.extract() == null || article.extract().isBlank()) {
            log.warn("Article text unavailable for title={} lang={}", title, lang);
            throw new ArticleUnavailableException();
        }

        extractCache.put(key, article);
        return article;
    }
}
