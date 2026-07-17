package com.fkw.reportengine.metrics;

import com.fkw.reportengine.storage.FileStorageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * MinIO健康检查指示器
 *
 * 检查MinIO存储服务可用性，不可用时报DOWN
 */
@Slf4j
@Component
@ConditionalOnBean(FileStorageService.class)
public class MinioHealthIndicator implements HealthIndicator {

    @Autowired(required = false)
    private FileStorageService fileStorageService;

    @Override
    public Health health() {
        try {
            if (fileStorageService.isHealthy()) {
                return Health.up().withDetail("storage", "MinIO可用").build();
            } else {
                return Health.down().withDetail("storage", "MinIO不可用").build();
            }
        } catch (Exception e) {
            log.warn("[MinioHealthIndicator] 健康检查异常: {}", e.getMessage());
            return Health.down().withDetail("error", e.getMessage()).build();
        }
    }
}
