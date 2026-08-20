package com.fkw.reportengine.controller;

import com.fkw.common.ApiException;
import com.fkw.common.ApiResponse;
import com.fkw.common.ErrorCode;
import com.fkw.common.security.AdminContext;
import com.fkw.reportengine.audit.AdminOperationLogService;
import com.fkw.reportengine.entity.AdminUser;
import com.fkw.reportengine.repository.AdminUserRepository;
import com.fkw.reportengine.service.AdminPermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理端系统管理接口 — 用户管理 / 权限配置 / 统一操作日志查询。
 *
 * <p>用户管理与权限配置需要 super_admin（见 t_admin_permission_rule 种子）。
 * 所有操作写 t_admin_operation_log（操作级流水）。
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/system")
@RequiredArgsConstructor
@Tag(name = "系统管理", description = "用户管理/权限配置/操作日志")
public class AdminUserManageController {

    private final AdminUserRepository adminUserRepository;
    private final AdminPermissionService permissionService;
    private final AdminOperationLogService operationLogService;
    private final JdbcTemplate jdbcTemplate;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    // ============================================================
    //  用户管理
    // ============================================================

    @Operation(summary = "用户列表", description = "分页 + keyword(用户名/显示名模糊) + role 精确匹配")
    @GetMapping("/users")
    public ApiResponse<Map<String, Object>> listUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String role) {
        permissionService.require("user.view");
        int pageNo = Math.max(0, page);
        int pageSize = Math.max(1, Math.min(100, size));
        PageRequest pageable = PageRequest.of(pageNo, pageSize, Sort.by(Sort.Direction.DESC, "id"));
        Page<AdminUser> p = adminUserRepository.search(keyword, role, pageable);
        List<Map<String, Object>> out = p.getContent().stream().map(u -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("username", u.getUsername());
            m.put("displayName", u.getDisplayName());
            m.put("role", u.getRole());
            m.put("enabled", u.getEnabled());
            m.put("createdAt", u.getCreatedAt());
            m.put("updatedAt", u.getUpdatedAt());
            return m;
        }).toList();
        return ApiResponse.success(Map.of("content", out, "total", p.getTotalElements()));
    }

    @Operation(summary = "新增用户")
    @PostMapping("/users")
    public ApiResponse<Map<String, Object>> createUser(@RequestBody UserRequest req) {
        permissionService.require("user.create");
        validateUserRequest(req, true);
        if (adminUserRepository.existsByUsername(req.getUsername())) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "用户名已存在: " + req.getUsername());
        }
        AdminUser u = new AdminUser();
        u.setUsername(req.getUsername());
        u.setPassword(passwordEncoder.encode(req.getPassword()));
        u.setDisplayName(req.getDisplayName());
        u.setRole(req.getRole() != null ? req.getRole() : "admin");
        u.setEnabled(req.getEnabled() != null ? req.getEnabled() : true);
        adminUserRepository.save(u);
        operationLogService.log("user.create", "user.create", req.getUsername(),
                "role=" + u.getRole() + ", displayName=" + u.getDisplayName());
        return ApiResponse.success(Map.of("id", u.getId(), "username", u.getUsername()));
    }

    @Operation(summary = "编辑用户（显示名/角色/启用状态）")
    @PostMapping("/users/{id}/update")
    public ApiResponse<Map<String, Object>> updateUser(@PathVariable Long id, @RequestBody UserRequest req) {
        permissionService.require("user.update");
        AdminUser u = adminUserRepository.findById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND, "用户不存在: " + id));
        if (req.getDisplayName() != null) u.setDisplayName(req.getDisplayName());
        if (req.getRole() != null && AdminPermissionService.isValidRole(req.getRole())) u.setRole(req.getRole());
        if (req.getEnabled() != null) u.setEnabled(req.getEnabled());
        // 防自杀：不能禁用自己
        if (Boolean.FALSE.equals(u.getEnabled()) && u.getId().equals(AdminContext.getCurrentUserId())) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "不能禁用自己的账号");
        }
        adminUserRepository.save(u);
        operationLogService.log("user.update", "user.update", u.getUsername(),
                "role=" + u.getRole() + ", enabled=" + u.getEnabled());
        return ApiResponse.success(Map.of("id", u.getId(), "role", u.getRole(), "enabled", u.getEnabled()));
    }

    @Operation(summary = "重置密码")
    @PostMapping("/users/{id}/reset-password")
    public ApiResponse<Void> resetPassword(@PathVariable Long id, @RequestBody Map<String, String> body) {
        permissionService.require("user.update");
        String newPassword = body.get("password");
        if (newPassword == null || newPassword.length() < 6) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "密码至少 6 位");
        }
        AdminUser u = adminUserRepository.findById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND, "用户不存在: " + id));
        u.setPassword(passwordEncoder.encode(newPassword));
        adminUserRepository.save(u);
        operationLogService.log("user.update", "user.reset-password", u.getUsername(), null);
        return ApiResponse.success();
    }

    @Operation(summary = "删除用户")
    @PostMapping("/users/{id}/delete")
    public ApiResponse<Void> deleteUser(@PathVariable Long id) {
        permissionService.require("user.delete");
        AdminUser u = adminUserRepository.findById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND, "用户不存在: " + id));
        if (u.getId().equals(AdminContext.getCurrentUserId())) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "不能删除自己的账号");
        }
        if ("admin".equals(u.getUsername())) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "不能删除系统默认账号");
        }
        adminUserRepository.delete(u);
        operationLogService.log("user.delete", "user.delete", u.getUsername(), null);
        return ApiResponse.success();
    }

    // ============================================================
    //  权限配置
    // ============================================================

    @Operation(summary = "权限规则列表")
    @GetMapping("/permissions")
    public ApiResponse<List<Map<String, Object>>> listPermissions() {
        permissionService.require("perm.view");
        List<Map<String, Object>> out = jdbcTemplate.queryForList(
            "SELECT id, perm_code, perm_name, required_role, updated_by, updated_at FROM t_admin_permission_rule ORDER BY perm_code");
        return ApiResponse.success(out);
    }

    @Operation(summary = "更新权限规则（某权限点所需角色）")
    @PostMapping("/permissions/update")
    public ApiResponse<Void> updatePermission(@RequestBody PermUpdateRequest req) {
        permissionService.require("perm.update");
        if (req.getPermCode() == null || !AdminPermissionService.isValidRole(req.getRequiredRole())) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "permCode / requiredRole 非法");
        }
        int updated = jdbcTemplate.update(
            "UPDATE t_admin_permission_rule SET required_role = ?, updated_by = ?, updated_at = NOW() WHERE perm_code = ?",
            req.getRequiredRole(), currentUsername(), req.getPermCode());
        if (updated == 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "权限点不存在: " + req.getPermCode());
        }
        permissionService.evictRuleCache();
        operationLogService.log("perm.update", "perm.update", req.getPermCode(), "required_role=" + req.getRequiredRole());
        return ApiResponse.success();
    }

    // ============================================================
    //  统一操作日志查询
    // ============================================================

    @Operation(summary = "统一操作日志", description = "所有管理操作流水（分页 + 操作人/日期筛选）")
    @GetMapping("/operation-logs")
    public ApiResponse<Map<String, Object>> operationLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String operator,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        permissionService.require("logs.view");
        AdminOperationLogService.OperationLogPage p = operationLogService.list(page, size, operator, startDate, endDate);
        return ApiResponse.success(Map.of("content", p.content(), "total", p.total()));
    }

    // ============================================================
    //  当前用户角色（前端按钮级权限判断用）
    // ============================================================

    @Operation(summary = "当前用户角色与权限", description = "前端据此置灰无权限按钮")
    @GetMapping("/my-permissions")
    public ApiResponse<Map<String, Object>> myPermissions() {
        String username = AdminContext.getCurrentUsername();
        String role = username != null ? permissionService.currentRoleOf(username) : "viewer";
        return ApiResponse.success(Map.of(
                "username", username != null ? username : "",
                "role", role,
                "roleLevel", Map.of("viewer", 1, "admin", 2, "super_admin", 3).get(role)));
    }

    // ============================================================
    //  内部
    // ============================================================

    private void validateUserRequest(UserRequest req, boolean isCreate) {
        if (isCreate && (req.getUsername() == null || req.getUsername().isBlank())) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "用户名不能为空");
        }
        if (isCreate && (req.getPassword() == null || req.getPassword().length() < 6)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "密码至少 6 位");
        }
        if (req.getRole() != null && !AdminPermissionService.isValidRole(req.getRole())) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "角色非法，必须为 super_admin/admin/viewer");
        }
    }

    private String currentUsername() {
        String name = AdminContext.getCurrentUsername();
        return name != null ? name : "SYSTEM";
    }

    @Data
    public static class UserRequest {
        private String username;
        private String password;
        private String displayName;
        private String role;
        private Boolean enabled;
    }

    @Data
    public static class PermUpdateRequest {
        private String permCode;
        private String requiredRole;
    }
}
