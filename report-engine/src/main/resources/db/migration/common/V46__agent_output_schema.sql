-- V46: 智能体输出契约(output_schema) + ATB 权限码种子
-- 依据: tasks/智能体模板编排平台-V1.0-数据库设计.md §六（已拍板）
-- 拍板 #7: 本版本只加列 + 权限码种子；存量 agent output_schema 种子分批落后续 migration
--        （B1 批 25 个文本型 → V48；B2 批 4 个 zy 结构化型 → 逐 agent 比对线上输出后落，清单见
--          tasks/智能体模板编排平台-TASKB001-事实核对表.md §二）
-- output_schema = NULL 为合法态（未声明语义）：agent 绑定校验降为 WARN 跳过路径校验
-- 回滚: V46_rollback.sql

-- 1) 提示词主表增加输出契约列
ALTER TABLE t_agent_prompt
    ADD COLUMN output_schema JSON NULL COMMENT '输出契约(受限JSON Schema子集,根可为任意type;NULL=未声明,绑定校验跳过路径校验)' AFTER description;

-- 2) 版本快照表同步增加（契约随版本快照，历史版本审计可见；存量历史版本 NULL=未声明，合法）
ALTER TABLE t_agent_prompt_version
    ADD COLUMN output_schema JSON NULL COMMENT '该版本输出契约快照' AFTER content;

-- 3) ATB 权限码种子（t_admin_permission_rule 为 V39 存量表，只 INSERT 不改结构；
--    角色层级沿用 super_admin > admin > viewer）
INSERT INTO t_admin_permission_rule (perm_code, perm_name, required_role, updated_by) VALUES
('builder.view',     '模板编排-查看',     'viewer',     'SYSTEM'),
('builder.save',     '模板编排-保存草稿', 'admin',      'SYSTEM'),
('builder.publish',  '模板编排-发布',     'admin',      'SYSTEM'),
('builder.rollback', '模板编排-回滚/下线','admin',      'SYSTEM'),
('component.view',    '组件-查看',        'viewer',     'SYSTEM'),
('component.save',    '组件-保存草稿',    'admin',      'SYSTEM'),
('component.publish', '组件-发布',        'admin',      'SYSTEM');
