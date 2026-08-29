-- V103 回滚：恢复 shengxue_G1 模板全文/数据源配置 + 提示词回退 v9
-- 若备份表/记录不存在则跳过（幂等）
-- 注意：备份表保留不动（审计用途），需手动清理:
--   DROP TABLE IF EXISTS report_template_backup_v103;

-- 1) 模板全文 + 数据源配置 + 版本号恢复
UPDATE t_report_template t
JOIN report_template_backup_v103 b ON t.template_code = b.template_code
SET t.html_content = b.html_content,
    t.data_source_config = b.data_source_config,
    t.version = b.version
WHERE t.template_code = 'shengxue_G1';

-- 2) 提示词回退到 v9（从版本表恢复内容），并删除 v10 记录
UPDATE t_agent_prompt p
JOIN t_agent_prompt_version v ON v.agent_code = p.agent_code AND v.version = '9'
SET p.content = v.content,
    p.output_schema = v.output_schema,
    p.version = '9',
    p.updated_at = NOW(),
    p.updated_by = 'system'
WHERE p.agent_code = 'xqzd_d1_report'
  AND p.version = '10';

DELETE FROM t_agent_prompt_version
WHERE agent_code = 'xqzd_d1_report' AND version = '10';

DELETE FROM t_agent_prompt_change_log
WHERE agent_code = 'xqzd_d1_report' AND to_version = '10' AND reason = 'PRIORITY_FULL_SUBJECTS';
