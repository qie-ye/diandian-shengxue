-- V112 回滚：提示词回退 v12（从版本表恢复）+ 删 v13 版本行与改动日志
-- 若 v13 不存在则跳过（幂等）

-- 1) 提示词内容/版本号回退到 v12
UPDATE t_agent_prompt p
JOIN t_agent_prompt_version v ON v.agent_code = p.agent_code AND v.version = '12'
SET p.content = v.content,
    p.output_schema = v.output_schema,
    p.version = '12',
    p.updated_at = NOW(),
    p.updated_by = 'system'
WHERE p.agent_code = 'xqzd_d1_report'
  AND p.version = '13';

-- 2) 删除 v13 版本行与改动日志
DELETE FROM t_agent_prompt_version
WHERE agent_code = 'xqzd_d1_report' AND version = '13';

DELETE FROM t_agent_prompt_change_log
WHERE agent_code = 'xqzd_d1_report' AND to_version = '13' AND reason = 'GAIN_NOTE_SPECIFICITY';

-- 3) 模板版本号回退（V111 定版 2.19）
UPDATE t_report_template
SET version = '2.19'
WHERE template_code = 'shengxue_G1' AND version = '2.20';
