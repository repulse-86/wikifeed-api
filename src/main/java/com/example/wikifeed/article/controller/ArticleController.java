package com.example.wikifeed.article.controller;

import com.example.wikifeed.article.dto.ArticleText;
import com.example.wikifeed.article.service.ArticleService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/wikipedia")
public class ArticleController {

    private final ArticleService articleService;

    @GetMapping("/article")
    public ArticleText getArticle(
        @RequestParam String title,
        @RequestParam(defaultValue = "en") String lang
    ) {
        return articleService.getArticle(lang, title);
    }
}
