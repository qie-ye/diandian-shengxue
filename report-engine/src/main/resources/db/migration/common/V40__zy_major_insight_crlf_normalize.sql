-- ============================================================
-- V40: 修复 V38 模板迁移因 CRLF/LF 行尾差异未生效的问题
-- 背景：V19 落库的 html_content 为 CRLF 行尾，V38 的 REPLACE 锚点仅用 LF(\n)，
--       MySQL 精确匹配导致 V38 未替换，线上库 zhiyuan_E1 仍是旧 key
--       (visionText/bodyText/intentText/evalText)。
-- 本迁移：先 CRLF->LF 归一化，再应用 V38 的 4 维度 REPLACE（幂等：无旧 key 则跳过）。
-- ============================================================

-- 备份当前模板（幂等：已存在则跳过）
CREATE TABLE IF NOT EXISTS report_template_backup_v40 LIKE t_report_template;
INSERT INTO report_template_backup_v40
SELECT * FROM t_report_template
WHERE template_code = 'zhiyuan_E1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v40 WHERE template_code = 'zhiyuan_E1');

UPDATE t_report_template
SET html_content = REPLACE(
    REPLACE(
        REPLACE(
            REPLACE(
                REPLACE(html_content, '\r\n', '\n'),
                '<#if insight.visionText??>\n      <table class="sub-title-table"><tr>\n        <td style="width:20px;"><div class="sub-icon" style="background:#2563eb;">视</div></td>\n        <td class="sub-title">视力与体检要求解读</td>\n      </tr></table>\n      <div class="quote-box">${insight.visionText}</div>\n      </#if>',
                '<#if insight.thresholdText??>\n      <table class="sub-title-table"><tr>\n        <td style="width:20px;"><div class="sub-icon" style="background:#dc2626;">门</div></td>\n        <td class="sub-title">硬性门槛预警</td>\n      </tr></table>\n      <div class="quote-box">${insight.thresholdText}</div>\n      </#if>'),
            '<#if insight.bodyText??>\n      <table class="sub-title-table"><tr>\n        <td style="width:20px;"><div class="sub-icon" style="background:#0ea5e9;">身</div></td>\n        <td class="sub-title">身高与体能适应性</td>\n      </tr></table>\n      <div class="quote-box">${insight.bodyText}</div>\n      </#if>',
            '<#if insight.subjectBridgeText??>\n      <table class="sub-title-table"><tr>\n        <td style="width:20px;"><div class="sub-icon" style="background:#0ea5e9;">衔</div></td>\n        <td class="sub-title">学科衔接分析</td>\n      </tr></table>\n      <div class="quote-box">${insight.subjectBridgeText}</div>\n      </#if>'),
        '<#if insight.intentText??>\n      <table class="sub-title-table"><tr>\n        <td style="width:20px;"><div class="sub-icon" style="background:#22c55e;">意</div></td>\n        <td class="sub-title">个人意向匹配度</td>\n      </tr></table>\n      <div class="quote-box">${insight.intentText}</div>\n      </#if>',
        '<#if insight.careerPathText??>\n      <table class="sub-title-table"><tr>\n        <td style="width:20px;"><div class="sub-icon" style="background:#22c55e;">职</div></td>\n        <td class="sub-title">就业与深造画像</td>\n      </tr></table>\n      <div class="quote-box">${insight.careerPathText}</div>\n      </#if>'),
    '<#if insight.evalText??>\n      <div class="quote-box" style="border-left-color:#22c55e; background:#f0fdf4;">\n        <span style="color:#16a34a; font-weight:bold;">&#9670; 个性化评价：</span>${insight.evalText}\n      </div>\n      </#if>',
    '<#if insight.riskCheckText??>\n      <div class="quote-box" style="border-left-color:#f59e0b; background:#fffbeb;">\n        <span style="color:#d97706; font-weight:bold;">&#9670; 志愿风险核验：</span>${insight.riskCheckText}\n      </div>\n      </#if>'),
    version = version + 1
WHERE template_code = 'zhiyuan_E1' AND html_content LIKE '%visionText%';

