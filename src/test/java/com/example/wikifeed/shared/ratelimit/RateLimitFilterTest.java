package com.example.wikifeed.shared.ratelimit;

import com.example.wikifeed.shared.ratelimit.RateLimitExceededException;
import com.example.wikifeed.shared.ratelimit.RateLimitFilter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

    @Test
    void perIpIsolation_differentIpsHaveSeparateBuckets() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();

        MockHttpServletRequest req1 = new MockHttpServletRequest("GET", "/api/wikipedia/feed");
        req1.addHeader("X-Forwarded-For", "1.2.3.4");
        MockHttpServletResponse resp1 = new MockHttpServletResponse();
        MockFilterChain chain1 = new MockFilterChain();

        MockHttpServletRequest req2 = new MockHttpServletRequest("GET", "/api/wikipedia/feed");
        req2.addHeader("X-Forwarded-For", "5.6.7.8");
        MockHttpServletResponse resp2 = new MockHttpServletResponse();
        MockFilterChain chain2 = new MockFilterChain();

        filter.doFilter(
            req1,
            resp1,
            chain1
        );
        filter.doFilter(
            req2,
            resp2,
            chain2
        );

        assertThat(resp1.getStatus()).isEqualTo(200);
        assertThat(resp2.getStatus()).isEqualTo(200);
    }

    @Test
    void minuteLimit_allows60RequestsThenRejects() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();

        for (int i = 0; i < 60; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/wikipedia/feed");
            req.addHeader("X-Forwarded-For", "1.2.3.4");
            MockHttpServletResponse resp = new MockHttpServletResponse();
            MockFilterChain chain = new MockFilterChain();
            filter.doFilter(
                req,
                resp,
                chain
            );
            assertThat(resp.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/wikipedia/feed");
        req.addHeader("X-Forwarded-For", "1.2.3.4");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(
            req,
            resp,
            chain
        );

        assertThat(resp.getStatus()).isEqualTo(429);
        assertThat(resp.getHeader("Retry-After")).isNotBlank();
        assertThat(resp.getContentAsString()).isEqualTo("{\"error\":\"Too many requests\"}");
    }

    @Test
    void rateLimitExceededException_hasRetryAfter() {
        RateLimitExceededException ex = new RateLimitExceededException(30);
        assertThat(ex.getRetryAfterSeconds()).isEqualTo(30);
    }

    @Test
    void realIpBehindProxy_usesXForwardedFor() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/wikipedia/feed");
        req.addHeader("X-Forwarded-For", "10.0.0.1, 10.0.0.2");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(
            req,
            resp,
            chain
        );

        assertThat(resp.getStatus()).isEqualTo(200);
    }

    @Test
    void concurrentRequestsSameIp_areRateLimitedTogether() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();
        int threads = 70;
        CountDownLatch latch = new CountDownLatch(threads);
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        AtomicInteger allowed = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/wikipedia/feed");
                    req.addHeader("X-Forwarded-For", "1.2.3.4");
                    MockHttpServletResponse resp = new MockHttpServletResponse();
                    MockFilterChain chain = new MockFilterChain();
                    filter.doFilter(
                        req,
                        resp,
                        chain
                    );
                    if (resp.getStatus() == 429) {
                        rejected.incrementAndGet();
                    } else {
                        allowed.incrementAndGet();
                    }
                } catch (Exception e) {
                    throw new RuntimeException(e);
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(allowed.get()).isEqualTo(60);
        assertThat(rejected.get()).isEqualTo(10);
    }
}
