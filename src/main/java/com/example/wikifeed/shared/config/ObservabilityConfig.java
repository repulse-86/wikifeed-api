package com.example.wikifeed.shared.config;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Configuration
public class ObservabilityConfig {

    public static final String UPSTREAM_REQUESTS = "wikipedia.upstream.requests";
    public static final String CACHE = "wikipedia.cache";
    public static final String COOLDOWN_ACTIVE = "wikipedia.cooldown.active";

    @Bean
    public WikipediaMetrics wikipediaMetrics(MeterRegistry registry) {
        return new WikipediaMetrics(registry);
    }

    @RequiredArgsConstructor
    public static final class WikipediaMetrics {

        private final MeterRegistry registry;
        private final Map<String, AtomicInteger> cooldownStates = new ConcurrentHashMap<>();

        public void upstreamRequest(String lang, String outcome) {
            registry.counter(
                UPSTREAM_REQUESTS,
                "lang", lang != null ? lang : "unknown",
                "outcome", outcome
            ).increment();
        }

        public void cache(String layer, String result) {
            registry.counter(
                CACHE,
                "layer", layer,
                "result", result
            ).increment();
        }

        public void cooldownActive(String lang, boolean active) {
            String key = lang != null ? lang : "unknown";
            AtomicInteger state = cooldownStates.computeIfAbsent(key, k -> {
                AtomicInteger value = new AtomicInteger(0);
                Gauge.builder(
                    COOLDOWN_ACTIVE,
                    value,
                    AtomicInteger::doubleValue
                )
                    .tag("lang", k)
                    .register(registry);
                return value;
            });
            state.set(active ? 1 : 0);
        }
    }
}
