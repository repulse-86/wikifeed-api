package com.example.wikifeed.shared.config;

import com.example.wikifeed.feed.dto.FeedItem;
import com.example.wikifeed.wikipedia.dto.MediaWikiPage;
import com.example.wikifeed.feed.service.FeedMapper;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.function.BiFunction;

@Configuration
@EnableCaching
@EnableScheduling
public class CacheConfig {

    @Bean
    public BiFunction<MediaWikiPage, String, FeedItem> feedMapperFunction() {
        return FeedMapper::map;
    }
}
