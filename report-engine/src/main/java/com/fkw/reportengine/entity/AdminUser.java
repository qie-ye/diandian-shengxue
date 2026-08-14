package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 管理员用户实体
 *
 * <p>对应表: t_admin_user
 * <p>用于管理后台登录鉴权，密码使用 BCrypt 加密存储。
 */
@Data
@Entity
@Table(name = "t_admin_user")
public class AdminUser {

    /** 主键 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 用户名（唯一） */
    @Column(nullable = false, unique = true, length = 50)
    private String username;

    /** BCrypt 加密密码 */
    @Column(nullable = false, length = 200)
    private String password;

    /** 显示名称 */
    @Column(name = "display_name", length = 50)
    private String displayName;

    /** 是否启用：0=禁用，1=启用 */
    @Column(nullable = false)
    private Boolean enabled = true;

    /** 角色: super_admin/admin/viewer（V39 RBAC） */
    @Column(nullable = false, length = 20)
    private String role = "admin";

    /** 创建时间 */
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    /** 修改时间 */
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (updatedAt == null) updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
