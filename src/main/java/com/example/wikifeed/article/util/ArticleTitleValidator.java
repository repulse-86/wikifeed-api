package com.example.wikifeed.article.util;

import lombok.experimental.UtilityClass;

import java.util.Set;

@UtilityClass
public class ArticleTitleValidator {

    private static final int MAX_TITLE_LENGTH = 255;
    private static final Set<Character> FORBIDDEN_CHARS = Set.of(
        '#',
        '<',
        '>',
        '[',
        ']',
        '|',
        '{',
        '}'
    );

    public static void validate(String title) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Title must not be empty");
        }
        if (title.length() > MAX_TITLE_LENGTH) {
            throw new IllegalArgumentException("Title must not exceed " + MAX_TITLE_LENGTH + " characters");
        }
        for (int i = 0; i < title.length(); i++) {
            char c = title.charAt(i);
            if (FORBIDDEN_CHARS.contains(c)) {
                throw new IllegalArgumentException("Title must not contain character: " + c);
            }
        }
    }
}
