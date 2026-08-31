package com.fkw.appservice.controller;

import com.fkw.common.ApiResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 能量豆 API 控制器
 *
 * 接口:
 *   GET  /api/energy/balance?userId=    — 查询余额
 *   POST /api/energy/deduct              — 扣点
 *   POST /api/energy/refund              — 退还
 *
 * 存储: 与老后端（yudao）共用同一 MySQL 库表
 *   - member_user_extends.ai_ability_points          余额（唯一账本，小程序"我的能量豆"同源）
 *   - member_user_ability_points_records             变动明细
 *
 * 字典值（与老后端 DictConstants 保持一致）:
 *   变更类型 IT_NLBH_001=新增 / IT_NLBH_002=减少（同时新增经验）
 *   来源类型 IT_NLLY_204=报告
 */
@Slf4j
@RestController
@RequestMapping("/api/energy")
@RequiredArgsConstructor
public class EnergyController {

    private final JdbcTemplate jdbcTemplate;

    private static final String SELECT_BALANCE =
            "SELECT ai_ability_points FROM member_user_extends WHERE user_id = ? AND deleted = 0";

    /** 条件更新保证原子性：余额不足时影响行数为 0，不会扣成负数 */
    private static final String DEDUCT_SQL =
            "UPDATE member_user_extends SET ai_ability_points = ai_ability_points - ?, update_time = NOW() "
                    + "WHERE user_id = ? AND ai_ability_points >= ? AND deleted = 0";

    private static final String REFUND_SQL =
            "UPDATE member_user_extends SET ai_ability_points = ai_ability_points + ?, update_time = NOW() "
                    + "WHERE user_id = ? AND deleted = 0";

    @GetMapping("/balance")
    public ApiResponse<Long> getBalance(@RequestParam Long userId) {
        try {
            Long balance = queryBalance(userId);
            return ApiResponse.success(balance != null ? balance : 0L);
        } catch (Exception e) {
            log.error("[Energy] 查余额失败: userId={}, error={}", userId, e.getMessage());
            return ApiResponse.success(0L);
        }
    }

    @PostMapping("/deduct")
    @Transactional
    public ApiResponse<Boolean> deduct(@RequestBody Map<String, Object> body) {
        Long userId = toLong(body.get("userId"));
        Integer amount = toInt(body.get("amount"));
        String orderId = body.get("orderId") != null ? body.get("orderId").toString() : "";
        if (userId == null || amount == null || amount <= 0) {
            return ApiResponse.fail(10001, "参数非法");
        }

        Long balance = queryBalance(userId);
        if (balance == null) {
            log.warn("[Energy] 扣点失败-用户不存在: userId={}", userId);
            return ApiResponse.success(false);
        }
        if (balance < amount) {
            log.warn("[Energy] 余额不足: userId={}, balance={}, need={}", userId, balance, amount);
            return ApiResponse.success(false);
        }

        // 行级条件更新：并发安全，余额不足返回 0 行
        int rows = jdbcTemplate.update(DEDUCT_SQL, amount, userId, amount);
        if (rows == 0) {
            log.warn("[Energy] 扣点失败(并发条件未满足): userId={}, amount={}", userId, amount);
            return ApiResponse.success(false);
        }

        insertRecord(userId, amount, "IT_NLBH_002", "报告生成消耗", orderId, balance - amount);
        log.info("[Energy] 扣点成功: userId={}, amount={}, remaining={}, orderId={}",
                userId, amount, balance - amount, orderId);
        return ApiResponse.success(true);
    }

    @PostMapping("/refund")
    @Transactional
    public ApiResponse<Boolean> refund(@RequestBody Map<String, Object> body) {
        Long userId = toLong(body.get("userId"));
        Integer amount = toInt(body.get("amount"));
        String orderId = body.get("orderId") != null ? body.get("orderId").toString() : "";
        if (userId == null || amount == null || amount <= 0) {
            return ApiResponse.fail(10001, "参数非法");
        }

        Long balance = queryBalance(userId);
        if (balance == null) {
            log.warn("[Energy] 退点失败-用户不存在: userId={}", userId);
            return ApiResponse.success(false);
        }

        int rows = jdbcTemplate.update(REFUND_SQL, amount, userId);
        if (rows == 0) {
            log.warn("[Energy] 退点失败: userId={}, amount={}", userId, amount);
            return ApiResponse.success(false);
        }

        insertRecord(userId, amount, "IT_NLBH_001", "报告生成失败退还", orderId, balance + amount);
        log.info("[Energy] 退点成功: userId={}, amount={}, newBalance={}, orderId={}",
                userId, amount, balance + amount, orderId);
        return ApiResponse.success(true);
    }

    /** 查询余额，用户不存在返回 null（强约束语义，不再兜底默认值） */
    private Long queryBalance(Long userId) {
        List<Long> result = jdbcTemplate.query(SELECT_BALANCE,
                (rs, rowNum) -> rs.getLong("ai_ability_points"), userId);
        return result.isEmpty() ? null : result.get(0);
    }

    /** 插入能量豆变动明细（列结构与老后端 saveAbilityPointsRecord 对齐） */
    private void insertRecord(Long userId, Integer amount, String changeType,
                              String description, String orderId, Long remainingPoints) {
        jdbcTemplate.update("""
                INSERT INTO member_user_ability_points_records
                  (user_id, points_change, change_type, source_type, description,
                   remaining_points, source_id, create_time, update_time, creator, updater, deleted)
                VALUES (?, ?, ?, 'IT_NLLY_204', ?, ?, ?, NOW(), NOW(), ?, ?, 0)
                """,
                userId, amount, changeType,
                description + (orderId.isEmpty() ? "" : "(taskId=" + orderId + ")"),
                remainingPoints, orderId.isEmpty() ? null : orderId.hashCode(),
                String.valueOf(userId), String.valueOf(userId));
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
