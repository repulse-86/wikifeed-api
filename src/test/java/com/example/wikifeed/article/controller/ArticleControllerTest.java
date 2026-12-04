package com.example.wikifeed.article.controller;

import com.example.wikifeed.article.dto.ArticleText;
import com.example.wikifeed.article.exception.ArticleUnavailableException;
import com.example.wikifeed.article.service.ArticleService;
import com.example.wikifeed.shared.error.ApiExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ArticleControllerTest {

    private final ArticleService articleService = mock(ArticleService.class);

    private final ArticleController controller = new ArticleController(articleService);

    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
        .setControllerAdvice(new ApiExceptionHandler())
        .build();

    @Test
    void article_returnsTitleAndExtract() throws Exception {
        when(articleService.getArticle("en", "Fish"))
            .thenReturn(new ArticleText("Fish", "Fish are aquatic animals that live in water."));

        mockMvc.perform(get("/api/wikipedia/article")
                .param("title", "Fish"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.title").value("Fish"))
            .andExpect(jsonPath("$.extract").value("Fish are aquatic animals that live in water."));
    }

    @Test
    void article_missingTitle_returns422() throws Exception {
        mockMvc.perform(get("/api/wikipedia/article"))
            .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void article_unavailableText_returns404() throws Exception {
        when(articleService.getArticle("en", "Nonexistent"))
            .thenThrow(new ArticleUnavailableException());

        mockMvc.perform(get("/api/wikipedia/article")
                .param("title", "Nonexistent"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error").value("Article text unavailable"));
    }
}
