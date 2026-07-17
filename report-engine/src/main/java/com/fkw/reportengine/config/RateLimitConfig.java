package com.fkw.reportengine.config;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 限流配置 (Bucket4j)
 *
 * 按用户ID限流: 每用户每分钟60次请求
 * 全局限流: 每秒100次请求
 */
@Configuration
public class RateLimitConfig {

    @Bean
    public Map<String, Bucket> userRateLimitBuckets() {
        return new ConcurrentHashMap<>();
    }

    public static Bucket createUserBucket() {
        Bandwidth limit = Bandwidth.classic(60, Refill.intervally(60, Duration.ofMinutes(1)));
        return Bucket.builder().addLimit(limit).build();
    }
}
