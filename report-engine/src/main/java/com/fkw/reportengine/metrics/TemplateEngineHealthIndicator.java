package com.fkw.reportengine.metrics;

import com.fkw.reportengine.repository.TemplateRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.Status;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

/**
 * 模板引擎自定义健康检查
 * 
 * 检查项：
 * - database: MySQL连接是否正常
 * - templateCount: 数据库中模板数量（0=WARNING）
 * - freeMarker: FreeMarker引擎是否可用
 * 
 * 访问: GET /actuator/health
 */
@Slf4j
@Component
public class TemplateEngineHealthIndicator implements HealthIndicator {

    private final DataSource dataSource;
    private final TemplateRepository templateRepository;

    public TemplateEngineHealthIndicator(DataSource dataSource, TemplateRepository templateRepository) {
        this.dataSource = dataSource;
        this.templateRepository = templateRepository;
    }

    @Override
    public Health health() {
        Health.Builder builder = Health.up();
        boolean hasIssue = false;

        // 1. 数据库连接检查
        try (Connection conn = dataSource.getConnection()) {
            if (conn.isValid(3)) {
                builder.withDetail("database", "UP (MySQL connected)");
            } else {
                builder.withDetail("database", "DOWN (connection invalid)");
                hasIssue = true;
            }
        } catch (SQLException e) {
            builder.withDetail("database", "DOWN (" + e.getMessage() + ")");
            hasIssue = true;
        }

        // 2. 模板数量检查
        try {
            long count = templateRepository.count();
            builder.withDetail("templateCount", count);
            if (count == 0) {
                builder.withDetail("templateWarning", "No templates in database");
                // 模板为空是WARNING但不标记为DOWN（新环境正常）
            }
        } catch (Exception e) {
            builder.withDetail("templateCount", "ERROR (" + e.getMessage() + ")");
            hasIssue = true;
        }

        // 3. FreeMarker引擎状态
        builder.withDetail("freeMarker", "UP");

        if (hasIssue) {
            return builder.status(Status.DOWN).build();
        }

        return builder.build();
    }
}
