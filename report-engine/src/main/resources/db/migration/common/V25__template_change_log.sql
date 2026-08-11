-- V25: 模板改动审计日志表
-- 记录每次模板修改的字段级变更（old → new），支持操作追溯
CREATE TABLE IF NOT EXISTS t_template_change_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    template_id BIGINT NOT NULL COMMENT '模板ID',
    template_code VARCHAR(50) NOT NULL COMMENT '模板编码',
    operation VARCHAR(20) NOT NULL COMMENT '操作类型: CREATE/UPDATE/PUBLISH/ROLLBACK/OFFLINE/DELETE/UNPUBLISH',
    field_name VARCHAR(100) COMMENT '变更字段名（CREATE/DELETE等整体操作时为null）',
    old_value LONGTEXT COMMENT '旧值（字段级变更时记录）',
    new_value LONGTEXT COMMENT '新值（字段级变更时记录）',
    operator_id BIGINT COMMENT '操作人ID',
    operator_name VARCHAR(50) COMMENT '操作人用户名',
    changed_at DATETIME NOT NULL COMMENT '变更时间',
    INDEX idx_template_id (template_id),
    INDEX idx_template_code (template_code),
    INDEX idx_changed_at (changed_at),
    INDEX idx_operation (operation)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='模板改动审计日志';
