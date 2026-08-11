package com.fkw.reportengine.service;

import com.fkw.common.ApiException;
import com.fkw.common.ErrorCode;
import com.fkw.reportengine.entity.AdminUser;
import com.fkw.reportengine.repository.AdminUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 管理员用户服务
 *
 * <p>提供用户查询、密码验证、初始化默认管理员等功能。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final AdminUserRepository adminUserRepository;
    private final JdbcTemplate jdbcTemplate;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    /**
     * 应用启动后初始化默认管理员账号（ApplicationReadyEvent 确保上下文完整可用）。
     *
     * <p>先确保表存在（CREATE TABLE IF NOT EXISTS 幂等，不依赖 Flyway 是否已建表），
     * 再插入默认 admin 账号（若不存在）。生产环境请部署后立即修改默认密码。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void initDefaultAdmin() {
        try {
            ensureTableExists();
            if (!adminUserRepository.existsByUsername("admin")) {
                AdminUser admin = new AdminUser();
                admin.setUsername("admin");
                admin.setPassword(passwordEncoder.encode("admin123"));
                admin.setDisplayName("系统管理员");
                admin.setEnabled(true);
                adminUserRepository.save(admin);
                log.info("[AdminUserService] 默认管理员已创建: admin / admin123 (请立即修改密码!)");
            } else {
                log.debug("[AdminUserService] 管理员账号已存在，跳过初始化");
            }
        } catch (Exception e) {
            log.error("[AdminUserService] 管理员初始化失败: {}", e.getMessage());
        }
    }

    /**
     * 确保 t_admin_user 表存在（兼容 MySQL 与 H2）。
     */
    private void ensureTableExists() {
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS t_admin_user (
                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                username VARCHAR(50) NOT NULL UNIQUE,
                password VARCHAR(200) NOT NULL,
                display_name VARCHAR(50),
                enabled TINYINT NOT NULL DEFAULT 1,
                created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                updated_at DATETIME DEFAULT CURRENT_TIMESTAMP
            )
            """);
        log.info("[AdminUserService] t_admin_user 表已确认存在");
    }

    /**
     * 验证用户名密码
     *
     * @param username 用户名
     * @param rawPassword 明文密码
     * @return 验证通过返回用户实体
     * @throws ApiException 验证失败
     */
    public AdminUser authenticate(String username, String rawPassword) {
        AdminUser user = adminUserRepository.findByUsername(username)
                .orElseThrow(() -> new ApiException(ErrorCode.LOGIN_FAILED, "用户名或密码错误"));

        if (!Boolean.TRUE.equals(user.getEnabled())) {
            throw new ApiException(ErrorCode.USER_DISABLED, "用户已被禁用，请联系管理员");
        }

        if (!passwordEncoder.matches(rawPassword, user.getPassword())) {
            throw new ApiException(ErrorCode.LOGIN_FAILED, "用户名或密码错误");
        }

        return user;
    }
}
