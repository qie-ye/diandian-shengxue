-- V39: 管理端 RBAC 权限体系（固定三档角色 + 操作级权限点 + 统一操作日志）
-- 决策：固定三档 super_admin/admin/viewer；操作级权限；统一操作日志；现有 admin 升为 super_admin
-- 回滚: V39_rollback.sql

-- 1) t_admin_user 加角色列（幂等）
SET @has_role = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 't_admin_user' AND COLUMN_NAME = 'role'
);
SET @ddl = IF(@has_role = 0,
  "ALTER TABLE t_admin_user ADD COLUMN role VARCHAR(20) NOT NULL DEFAULT 'admin' COMMENT '角色: super_admin/admin/viewer'",
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

UPDATE t_admin_user SET role = 'super_admin' WHERE username = 'admin';

-- 2) 权限规则表（权限点 → 所需角色，管理端可配置）
CREATE TABLE IF NOT EXISTS t_admin_permission_rule (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    perm_code VARCHAR(50) NOT NULL COMMENT '权限点编码（如 prompt.publish）',
    perm_name VARCHAR(100) COMMENT '权限点名称（中文）',
    required_role VARCHAR(20) NOT NULL DEFAULT 'admin' COMMENT '所需角色: super_admin/admin/viewer',
    updated_by VARCHAR(50),
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_perm_code (perm_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='管理端权限规则';

-- 3) 统一操作日志表（所有管理操作：谁在什么时间做了什么）
CREATE TABLE IF NOT EXISTS t_admin_operation_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    operator_id BIGINT COMMENT '操作人ID',
    operator_name VARCHAR(50) COMMENT '操作人用户名',
    perm_code VARCHAR(50) COMMENT '权限点',
    operation VARCHAR(50) NOT NULL COMMENT '操作名（如 prompt.publish / user.create）',
    target VARCHAR(200) COMMENT '操作对象（如 agentCode / templateCode / username）',
    detail VARCHAR(1000) COMMENT '附加说明（JSON 或文本）',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_op_log_operator (operator_name),
    INDEX idx_op_log_operation (operation),
    INDEX idx_op_log_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='管理端统一操作日志';

-- 4) 种子默认权限规则（角色层级 super_admin > admin > viewer）
INSERT INTO t_admin_permission_rule (perm_code, perm_name, required_role, updated_by) VALUES
('prompt.view', '提示词-查看', 'viewer', 'SYSTEM'),
('prompt.save', '提示词-保存草稿', 'admin', 'SYSTEM'),
('prompt.publish', '提示词-发布', 'admin', 'SYSTEM'),
('prompt.rollback', '提示词-回滚', 'admin', 'SYSTEM'),
('prompt.resmoke', '提示词-重新验证', 'admin', 'SYSTEM'),
('prompt.global', '提示词-全局约束', 'super_admin', 'SYSTEM'),
('template.view', '模板-查看', 'viewer', 'SYSTEM'),
('template.save', '模板-保存', 'admin', 'SYSTEM'),
('template.publish', '模板-发布/灰度', 'admin', 'SYSTEM'),
('template.rollback', '模板-回滚/下线', 'admin', 'SYSTEM'),
('config.gentime', '运营配置-生成时间', 'admin', 'SYSTEM'),
('route.view', '切流配置-查看', 'viewer', 'SYSTEM'),
('route.save', '切流配置-保存', 'super_admin', 'SYSTEM'),
('route.delete', '切流配置-删除', 'super_admin', 'SYSTEM'),
('stats.view', '运营看板-查看', 'viewer', 'SYSTEM'),
('logs.view', '操作日志-查看', 'viewer', 'SYSTEM'),
('playground.view', '试渲染-使用', 'viewer', 'SYSTEM'),
('user.view', '用户管理-查看', 'super_admin', 'SYSTEM'),
('user.create', '用户管理-新增', 'super_admin', 'SYSTEM'),
('user.update', '用户管理-编辑/启停/重置密码', 'super_admin', 'SYSTEM'),
('user.delete', '用户管理-删除', 'super_admin', 'SYSTEM'),
('perm.view', '权限配置-查看', 'super_admin', 'SYSTEM'),
('perm.update', '权限配置-编辑', 'super_admin', 'SYSTEM');
