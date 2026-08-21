-- V53: 移除 xueqing_D1 模板中的 ?eval 调用，改为直接访问 ai.reportData 字段
-- 原因：SAFER_RESOLVER 禁用 ?eval 内置函数
-- 包含：
--   1. 移除所有 <#attempt><#assign d1=ai.reportData?eval> 行
--   2. 移除对应的 <#recover>...</#attempt> 块
--   3. 将所有 d1.xxx 引用替换为 ai.reportData.xxx
-- 回滚: V53_rollback.sql
-- 备份: 自动备份至 report_template_backup_v53 表

-- 1. 备份当前模板内容（幂等：仅首次执行备份）
CREATE TABLE IF NOT EXISTS report_template_backup_v53 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V53 模板升级前备份 (xueqing_D1)';

INSERT IGNORE INTO report_template_backup_v53 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'xueqing_D1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v53 b WHERE b.template_code = t_report_template.template_code);

-- 2. 执行模板升级
UPDATE t_report_template
SET html_content = REPLACE(
    REPLACE(
        REPLACE(
            REPLACE(
                REPLACE(html_content,
                    '<#attempt><#assign d1=ai.reportData?eval>', ''),
                '<#recover><div class="degraded">数据加载中，请稍后查看完整结论。</div></#attempt>', ''),
            '<#recover></#attempt>', ''),
        '<#recover><div class="degraded">行动清单数据加载中。</div></#attempt>', ''),
    'd1.', 'ai.reportData.'),
    version = '2.1'
WHERE template_code = 'xueqing_D1';