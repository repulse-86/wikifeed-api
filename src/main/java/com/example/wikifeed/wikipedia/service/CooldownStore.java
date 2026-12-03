package com.example.wikifeed.wikipedia.service;

import com.example.wikifeed.shared.config.ObservabilityConfig.WikipediaMetrics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
@RequiredArgsConstructor
public class CooldownStore {

    private final ConcurrentHashMap<String, Instant> cooldowns = new ConcurrentHashMap<>();
    private final WikipediaMetrics metrics;

    public boolean isCoolingDown(String lang) {
        Instant until = cooldowns.get(lang);
        if (until == null) {
            return false;
        }
        if (Instant.now().isAfter(until)) {
            cooldowns.remove(lang);
            metrics.cooldownActive(lang, false);
            log.info("Wikipedia cooldown ended for lang={}", lang);
            return false;
        }
        return true;
    }

    public void recordCooldown(
        String lang,
        int circuitTtlSeconds,
        int retryAfterSeconds
    ) {
        int effectiveTtl = Math.max(circuitTtlSeconds, Math.min(300, retryAfterSeconds > 0 ? retryAfterSeconds : circuitTtlSeconds));
        cooldowns.put(lang, Instant.now().plusSeconds(effectiveTtl));
        metrics.cooldownActive(lang, true);
        log.info("Wikipedia cooldown started for lang={}, ttl={}s", lang, effectiveTtl);
    }

    public void clear(String lang) {
        cooldowns.remove(lang);
        metrics.cooldownActive(lang, false);
    }
}
