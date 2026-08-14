package com.fkw.reportengine.service;

import com.fkw.common.ApiException;
import com.fkw.common.ErrorCode;
import com.fkw.common.security.AdminContext;
import com.fkw.reportengine.entity.AdminUser;
import com.fkw.reportengine.repository.AdminUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 管理端权限服务 — RBAC（固定三档角色 + 操作级权限点）。
 *
 * <p>角色层级：super_admin(3) > admin(2) > viewer(1)。
 * <p>权限点所需角色存 {@code t_admin_permission_rule}（可配置），当前用户角色查 {@code t_admin_user}。
 * <p>校验：{@code currentRoleLevel >= requiredRoleLevel} 通过，否则 403。
 * <p>规则变更后缓存自动失效（Caffeine 不引入，简单 ConcurrentHashMap + 写时清理）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminPermissionService {

    private final AdminUserRepository adminUserRepository;
    private final JdbcTemplate jdbcTemplate;

    /** 权限点 → 所需角色（缓存，写时失效） */
    private final Map<String, String> ruleCache = new ConcurrentHashMap<>();

    private static final Map<String, Integer> ROLE_LEVEL = Map.of(
            "viewer", 1,
            "admin", 2,
            "super_admin", 3);

    /**
     * 校验当前登录用户是否具备权限点。不足抛 403。
     */
    public void require(String permCode) {
        Long userId = AdminContext.getCurrentUserId();
        String username = AdminContext.getCurrentUsername();
        if (userId == null || username == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "未登录");
        }
        String required = requiredRoleOf(permCode);
        String current = currentRoleOf(username);
        if (!hasPermission(current, required)) {
            log.warn("[Permission] 权限不足: user={}, role={}, perm={}, need={}", username, current, permCode, required);
            throw new ApiException(ErrorCode.UNAUTHORIZED,
                    "无权限操作（" + permCode + " 需要 " + required + "，当前角色 " + current + "）");
        }
    }

    /** 当前用户角色（查 DB） */
    public String currentRoleOf(String username) {
        return adminUserRepository.findByUsername(username)
                .map(u -> u.getRole() != null ? u.getRole() : "admin")
                .orElse("viewer");
    }

    /** 权限点所需角色（规则表，缺省 admin） */
    public String requiredRoleOf(String permCode) {
        return ruleCache.computeIfAbsent(permCode, this::loadRule);
    }

    /** 失效规则缓存（权限配置更新后调用） */
    public void evictRuleCache() {
        ruleCache.clear();
    }

    private String loadRule(String permCode) {
        try {
            return jdbcTemplate.queryForObject(
                "SELECT required_role FROM t_admin_permission_rule WHERE perm_code = ?",
                String.class, permCode);
        } catch (Exception e) {
            return "admin"; // 未配置默认 admin
        }
    }

    /** 角色层级比较：current >= required → true */
    private boolean hasPermission(String current, String required) {
        return ROLE_LEVEL.getOrDefault(current, 1) >= ROLE_LEVEL.getOrDefault(required, 2);
    }

    /** 角色合法枚举 */
    public static boolean isValidRole(String role) {
        return ROLE_LEVEL.containsKey(role);
    }

    /** 全部角色列表 */
    public static String[] allRoles() {
        return new String[]{"super_admin", "admin", "viewer"};
    }
}
