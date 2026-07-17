package com.fkw.appservice.controller;

import com.fkw.common.ApiResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 能量豆 API 控制器
 *
 * 接口:
 *   GET  /api/energy/balance?userId=    — 查询余额
 *   POST /api/energy/deduct              — 扣点
 *   POST /api/energy/refund              — 退还
 *
 * 存储: Redis (Key: energy:balance:{userId})
 * 后续可替换为数据库 + 事务实现
 */
@Slf4j
@RestController
@RequestMapping("/api/energy")
@RequiredArgsConstructor
public class EnergyController {

    private final StringRedisTemplate redisTemplate;

    private static final String BALANCE_PREFIX = "energy:balance:";
    private static final long DEFAULT_BALANCE = 1000L;

    @GetMapping("/balance")
    public ApiResponse<Long> getBalance(@RequestParam Long userId) {
        try {
            String key = BALANCE_PREFIX + userId;
            String val = redisTemplate.opsForValue().get(key);
            long balance = val != null ? Long.parseLong(val) : DEFAULT_BALANCE;
            return ApiResponse.success(balance);
        } catch (Exception e) {
            log.error("[Energy] 查余额失败: userId={}, error={}", userId, e.getMessage());
            return ApiResponse.success(DEFAULT_BALANCE);
        }
    }

    @PostMapping("/deduct")
    public ApiResponse<Boolean> deduct(@RequestBody Map<String, Object> body) {
        Long userId = toLong(body.get("userId"));
        Integer amount = toInt(body.get("amount"));
        if (userId == null || amount == null || amount <= 0) {
            return ApiResponse.fail(10001, "参数非法");
        }

        try {
            String key = BALANCE_PREFIX + userId;
            String val = redisTemplate.opsForValue().get(key);
            long balance = val != null ? Long.parseLong(val) : DEFAULT_BALANCE;

            if (balance < amount) {
                log.warn("[Energy] 余额不足: userId={}, balance={}, need={}", userId, balance, amount);
                return ApiResponse.success(false);
            }

            redisTemplate.opsForValue().set(key, String.valueOf(balance - amount));
            log.info("[Energy] 扣点成功: userId={}, amount={}, remaining={}", userId, amount, balance - amount);
            return ApiResponse.success(true);
        } catch (Exception e) {
            log.error("[Energy] 扣点失败: userId={}, error={}", userId, e.getMessage());
            return ApiResponse.success(false);
        }
    }

    @PostMapping("/refund")
    public ApiResponse<Boolean> refund(@RequestBody Map<String, Object> body) {
        Long userId = toLong(body.get("userId"));
        Integer amount = toInt(body.get("amount"));
        if (userId == null || amount == null || amount <= 0) {
            return ApiResponse.fail(10001, "参数非法");
        }

        try {
            String key = BALANCE_PREFIX + userId;
            String val = redisTemplate.opsForValue().get(key);
            long balance = val != null ? Long.parseLong(val) : DEFAULT_BALANCE;

            redisTemplate.opsForValue().set(key, String.valueOf(balance + amount));
            log.info("[Energy] 退点成功: userId={}, amount={}, newBalance={}", userId, amount, balance + amount);
            return ApiResponse.success(true);
        } catch (Exception e) {
            log.error("[Energy] 退点失败: userId={}, error={}", userId, e.getMessage());
            return ApiResponse.success(false);
        }
    }

    private Long toLong(Object val) {
        if (val == null) return null;
        if (val instanceof Number n) return n.longValue();
        try { return Long.parseLong(val.toString()); } catch (NumberFormatException e) { return null; }
    }

    private Integer toInt(Object val) {
        if (val == null) return null;
        if (val instanceof Number n) return n.intValue();
        try { return Integer.parseInt(val.toString()); } catch (NumberFormatException e) { return null; }
    }
}
