package com.example.wikifeed.article.exception;

public class ArticleUnavailableException extends RuntimeException {

    public ArticleUnavailableException() {
        super("Article text unavailable");
    }

    public ArticleUnavailableException(String message) {
        super(message);
    }
}
