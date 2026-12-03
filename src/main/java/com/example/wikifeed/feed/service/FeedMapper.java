package com.example.wikifeed.feed.service;

import com.example.wikifeed.feed.dto.FeedItem;
import com.example.wikifeed.feed.util.PageRules;
import com.example.wikifeed.wikipedia.dto.MediaWikiPage;
import org.springframework.stereotype.Service;

@Service
public final class FeedMapper {

    public static FeedItem map(MediaWikiPage page, String tagName) {
        if (page == null) {
            return null;
        }
        String category = tagName != null ? tagName : PageRules.firstNonNoiseCategory(page.categories());
        String thumbnail = page.thumbnail() != null ? page.thumbnail().source() : null;
        return new FeedItem(
            page.pageid(),
            page.title(),
            category,
            page.extract(),
            thumbnail,
            page.fullurl()
        );
    }
}
