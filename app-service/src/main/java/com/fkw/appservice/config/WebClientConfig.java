package com.fkw.appservice.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Slf4j
@Configuration
public class WebClientConfig {

    @Bean
    public WebClient.Builder webClientBuilder() {
        return WebClient.builder()
            .filter((request, next) -> {
                log.debug("[WebClient] {} {}", request.method(), request.url());
                return next.exchange(request)
                    .doOnNext(resp -> log.debug("[WebClient] {} {} -> {}",
                        request.method(), request.url(), resp.statusCode()));
            });
    }
}
