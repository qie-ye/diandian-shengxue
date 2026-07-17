package com.fkw.reportengine.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

/**
 * WebClient配置
 * 
 * 必须使用WebClient（响应式）:
 * AgentScope基于Project Reactor，所有跨服务HTTP调用必须用WebClient返回Mono/Flux，
 * 嵌入AgentScope Hook链的Mono.flatMap中，避免阻塞Netty线程。
 */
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
