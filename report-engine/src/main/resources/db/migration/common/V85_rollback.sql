-- V85 回滚：① 模板 3.4 从 report_template_backup_v85 恢复 ② 提示词 v8 → 从版本表 v7 恢复主表并删 v8
-- 若对应备份/版本记录不存在则跳过（幂等）
-- 注意：备份表保留不动（审计用途），需手动清理: DROP TABLE IF EXISTS report_template_backup_v85;

-- 1) 模板恢复（html + version）
UPDATE t_report_template t
JOIN report_template_backup_v85 b ON t.template_code = b.template_code
SET t.html_content = b.html_content,
    t.version = b.version
WHERE t.template_code = 'shengxue_G1';

-- 2) 提示词主表恢复 v7 content + output_schema
UPDATE t_agent_prompt p
JOIN (SELECT content, output_schema FROM t_agent_prompt_version WHERE agent_code = 'xqzd_d1_report' AND version = '7') v
  ON v.agent_code = p.agent_code
SET p.content = v.content,
    p.output_schema = v.output_schema,
    p.version = '7',
    p.updated_at = NOW(),
    p.updated_by = 'system'
WHERE p.agent_code = 'xqzd_d1_report';

-- 3) 删除 v8 版本记录
DELETE FROM t_agent_prompt_version WHERE agent_code = 'xqzd_d1_report' AND version = '8';