package com.example.wikifeed;

import com.example.wikifeed.shared.config.WikipediaProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnableConfigurationProperties(WikipediaProperties.class)
public class WikifeedApplication {

    public static void main(String[] args) {
        SpringApplication.run(WikifeedApplication.class, args);
    }

}
