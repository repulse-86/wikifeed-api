package com.example.wikifeed.shared.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "wikipedia")
public class WikipediaProperties {

    @NotBlank
    private String userAgent = "WikiFeed/1.0 (https://wikifeed-api.onrender.com)";

    @NotNull
    private Duration connectTimeout = Duration.ofSeconds(3);

    @NotNull
    private Duration timeout = Duration.ofSeconds(8);

    @Positive
    private int rateLimitPerMinute = 60;

    @Positive
    private int rateLimitPerHour = 1200;

    @NotNull
    private Duration poolTtl = Duration.ofMinutes(10);

    @NotNull
    private Duration staleTtl = Duration.ofHours(6);

    @NotNull
    private Duration extractTtl = Duration.ofHours(24);

    @NotNull
    private Duration circuitTtl = Duration.ofSeconds(60);

    @AssertTrue(message = "All duration properties must be positive")
    private boolean isDurationsPositive() {
        return connectTimeout != null && connectTimeout.toMillis() > 0
            && timeout != null && timeout.toMillis() > 0
            && poolTtl != null && poolTtl.toMillis() > 0
            && staleTtl != null && staleTtl.toMillis() > 0
            && extractTtl != null && extractTtl.toMillis() > 0
            && circuitTtl != null && circuitTtl.toMillis() > 0;
    }
}
