package com.example.wikifeed.shared.cache;

import com.example.wikifeed.shared.config.WikipediaProperties;
import com.example.wikifeed.feed.dto.FeedItem;
import com.example.wikifeed.article.dto.ArticleText;
import com.example.wikifeed.feed.model.SessionQueue;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Cache;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.List;
import java.util.function.Function;

@Configuration
public class FeedCaches {

    @Bean
    public Cache<String, List<FeedItem>> poolCache(WikipediaProperties properties) {
        return Caffeine.newBuilder()
            .expireAfterWrite(properties.getPoolTtl())
            .build();
    }

    @Bean
    public Cache<String, List<FeedItem>> stalePoolCache(WikipediaProperties properties) {
        return Caffeine.newBuilder()
            .expireAfterWrite(properties.getStaleTtl())
            .build();
    }

    @Bean
    public Cache<String, ArticleText> extractCache(WikipediaProperties properties) {
        return Caffeine.newBuilder()
            .expireAfterWrite(properties.getExtractTtl())
            .build();
    }

    @Bean
    public Cache<String, SessionQueue> sessionCache(WikipediaProperties properties) {
        return Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofHours(2))
            .build();
    }
}
