package com.example.wikifeed.feed.util;

import com.example.wikifeed.wikipedia.dto.MediaWikiCategory;
import com.example.wikifeed.wikipedia.dto.MediaWikiPage;
import lombok.experimental.UtilityClass;

import java.util.List;
import java.util.regex.Pattern;

@UtilityClass
public class PageRules {

    private static final int MIN_EXTRACT_LENGTH = 80;

    private static final Pattern NOISE_CATEGORY_PATTERN = Pattern.compile(
        "^(All (stub articles|articles with|articles needing|Wikipedia|pages)"
            + "|Articles with short description"
            + "|Short description"
            + "|WikiProject"
            + "|Wikipedia"
            + "|Pages using"
            + "|Use (dmy|mdy) dates"
            + "|CS1"
            + "|Commons category"
            + "|Coordinates"
            + "|Authority control"
            + "|Unsourced statements"
            + "|Unfit URL"
            + "|Empty Wikidata"
            + "|Pages with"
            + "|Citation)",
        Pattern.CASE_INSENSITIVE
    );

    public static boolean isUsable(MediaWikiPage page) {
        if (page == null) {
            return false;
        }
        if (page.pageid() == null || page.pageid() <= 0) {
            return false;
        }
        if (page.missing() != null) {
            return false;
        }
        if (isDisambiguation(page.extract())) {
            return false;
        }
        if (page.extract() == null || page.extract().length() < MIN_EXTRACT_LENGTH) {
            return false;
        }
        return true;
    }

    public static boolean isDisambiguation(String extract) {
        return extract != null && extract.contains("may refer to:");
    }

    public static boolean isNoiseCategory(String name) {
        if (name == null) {
            return true;
        }
        String stripped = stripCategoryPrefix(name);
        return NOISE_CATEGORY_PATTERN.matcher(stripped).find();
    }

    private static String stripCategoryPrefix(String title) {
        if (title != null && title.startsWith("Category:")) {
            return title.substring("Category:".length());
        }
        return title;
    }

    public static String firstNonNoiseCategory(List<MediaWikiCategory> categories) {
        if (categories == null) {
            return null;
        }
        for (MediaWikiCategory cat : categories) {
            String name = cat.title();
            if (name != null && !isNoiseCategory(name)) {

                return stripCategoryPrefix(name);
            }
        }
        return null;
    }
}
