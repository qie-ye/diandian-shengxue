-- V26: 管理员用户表
-- 管理后台登录鉴权，BCrypt 密码存储
-- 兼容 H2 (dev) 和 MySQL (生产): 避免 ON UPDATE / ENGINE 等 MySQL 特有语法
CREATE TABLE IF NOT EXISTS t_admin_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password VARCHAR(200) NOT NULL,
    display_name VARCHAR(50),
    enabled TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP
);
