package com.fkw.reportengine.gray;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 灰度白名单服务
 *
 * 规则（文档§9.2）:
 * 1. 白名单优先级 > 百分比
 * 2. 白名单用户100%命中新版本
 * 3. 白名单存储在Redis Set中，Key: gray:whitelist:{templateCode}:{dimension}
 * 4. 支持动态增删，实时生效
 *
 * 维度: VERSION (模板版本) / AGENT (Agent模式)
 */
@Slf4j
@Service
public class GrayWhiteListService {

    private static final String WHITELIST_KEY_PREFIX = "gray:whitelist:";

    private final StringRedisTemplate redisTemplate;

    public GrayWhiteListService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 检查用户是否在白名单中
     */
    public boolean isWhiteListed(String templateCode, Long userId, String dimension) {
        String key = buildKey(templateCode, dimension);
        try {
            return Boolean.TRUE.equals(redisTemplate.opsForSet().isMember(key, userId.toString()));
        } catch (Exception e) {
            log.warn("[GrayWhiteList] Redis查询失败, 默认不在白名单: {}", e.getMessage());
            return false;
        }
    }

    /**
     * 添加用户到白名单
     */
    public void addToWhiteList(String templateCode, Long userId, String dimension) {
        String key = buildKey(templateCode, dimension);
        redisTemplate.opsForSet().add(key, userId.toString());
        // 设置过期时间(30天)
        redisTemplate.expire(key, 30, TimeUnit.DAYS);
        log.info("[GrayWhiteList] 添加白名单: template={}, userId={}, dimension={}",
            templateCode, userId, dimension);
    }

    /**
     * 批量添加白名单
     */
    public void addBatch(String templateCode, Set<Long> userIds, String dimension) {
        if (userIds == null || userIds.isEmpty()) return;
        String key = buildKey(templateCode, dimension);
        String[] members = userIds.stream().map(String::valueOf).toArray(String[]::new);
        redisTemplate.opsForSet().add(key, members);
        redisTemplate.expire(key, 30, TimeUnit.DAYS);
        log.info("[GrayWhiteList] 批量添加白名单: template={}, count={}, dimension={}",
            templateCode, userIds.size(), dimension);
    }

    /**
     * 从白名单移除用户
     */
    public void removeFromWhiteList(String templateCode, Long userId, String dimension) {
        String key = buildKey(templateCode, dimension);
        redisTemplate.opsForSet().remove(key, userId.toString());
        log.info("[GrayWhiteList] 移除白名单: template={}, userId={}, dimension={}",
            templateCode, userId, dimension);
    }

    /**
     * 获取白名单所有用户
     */
    public Set<Long> getWhiteList(String templateCode, String dimension) {
        String key = buildKey(templateCode, dimension);
        Set<String> members = redisTemplate.opsForSet().members(key);
        if (members == null) return Set.of();
        return members.stream().map(Long::valueOf).collect(Collectors.toSet());
    }

    /**
     * 清空白名单
     */
    public void clearWhiteList(String templateCode, String dimension) {
        String key = buildKey(templateCode, dimension);
        redisTemplate.delete(key);
        log.info("[GrayWhiteList] 清空白名单: template={}, dimension={}", templateCode, dimension);
    }

    /**
     * 获取白名单人数
     */
    public Long getWhiteListSize(String templateCode, String dimension) {
        String key = buildKey(templateCode, dimension);
        return redisTemplate.opsForSet().size(key);
    }

    private String buildKey(String templateCode, String dimension) {
        return WHITELIST_KEY_PREFIX + templateCode + ":" + dimension;
    }
}
