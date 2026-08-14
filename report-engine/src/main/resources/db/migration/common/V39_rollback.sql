-- V39 回滚 SQL
-- 删除 RBAC 三表与 role 列（提示词/模板数据不受影响）
DROP TABLE IF EXISTS t_admin_operation_log;
DROP TABLE IF EXISTS t_admin_permission_rule;

SET @has_role = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 't_admin_user' AND COLUMN_NAME = 'role'
);
SET @ddl = IF(@has_role > 0,
  'ALTER TABLE t_admin_user DROP COLUMN role',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
