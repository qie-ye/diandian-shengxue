-- V46 回滚：两表 DROP COLUMN + 删除 ATB 权限码种子行
-- 注意：若 V48+（output_schema 分批种子）已执行，先回滚后续版本再执行本回滚
ALTER TABLE t_agent_prompt_version DROP COLUMN output_schema;
ALTER TABLE t_agent_prompt DROP COLUMN output_schema;

DELETE FROM t_admin_permission_rule WHERE perm_code IN (
  'builder.view', 'builder.save', 'builder.publish', 'builder.rollback',
  'component.view', 'component.save', 'component.publish'
);
