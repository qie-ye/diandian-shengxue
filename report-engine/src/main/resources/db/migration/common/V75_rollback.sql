-- V75 回滚: 主表恢复 v5 content，删除 v6 记录；模板小字恢复静态
UPDATE t_agent_prompt p
JOIN (SELECT agent_code, content FROM t_agent_prompt_version WHERE agent_code = 'xqzd_d1_report' AND version = '5') v
  ON v.agent_code = p.agent_code
SET p.content = v.content,
    p.version = '5',
    p.updated_at = NOW(),
    p.updated_by = 'system'
WHERE p.agent_code = 'xqzd_d1_report';

DELETE FROM t_agent_prompt_version WHERE agent_code = 'xqzd_d1_report' AND version = '6';

-- 模板小字恢复静态（幂等）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
  '<div class="mt-16 text-sm text-sub"><#list ai.reportData.priority as pr><#if pr.note?? && pr.note?has_content>${pr.note}</#if></#list></div>',
  '<div class="mt-16 text-sm text-sub">取舍说清楚：把增量时间投给化学，代价是数学不再追加投入、语文英语不搞突击。</div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%pr.note??%';