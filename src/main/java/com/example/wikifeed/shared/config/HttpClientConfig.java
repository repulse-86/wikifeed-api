package com.example.wikifeed.shared.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class HttpClientConfig {

    @Bean
    public RestClient wikipediaRestClient(WikipediaProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) properties.getConnectTimeout().toMillis());
        factory.setReadTimeout((int) properties.getTimeout().toMillis());

        return RestClient.builder()
            .requestFactory(factory)
            .defaultHeader("User-Agent", properties.getUserAgent())
            .build();
    }
}
