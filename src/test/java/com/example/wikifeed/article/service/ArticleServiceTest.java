package com.example.wikifeed.article.service;

import com.example.wikifeed.shared.cache.CacheKeys;
import com.example.wikifeed.shared.config.ObservabilityConfig.WikipediaMetrics;
import com.example.wikifeed.wikipedia.client.WikipediaClient;
import com.example.wikifeed.article.dto.ArticleText;
import com.example.wikifeed.article.exception.ArticleUnavailableException;
import com.example.wikifeed.article.service.ArticleService;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import com.github.benmanes.caffeine.cache.Cache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ArticleServiceTest {

    @Mock
    private WikipediaClient wikipediaClient;

    private Cache<String, ArticleText> extractCache;
    private ArticleService service;

    @BeforeEach
    void setUp() {
        extractCache = Caffeine.newBuilder().build();
        service = new ArticleService(
            wikipediaClient,
            extractCache,
            new WikipediaMetrics(new SimpleMeterRegistry())
        );
    }

    @Test
    void getArticle_returnsCachedTextWithoutUpstreamCall() {
        ArticleText cached = new ArticleText("Fish", "Fish are aquatic animals that live in water and have gills and fins.");
        extractCache.put(CacheKeys.extractKey("en", "Fish"), cached);

        ArticleText result = service.getArticle("en", "Fish");

        assertThat(result).isEqualTo(cached);
        verify(wikipediaClient, never()).fullExtract(anyString(), anyString());
    }

    @Test
    void getArticle_fetchesAndCachesOnMiss() {
        when(wikipediaClient.fullExtract("en", "Fish"))
                .thenReturn(new ArticleText("Fish", "Fish are aquatic animals that live in water and have gills and fins."));

        ArticleText result = service.getArticle("en", "Fish");

        assertThat(result.title()).isEqualTo("Fish");
        assertThat(result.extract()).contains("Fish are aquatic animals");
        verify(wikipediaClient, times(1)).fullExtract("en", "Fish");

        ArticleText result2 = service.getArticle("en", "Fish");
        assertThat(result2).isEqualTo(result);
        verify(wikipediaClient, times(1)).fullExtract(anyString(), anyString());
    }

    @Test
    void getArticle_throwsOnEmptyTitle() {
        assertThatThrownBy(() -> service.getArticle("en", ""))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void getArticle_throwsOnNullTitle() {
        assertThatThrownBy(() -> service.getArticle("en", null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void getArticle_throwsOnTooLongTitle() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 256; i++) sb.append('a');
        assertThatThrownBy(() -> service.getArticle("en", sb.toString()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void getArticle_throwsOnForbiddenCharacters() {
        String[] forbidden = {"#", "<", ">", "[", "]", "|", "{", "}"};
        for (String ch : forbidden) {
            assertThatThrownBy(() -> service.getArticle("en", "Fish" + ch))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void getArticle_throwsArticleUnavailableOnEmptyExtract() {
        when(wikipediaClient.fullExtract("en", "Fish")).thenReturn(null);

        assertThatThrownBy(() -> service.getArticle("en", "Fish"))
                .isInstanceOf(ArticleUnavailableException.class);
    }
}
