package com.fkw.reportengine.controller;

import com.fkw.common.ApiResponse;
import com.fkw.common.security.JwtUtils;
import com.fkw.reportengine.entity.AdminUser;
import com.fkw.reportengine.service.AdminUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

/**
 * 管理后台登录接口
 *
 * <p>路径前缀: /api/admin/auth
 * <p>登录接口不受 AdminAuthFilter 拦截（白名单放行）。
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/auth")
@RequiredArgsConstructor
@Tag(name = "管理后台登录", description = "管理员用户名密码登录，返回JWT Token")
public class AuthController {

    private final AdminUserService adminUserService;

    /**
     * 登录
     * POST /api/admin/auth/login
     */
    @Operation(summary = "管理员登录", description = "用户名密码登录，返回JWT Token（有效期24小时）")
    @PostMapping("/login")
    public ApiResponse<LoginResult> login(@Valid @RequestBody LoginRequest request) {
        log.info("[AuthController] 登录请求: username={}", request.getUsername());

        AdminUser user = adminUserService.authenticate(request.getUsername(), request.getPassword());
        String token = JwtUtils.generateToken(user.getId(), user.getUsername());

        log.info("[AuthController] 登录成功: userId={}, username={}", user.getId(), user.getUsername());
        return ApiResponse.success(new LoginResult(
                token,
                JwtUtils.getExpirationMs() / 1000,
                user.getUsername(),
                user.getDisplayName()
        ));
    }

    // ========== 请求/响应 DTO ==========

    @Data
    public static class LoginRequest {
        @NotBlank(message = "用户名不能为空")
        private String username;
        @NotBlank(message = "密码不能为空")
        private String password;
    }

    @Data
    public static class LoginResult {
        /** JWT Token */
        private String token;
        /** 过期时间（秒） */
        private long expiresIn;
        /** 用户名 */
        private String username;
        /** 显示名称 */
        private String displayName;

        public LoginResult(String token, long expiresIn, String username, String displayName) {
            this.token = token;
            this.expiresIn = expiresIn;
            this.username = username;
            this.displayName = displayName;
        }
    }
}
