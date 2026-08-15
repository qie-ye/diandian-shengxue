package com.fkw.reportengine.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.common.ApiException;
import com.fkw.common.ErrorCode;
import com.fkw.reportengine.audit.ConfigChangeAuditService;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * 生成时间仪式感配置服务（Redis 动态配置 + 运营管理接口即时生效）
 *
 * <p>存储：Redis Key {@code report:config:generation-time}（JSON，无 TTL）
 * <p>兜底：application.yml {@code diandian.report.generation-time.*} 默认值
 * <p>读取缓存：Caffeine 30s。注释级说明：失效只清本实例；多实例下 PUT 后其他实例最长 30s 用旧配置——
 * 这是已接受的窗口，非 bug。
 *
 * <p>参考时长优先级：测试 profile {@code overrideSeconds} > Redis templates.overrideMinutes > Redis defaultMinutes > yml 默认。
 *
 * <p>注意：{@link #resolve(String, Integer)} 返回的 {@link ResolvedResult} 含绝对时间戳
 * （visibleTimeOriginal/visibleTimeDisplay），<b>只允许在 submit 时刻调用计算等待</b>；
 * 禁止当作纯配置查询在其他时刻复用。
 */
@Slf4j
@Service
public class GenerationTimeConfigService {

    private static final String REDIS_KEY = "report:config:generation-time";
    private static final long CACHE_TTL_SECONDS = 30;

    private final StringRedisTemplate redisTemplate;
    private final ReportProperties reportProperties;
    private final ConfigChangeAuditService configChangeAuditService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private final com.github.benmanes.caffeine.cache.Cache<String, GenTimeConfig> cache =
        Caffeine.newBuilder().maximumSize(1).expireAfterWrite(CACHE_TTL_SECONDS, TimeUnit.SECONDS).build();

    public GenerationTimeConfigService(StringRedisTemplate redisTemplate,
                                       ReportProperties reportProperties,
                                       ConfigChangeAuditService configChangeAuditService) {
        this.redisTemplate = redisTemplate;
        this.reportProperties = reportProperties;
        this.configChangeAuditService = configChangeAuditService;
    }

    /**
     * 当前生效配置（Redis 优先，缺失回退 yml 默认；Redis 异常同样回退默认，不阻断）
     */
    public GenTimeConfig getConfig() {
        GenTimeConfig cached = cache.getIfPresent("cfg");
        if (cached != null) return cached;

        GenTimeConfig cfg = loadFromRedis();
        if (cfg == null) {
            cfg = reportProperties.getGenerationTime() != null
                    ? reportProperties.getGenerationTime() : new GenTimeConfig();
        }
        cache.put("cfg", cfg);
        return cfg;
    }

    /**
     * 解析某报告的有效等待配置（仅限 submit 时刻调用；含绝对时间戳，勿复用）
     *
     * @return ResolvedResult：referenceSeconds + visibleTimeOriginal/visibleTimeDisplay(epoch ms) + enabled
     */
    public ResolvedResult resolve(String templateCode, Integer level) {
        GenTimeConfig cfg = getConfig();
        int referenceSeconds;
        Integer testOverride = reportProperties.getOverrideSeconds();
        if (testOverride != null && testOverride > 0) {
            referenceSeconds = testOverride;
        } else {
            Integer perReport = cfg.getOverrideSeconds(templateCode, level);
            if (perReport != null) {
                referenceSeconds = perReport;
            } else {
                referenceSeconds = cfg.getDefaultMinutes() * 60;
            }
        }
        long now = System.currentTimeMillis();
        ResolvedResult r = new ResolvedResult();
        r.setReferenceSeconds(referenceSeconds);
        r.setVisibleTimeOriginal(now + referenceSeconds * 1000L);
        r.setVisibleTimeDisplay(r.getVisibleTimeOriginal());
        r.setEnabled(cfg.isEnabled());
        return r;
    }

    /**
     * 解析某报告生效的运营审核配置（提交时刻调用一次，含绝对时间戳）。
     *
     * @return reviewEnabled + 审核等待秒数（reviewSeconds>0 且 enabled 才进审核）
     */
    public ReviewConfig resolveReview(String templateCode, Integer level) {
        GenTimeConfig cfg = getConfig();
        if (!cfg.isReviewEnabled()) {
            return ReviewConfig.disabled();
        }
        int seconds;
        Integer override = cfg.getReviewOverrideSeconds(templateCode, level);
        if (override != null) {
            seconds = override;
        } else {
            seconds = cfg.getReviewMinutes() * 60;
        }
        long now = System.currentTimeMillis();
        return new ReviewConfig(true, seconds, now + seconds * 1000L);
    }

    /** 运营审核配置解析结果（含绝对截止时刻，仅提交/完成时刻使用） */
    @Data
    public static class ReviewConfig {
        /** 是否启用审核 */
        private final boolean enabled;
        /** 审核等待秒数 */
        private final int reviewSeconds;
        /** 参考截止时刻(epoch ms) */
        private final long reviewDeadline;

        public static ReviewConfig disabled() {
            return new ReviewConfig(false, 0, 0L);
        }
    }

    /**
     * 运营更新配置（写 Redis 即时生效 + 范围校验 + 审计落库）
     */
    public GenTimeConfig updateConfig(GenTimeConfig config) {
        if (config == null) {
            throw new ApiException(ErrorCode.CONFIG_INVALID.getCode(), "生成时间配置不能为空");
        }
        validate(config);

        String oldJson = toJson(getConfig());
        String newJson = toJson(config);
        try {
            redisTemplate.opsForValue().set(REDIS_KEY, newJson);
        } catch (Exception e) {
            log.error("[GenerationTimeConfig] 配置写入Redis失败: {}", e.getMessage(), e);
            throw new ApiException(ErrorCode.CONFIG_INVALID.getCode(), "配置保存失败: " + e.getMessage());
        }
        cache.invalidateAll();
        configChangeAuditService.auditConfigChange(oldJson, newJson);
        log.info("[GenerationTimeConfig] 运营更新生成时间配置: {}", newJson);
        return config;
    }

    /**
     * 重置：删除 Redis 覆盖项，恢复 yml 默认
     */
    public GenTimeConfig resetConfig() {
        try {
            redisTemplate.delete(REDIS_KEY);
        } catch (Exception e) {
            log.warn("[GenerationTimeConfig] 重置Redis配置失败(降级): {}", e.getMessage());
        }
        cache.invalidateAll();
        return getConfig();
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return null;
        }
    }

    private void validate(GenTimeConfig cfg) {
        if (cfg.getDefaultMinutes() < 1 || cfg.getDefaultMinutes() > 1440) {
            throw new ApiException(ErrorCode.CONFIG_INVALID.getCode(), "defaultMinutes 必须在 1~1440 之间");
        }
        if (cfg.getReviewMinutes() < 1 || cfg.getReviewMinutes() > 1440) {
            throw new ApiException(ErrorCode.CONFIG_INVALID.getCode(), "reviewMinutes 必须在 1~1440 之间");
        }
        if (cfg.getStatsWindowDays() < 1 || cfg.getStatsWindowDays() > 90) {
            throw new ApiException(ErrorCode.CONFIG_INVALID.getCode(), "statsWindowDays 必须在 1~90 之间");
        }
        if (cfg.getStatsMinSeconds() < 1 || cfg.getStatsMinSeconds() > 600) {
            throw new ApiException(ErrorCode.CONFIG_INVALID.getCode(), "statsMinSeconds 必须在 1~600 之间");
        }
        if (cfg.getStatsMaxSeconds() < 1 || cfg.getStatsMaxSeconds() > 3600) {
            throw new ApiException(ErrorCode.CONFIG_INVALID.getCode(), "statsMaxSeconds 必须在 1~3600 之间");
        }
        if (cfg.getMinSamples() < 1 || cfg.getMinSamples() > 1000) {
            throw new ApiException(ErrorCode.CONFIG_INVALID.getCode(), "minSamples 必须在 1~1000 之间");
        }
        if (!"MANUAL".equals(cfg.getSourceMode()) && !"AUTO".equals(cfg.getSourceMode())) {
            throw new ApiException(ErrorCode.CONFIG_INVALID.getCode(), "sourceMode 只能是 MANUAL 或 AUTO");
        }
        if (cfg.getTemplates() != null) {
            for (var byLevel : cfg.getTemplates().values()) {
                if (byLevel == null) continue;
                for (var ov : byLevel.values()) {
                    if (ov == null) continue;
                    if (ov.getOverrideMinutes() != null
                            && (ov.getOverrideMinutes() < 1 || ov.getOverrideMinutes() > 1440)) {
                        throw new ApiException(ErrorCode.CONFIG_INVALID.getCode(),
                            "overrideMinutes 必须在 1~1440 之间");
                    }
                    if (ov.getReviewOverrideMinutes() != null
                            && (ov.getReviewOverrideMinutes() < 1 || ov.getReviewOverrideMinutes() > 1440)) {
                        throw new ApiException(ErrorCode.CONFIG_INVALID.getCode(),
                            "reviewOverrideMinutes 必须在 1~1440 之间");
                    }
                }
            }
        }
    }

    private GenTimeConfig loadFromRedis() {
        try {
            String json = redisTemplate.opsForValue().get(REDIS_KEY);
            if (json == null || json.isBlank()) return null;
            return objectMapper.readValue(json, GenTimeConfig.class);
        } catch (Exception e) {
            log.warn("[GenerationTimeConfig] Redis读取配置失败, 使用默认值: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 解析结果（含绝对时间戳，仅 submit 时刻使用）
     */
    @Data
    public static class ResolvedResult {
        /** 参考时长(秒) */
        private int referenceSeconds;
        /** 参考可见时刻(epoch ms)，finalize 延迟只认它，永不延长 */
        private long visibleTimeOriginal;
        /** 展示用可见时刻(epoch ms)，查询时可按需延长 */
        private long visibleTimeDisplay;
        /** 是否启用仪式感 */
        private boolean enabled;
    }
}
