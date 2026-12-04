package com.example.wikifeed.feed.service;

import com.example.wikifeed.feed.dto.FeedItem;
import com.example.wikifeed.wikipedia.dto.MediaWikiCategory;
import com.example.wikifeed.wikipedia.dto.MediaWikiPage;
import com.example.wikifeed.wikipedia.dto.MediaWikiThumbnail;
import com.example.wikifeed.feed.service.FeedMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FeedMapperTest {

    @Test
    void map_correctlyMapsFields() {
        MediaWikiPage page = new MediaWikiPage(
            12345L,
            "Fish",
            "Fish are aquatic animals that live in water.",
            "https://en.wikipedia.org/wiki/Fish",
            new MediaWikiThumbnail("https://upload.wikimedia.org/wikipedia/commons/thumb/800px.jpg"),
            List.of(new MediaWikiCategory(14, "Category:Aquatic animals")),
            null
        );

        FeedItem item = FeedMapper.map(page, null);

        assertThat(item.id()).isEqualTo(12345L);
        assertThat(item.title()).isEqualTo("Fish");
        assertThat(item.category()).isEqualTo("Aquatic animals");
        assertThat(item.extract()).isEqualTo("Fish are aquatic animals that live in water.");
        assertThat(item.thumbnail()).isEqualTo("https://upload.wikimedia.org/wikipedia/commons/thumb/800px.jpg");
        assertThat(item.url()).isEqualTo("https://en.wikipedia.org/wiki/Fish");
    }

    @Test
    void map_usesTagNameAsCategoryWhenProvided() {
        MediaWikiPage page = new MediaWikiPage(
            12345L,
            "Fish",
            "Fish are aquatic animals that live in water.",
            "https://en.wikipedia.org/wiki/Fish",
            null,
            List.of(new MediaWikiCategory(14, "Category:Aquatic animals")),
            null
        );

        FeedItem item = FeedMapper.map(page, "Fish");

        assertThat(item.category()).isEqualTo("Fish");
    }

    @Test
    void map_nullThumbnail() {
        MediaWikiPage page = new MediaWikiPage(
            12345L,
            "Fish",
            "Fish are aquatic animals that live in water.",
            "https://en.wikipedia.org/wiki/Fish",
            null,
            List.of(),
            null
        );

        FeedItem item = FeedMapper.map(page, null);

        assertThat(item.thumbnail()).isNull();
    }

    @Test
    void map_nullCategoryWhenAllNoise() {
        MediaWikiPage page = new MediaWikiPage(
            12345L,
            "Fish",
            "Fish are aquatic animals that live in water.",
            "https://en.wikipedia.org/wiki/Fish",
            null,
            List.of(new MediaWikiCategory(14, "Category:All articles with unsourced statements")),
            null
        );

        FeedItem item = FeedMapper.map(page, null);

        assertThat(item.category()).isNull();
    }

    @Test
    void map_nullPage_returnsNull() {
        assertThat(FeedMapper.map(null, null)).isNull();
    }
}
