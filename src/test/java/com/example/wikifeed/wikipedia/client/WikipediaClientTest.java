package com.example.wikifeed.wikipedia.client;

import com.example.wikifeed.wikipedia.model.UpstreamStatus;
import com.example.wikifeed.wikipedia.client.WikipediaClient;
import com.example.wikifeed.shared.config.ObservabilityConfig.WikipediaMetrics;
import com.example.wikifeed.shared.config.WikipediaProperties;
import com.example.wikifeed.article.dto.ArticleText;
import com.example.wikifeed.wikipedia.dto.MediaWikiPage;
import com.example.wikifeed.wikipedia.service.CooldownStore;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class WikipediaClientTest {
    private MockWebServer mockWebServer;
    private WikipediaClient client;
    private CooldownStore cooldownStore;

    @BeforeEach
    void setUp() throws Exception {
        mockWebServer = new MockWebServer();
        mockWebServer.start();
        WikipediaProperties properties = new WikipediaProperties();
        properties.setUserAgent("WikiFeed/1.0 (https://wikifeed-api.onrender.com)");
        properties.setConnectTimeout(Duration.ofSeconds(3));
        properties.setTimeout(Duration.ofSeconds(8));
        cooldownStore = new CooldownStore(new WikipediaMetrics(new SimpleMeterRegistry()));
        cooldownStore.clear("en");
        RestClient restClient = RestClient.builder().build();
        client = new WikipediaClient(
            restClient,
            properties,
            cooldownStore,
            new WikipediaMetrics(new SimpleMeterRegistry()),
            new ObjectMapper(),
            "http://localhost:%d/w/api.php".formatted(mockWebServer.getPort())
        );
    }

    @AfterEach
    void tearDown() throws Exception {
        mockWebServer.shutdown();
    }

    @Test
    void randomPages_returnsTitlesOn200() throws Exception {
        mockWebServer.enqueue(new MockResponse()
            .setBody("{\"query\":{\"pages\":{\"1\":{\"pageid\":1,\"title\":\"Fish\",\"extract\":\"Fish extract\",\"fullurl\":\"https://en.wikipedia.org/wiki/Fish\",\"thumbnail\":{\"source\":\"https://thumb.jpg\"},\"categories\":[]},\"2\":{\"pageid\":2,\"title\":\"Birds\",\"extract\":\"Birds extract\",\"fullurl\":\"https://en.wikipedia.org/wiki/Birds\",\"categories\":[]}}}}")
            .addHeader("Content-Type", "application/json"));

        long start = System.currentTimeMillis();
        List<String> titles = client.randomPages("en", 10);
        long elapsed = System.currentTimeMillis() - start;
        System.out.println("randomPages took " + elapsed + "ms, titles=" + titles);

        okhttp3.mockwebserver.RecordedRequest request = mockWebServer.takeRequest();
        System.out.println("Request URL: " + request.getRequestUrl());

        assertThat(titles).containsExactly("Fish", "Birds");
    }

    @Test
    void categoryMembers_returnsEmptyOn429() throws Exception {
        mockWebServer.enqueue(new MockResponse()
            .setResponseCode(429)
            .addHeader("Retry-After", "30")
            .setBody(""));

        List<String> titles = client.categoryMembers(
            "en",
            "Fish",
            10
        );

        assertThat(titles).isEmpty();
    }

    @Test
    void categoryMembers_returnsEmptyOnTimeout() throws Exception {
        mockWebServer.enqueue(new MockResponse()
            .setBodyDelay(60, TimeUnit.SECONDS));

        List<String> titles = client.categoryMembers(
            "en",
            "Fish",
            10
        );

        assertThat(titles).isEmpty();
    }

    @Test
    void categoryMembers_returnsEmptyOnMalformedJson() throws Exception {
        mockWebServer.enqueue(new MockResponse()
            .setBody("not json")
            .addHeader("Content-Type", "application/json"));

        List<String> titles = client.categoryMembers(
            "en",
            "Fish",
            10
        );

        assertThat(titles).isEmpty();
    }

    @Test
    void pagesByTitles_returnsPagesMapOn200() throws Exception {
        mockWebServer.enqueue(new MockResponse()
            .setBody("{\"query\":{\"pages\":{\"1\":{\"pageid\":1,\"title\":\"Fish\",\"extract\":\"Fish extract\",\"fullurl\":\"https://en.wikipedia.org/wiki/Fish\",\"thumbnail\":{\"source\":\"https://thumb.jpg\"},\"categories\":[]}}}}")
            .addHeader("Content-Type", "application/json"));

        Map<String, MediaWikiPage> pages = client.pagesByTitles("en", List.of("Fish"));

        assertThat(pages).hasSize(1);
        assertThat(pages.values().iterator().next().title()).isEqualTo("Fish");
    }

    @Test
    void pagesByTitles_parsesMissingPageWithoutPageid() throws Exception {
        mockWebServer.enqueue(new MockResponse()
            .setBody("{\"query\":{\"pages\":{\"-1\":{\"title\":\"Missing\",\"missing\":\"\"},\"1\":{\"pageid\":1,\"title\":\"Fish\",\"extract\":\"Fish extract\",\"fullurl\":\"https://en.wikipedia.org/wiki/Fish\",\"categories\":[]}}}}")
            .addHeader("Content-Type", "application/json"));

        Map<String, MediaWikiPage> pages = client.pagesByTitles("en", List.of("Missing", "Fish"));

        assertThat(pages).hasSize(2);
        assertThat(pages.get("1").title()).isEqualTo("Fish");
        assertThat(pages.get("-1").pageid()).isNull();
    }

    @Test
    void fullExtract_returnsArticleTextOn200() throws Exception {
        mockWebServer.enqueue(new MockResponse()
            .setBody("{\"query\":{\"pages\":{\"1\":{\"pageid\":1,\"title\":\"Fish\",\"extract\":\"Fish are aquatic animals.\"}}}}")
            .addHeader("Content-Type", "application/json"));

        ArticleText article = client.fullExtract("en", "Fish");

        assertThat(article).isNotNull();
        assertThat(article.title()).isEqualTo("Fish");
        assertThat(article.extract()).isEqualTo("Fish are aquatic animals.");
    }

    @Test
    void fullExtract_returnsNullOnEmptyExtract() throws Exception {
        mockWebServer.enqueue(new MockResponse()
            .setBody("{\"query\":{\"pages\":{\"1\":{\"pageid\":1,\"title\":\"Fish\",\"extract\":\"\"}}}}")
            .addHeader("Content-Type", "application/json"));

        ArticleText article = client.fullExtract("en", "Fish");

        assertThat(article).isNull();
    }

    @Test
    void upstreamStatus_hasExpectedStates() {
        assertThat(UpstreamStatus.SUCCESS).isNotNull();
        assertThat(UpstreamStatus.THROTTLED).isNotNull();
        assertThat(UpstreamStatus.FAILED).isNotNull();
    }
}
