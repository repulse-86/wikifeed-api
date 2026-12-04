package com.example.wikifeed.feed.util;

import com.example.wikifeed.wikipedia.dto.MediaWikiCategory;
import com.example.wikifeed.wikipedia.dto.MediaWikiPage;
import com.example.wikifeed.wikipedia.dto.MediaWikiThumbnail;
import com.example.wikifeed.feed.util.PageRules;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PageRulesTest {

    private MediaWikiPage usablePage() {
        return new MediaWikiPage(
            12345L,
            "Fish",
            "Fish are aquatic animals that live in water. They have gills and fins and swim using their tails.",
            "https://en.wikipedia.org/wiki/Fish",
            new MediaWikiThumbnail("https://upload.wikimedia.org/wikipedia/commons/thumb/800px.jpg"),
            List.of(new MediaWikiCategory(14, "Category:Aquatic animals")),
            null
        );
    }

    @Test
    void isUsable_returnsTrueForValidPage() {
        assertThat(PageRules.isUsable(usablePage())).isTrue();
    }

    @Test
    void isUsable_returnsFalseForMissingPage() {
        MediaWikiPage page = new MediaWikiPage(
            12345L,
            "Fish",
            "extract",
            "url",
            null,
            null,
            "missing"
        );
        assertThat(PageRules.isUsable(page)).isFalse();
    }

    @Test
    void isUsable_returnsFalseForPageWithoutId() {
        MediaWikiPage page = new MediaWikiPage(
            0L,
            "Fish",
            "Fish are aquatic animals that live in water and have gills and fins.",
            "url",
            null,
            null,
            null
        );
        assertThat(PageRules.isUsable(page)).isFalse();
    }

    @Test
    void isUsable_returnsFalseForDisambiguation() {
        MediaWikiPage page = new MediaWikiPage(
            12345L,
            "Fish",
            "Fish may refer to: several species of aquatic animals.",
            "url",
            null,
            null,
            null
        );
        assertThat(PageRules.isUsable(page)).isFalse();
    }

    @Test
    void isUsable_returnsFalseForShortExtract() {
        MediaWikiPage page = new MediaWikiPage(
            12345L,
            "Fish",
            "Short extract.",
            "url",
            null,
            null,
            null
        );
        assertThat(PageRules.isUsable(page)).isFalse();
    }

    @Test
    void isUsable_returnsFalseForNullPage() {
        assertThat(PageRules.isUsable(null)).isFalse();
    }

    @Test
    void isNoiseCategory_returnsTrueForNoiseCategories() {
        assertThat(PageRules.isNoiseCategory("All articles with unsourced statements")).isTrue();
        assertThat(PageRules.isNoiseCategory("Articles with short description")).isTrue();
        assertThat(PageRules.isNoiseCategory("Pages using ISBN magic links")).isTrue();
        assertThat(PageRules.isNoiseCategory("CS1 errors")).isTrue();
        assertThat(PageRules.isNoiseCategory("Wikipedia articles needing clarification")).isTrue();
        assertThat(PageRules.isNoiseCategory("Category:All articles with unsourced statements")).isTrue();
    }

    @Test
    void isNoiseCategory_returnsFalseForNonNoiseCategories() {
        assertThat(PageRules.isNoiseCategory("Aquatic animals")).isFalse();
        assertThat(PageRules.isNoiseCategory("Fish")).isFalse();
        assertThat(PageRules.isNoiseCategory("Category:Fish")).isFalse();
    }

    @Test
    void isNoiseCategory_returnsFalseForNull() {
        assertThat(PageRules.isNoiseCategory(null)).isTrue();
    }

    @Test
    void firstNonNoiseCategory_returnsFirstNonNoise() {
        List<MediaWikiCategory> categories = List.of(
            new MediaWikiCategory(14, "Category:All articles with unsourced statements"),
            new MediaWikiCategory(14, "Category:Aquatic animals"),
            new MediaWikiCategory(14, "Category:Fish")
        );
        assertThat(PageRules.firstNonNoiseCategory(categories)).isEqualTo("Aquatic animals");
    }

    @Test
    void firstNonNoiseCategory_returnsNullWhenAllNoise() {
        List<MediaWikiCategory> categories = List.of(
            new MediaWikiCategory(14, "Category:All articles with unsourced statements")
        );
        assertThat(PageRules.firstNonNoiseCategory(categories)).isNull();
    }

    @Test
    void firstNonNoiseCategory_returnsNullForEmptyList() {
        assertThat(PageRules.firstNonNoiseCategory(List.of())).isNull();
    }
}
