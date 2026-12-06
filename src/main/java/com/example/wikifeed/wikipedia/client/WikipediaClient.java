package com.example.wikifeed.wikipedia.client;

import com.example.wikifeed.shared.config.ObservabilityConfig.WikipediaMetrics;
import com.example.wikifeed.shared.config.WikipediaProperties;
import com.example.wikifeed.article.dto.ArticleText;
import com.example.wikifeed.wikipedia.dto.MediaWikiCategoryMember;
import com.example.wikifeed.wikipedia.dto.MediaWikiPage;
import com.example.wikifeed.wikipedia.dto.MediaWikiResponse;
import com.example.wikifeed.wikipedia.model.UpstreamOutcome;
import com.example.wikifeed.wikipedia.model.UpstreamStatus;
import com.example.wikifeed.wikipedia.service.CooldownStore;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class WikipediaClient {

    private static final int RETRIES = 2;
    private static final long RETRY_DELAY_MS = 200;

    private static final int MAX_EXTRACTS = 20;

    private static final int CATEGORY_SAMPLES = 3;

    private static final String SORT_KEY_PREFIXES = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private final RestClient restClient;
    private final WikipediaProperties properties;
    private final CooldownStore cooldownStore;
    private final WikipediaMetrics metrics;
    private final ObjectMapper objectMapper;

    private final String baseUrlTemplate;

    public WikipediaClient(
        RestClient wikipediaRestClient,
        WikipediaProperties properties,
        CooldownStore cooldownStore,
        WikipediaMetrics metrics,
        ObjectMapper objectMapper,
        @Value("${wikipedia.base-url-template:https://{lang}.wikipedia.org/w/api.php}") String baseUrlTemplate
    ) {
        this.restClient = wikipediaRestClient;
        this.properties = properties;
        this.cooldownStore = cooldownStore;
        this.metrics = metrics;
        this.objectMapper = objectMapper;
        this.baseUrlTemplate = baseUrlTemplate;
    }

    public List<String> categoryMembers(
        String lang,
        String tag,
        int limit
    ) {
        return categoryMembers(lang, tag, limit, null);
    }

    public List<String> sampleCategoryMembers(
        String lang,
        String tag,
        int limit
    ) {
        int perSample = Math.max(1, limit / CATEGORY_SAMPLES);
        List<String> titles = new ArrayList<>();
        for (char prefix : randomSortKeyPrefixes()) {
            titles.addAll(categoryMembers(
                lang,
                tag,
                perSample,
                String.valueOf(prefix)
            ));
        }
        if (titles.isEmpty()) {
            return categoryMembers(lang, tag, limit);
        }
        return titles;
    }

    private List<Character> randomSortKeyPrefixes() {
        List<Character> prefixes = new ArrayList<>();
        for (int i = 0; i < SORT_KEY_PREFIXES.length(); i++) {
            prefixes.add(SORT_KEY_PREFIXES.charAt(i));
        }
        Collections.shuffle(prefixes);
        return prefixes.subList(0, CATEGORY_SAMPLES);
    }

    private List<String> categoryMembers(
        String lang,
        String tag,
        int limit,
        String sortKeyPrefix
    ) {
        if (cooldownStore.isCoolingDown(lang)) {
            return List.of();
        }
        var builder = UriComponentsBuilder.fromUriString(baseUrl(lang))
            .queryParam("action", "query")
            .queryParam("format", "json")
            .queryParam("list", "categorymembers")
            .queryParam("cmtitle", "Category:" + tag)
            .queryParam("cmtype", "page")
            .queryParam("cmlimit", String.valueOf(limit));
        if (sortKeyPrefix != null && !sortKeyPrefix.isBlank()) {
            builder.queryParam("cmstartsortkeyprefix", sortKeyPrefix);
        }
        String url = builder.build().toUriString();

        UpstreamOutcome outcome = fetchWithRetry(url, lang);
        if (!outcome.isSuccess()) {
            return List.of();
        }
        try {
            MediaWikiResponse response = objectMapper.readValue(outcome.body(), MediaWikiResponse.class);
            List<String> titles = new ArrayList<>();
            if (response.query() != null && response.query().categorymembers() != null) {
                for (MediaWikiCategoryMember cm : response.query().categorymembers()) {
                    titles.add(cm.title());
                }
            }
            return titles;
        } catch (Exception e) {
            log.warn("Failed to parse category members response for lang={}", lang, e);
            return List.of();
        }
    }

    public List<String> randomPages(String lang, int count) {
        if (cooldownStore.isCoolingDown(lang)) {
            return List.of();
        }
        String url = UriComponentsBuilder.fromUriString(baseUrl(lang))
            .queryParam("action", "query")
            .queryParam("format", "json")
            .queryParam("generator", "random")
            .queryParam("grnnamespace", "0")
            .queryParam("grnlimit", String.valueOf(count))
            .queryParam("prop", "extracts|pageimages|info|categories")
            .queryParam("exintro", "1")
            .queryParam("explaintext", "1")
            .queryParam("exsentences", "4")

            .queryParam("exlimit", String.valueOf(MAX_EXTRACTS))
            .queryParam("pithumbsize", "800")

            .queryParam("inprop", "url")
            .queryParam("cllimit", "500")
            .build().toUriString();

        UpstreamOutcome outcome = fetchWithRetry(url, lang);
        if (!outcome.isSuccess()) {
            return List.of();
        }
        try {
            MediaWikiResponse response = objectMapper.readValue(outcome.body(), MediaWikiResponse.class);
            List<String> titles = new ArrayList<>();
            if (response.query() != null && response.query().pages() != null) {
                for (MediaWikiPage page : response.query().pages().values()) {
                    titles.add(page.title());
                }
            }
            return titles;
        } catch (Exception e) {
            log.warn("Failed to parse random pages response for lang={}", lang, e);
            return List.of();
        }
    }

    public Map<String, MediaWikiPage> pagesByTitles(String lang, List<String> titles) {
        if (cooldownStore.isCoolingDown(lang)) {
            return Map.of();
        }
        String joined = String.join("|", titles);
        String url = UriComponentsBuilder.fromUriString(baseUrl(lang))
            .queryParam("action", "query")
            .queryParam("format", "json")
            .queryParam("prop", "extracts|pageimages|info|categories")
            .queryParam("titles", joined)
            .queryParam("exintro", "1")
            .queryParam("explaintext", "1")
            .queryParam("exsentences", "4")
            .queryParam("exlimit", String.valueOf(Math.max(1, Math.min(MAX_EXTRACTS, titles.size()))))
            .queryParam("pithumbsize", "800")
            .queryParam("inprop", "url")
            .queryParam("cllimit", "500")
            .build().toUriString();

        UpstreamOutcome outcome = fetchWithRetry(url, lang);
        if (!outcome.isSuccess()) {
            return Map.of();
        }
        try {
            MediaWikiResponse response = objectMapper.readValue(outcome.body(), MediaWikiResponse.class);
            if (response.query() != null && response.query().pages() != null) {
                return response.query().pages();
            }
            return Map.of();
        } catch (Exception e) {
            log.warn("Failed to parse pages by titles response for lang={}", lang, e);
            return Map.of();
        }
    }

    public ArticleText fullExtract(String lang, String title) {
        if (cooldownStore.isCoolingDown(lang)) {
            return null;
        }
        String url = UriComponentsBuilder.fromUriString(baseUrl(lang))
            .queryParam("action", "query")
            .queryParam("format", "json")
            .queryParam("prop", "extracts")
            .queryParam("explaintext", "1")
            .queryParam("redirects", "1")
            .queryParam("titles", title)
            .build().toUriString();

        UpstreamOutcome outcome = fetchWithRetry(url, lang);
        if (!outcome.isSuccess()) {
            return null;
        }
        try {
            MediaWikiResponse response = objectMapper.readValue(outcome.body(), MediaWikiResponse.class);
            if (response.query() != null && response.query().pages() != null) {
                for (MediaWikiPage page : response.query().pages().values()) {
                    if (page.extract() != null && !page.extract().isBlank()) {
                        return new ArticleText(page.title(), page.extract());
                    }
                }
            }
            return null;
        } catch (Exception e) {
            log.warn("Failed to parse full extract response for lang={}", lang, e);
            return null;
        }
    }

    private String baseUrl(String lang) {
        return baseUrlTemplate.replace("{lang}", lang);
    }

    private UpstreamOutcome fetchWithRetry(String url, String lang) {
        Exception lastException = null;
        for (int attempt = 0; attempt < RETRIES; attempt++) {
            try {
                String body = restClient.get()
                    .uri(url)
                    .retrieve()
                    .body(String.class);
                return record(
                    new UpstreamOutcome(
                        UpstreamStatus.SUCCESS,
                        200,
                        body
                    ),
                    lang
                );
            } catch (HttpClientErrorException.TooManyRequests e) {
                String retryAfter = e.getResponseHeaders().getFirst("Retry-After");
                int retryAfterSeconds = parseRetryAfter(retryAfter);
                cooldownStore.recordCooldown(
                    lang,
                    (int) properties.getCircuitTtl().getSeconds(),
                    retryAfterSeconds
                );
                log.warn("Wikipedia cooldown started for lang={}, retryAfter={}s", lang, retryAfterSeconds);
                return record(
                    new UpstreamOutcome(
                        UpstreamStatus.THROTTLED,
                        429,
                        e.getResponseBodyAsString()
                    ),
                    lang
                );
            } catch (HttpClientErrorException | HttpServerErrorException e) {
                HttpStatusCode status = e.getStatusCode();
                int code = status != null ? status.value() : 0;
                log.warn("Wikipedia non-2xx response for lang={}, status={}", lang, code);
                return record(
                    new UpstreamOutcome(
                        UpstreamStatus.FAILED,
                        code,
                        e.getResponseBodyAsString()
                    ),
                    lang
                );
            } catch (ResourceAccessException e) {
                lastException = e;
                if (attempt < RETRIES - 1) {
                    sleep(RETRY_DELAY_MS);
                    continue;
                }
                log.warn("Wikipedia connection error for lang={}", lang, e);
                return record(
                    new UpstreamOutcome(
                        UpstreamStatus.FAILED,
                        0,
                        ""
                    ),
                    lang
                );
            } catch (Exception e) {
                log.warn("Wikipedia request failed for lang={}", lang, e);
                return record(
                    new UpstreamOutcome(
                        UpstreamStatus.FAILED,
                        0,
                        ""
                    ),
                    lang
                );
            }
        }
        return record(
            new UpstreamOutcome(
                UpstreamStatus.FAILED,
                0,
                ""
            ),
            lang
        );
    }

    private UpstreamOutcome record(UpstreamOutcome outcome, String lang) {
        if (metrics != null) {
            metrics.upstreamRequest(lang, outcome.status().name().toLowerCase());
        }
        return outcome;
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private int parseRetryAfter(String retryAfter) {
        if (retryAfter == null || retryAfter.isBlank()) {
            return -1;
        }
        try {
            return Integer.parseInt(retryAfter.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
