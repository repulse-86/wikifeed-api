package com.example.wikifeed.shared.config;

import org.springframework.boot.jackson.autoconfigure.JsonFactoryBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.json.JsonWriteFeature;

@Configuration
public class JsonConfig {

    @Bean
    public JsonFactoryBuilderCustomizer escapeNonAsciiJsonCustomizer() {
        return builder -> builder.enable(JsonWriteFeature.ESCAPE_NON_ASCII);
    }
}
