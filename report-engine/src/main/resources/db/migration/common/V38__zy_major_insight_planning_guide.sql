-- ============================================================
-- V38: 志愿分析 zhiyuan_E1 模板 — 专业解读模块从"体检报告"转向"规划指南"
-- 优化方向（产品建议）：
--   1. 硬性门槛预警：色觉/限报理科文科/单科成绩要求（thresholdText）
--   2. 学科衔接分析：选科组合+优势科目→大学核心课程+衔接建议（subjectBridgeText）
--   3. 就业与深造画像：学历门槛+核心就业方向（careerPathText）
--   4. 志愿风险核验：性格/职业冲突→具体可行调整方案（riskCheckText）
-- 对应输出结构 ZyMajorInsightOutput.MajorInsight 字段变更 + buildZyMajorInsight prompt 变更。
-- 用 REPLACE 只替换专业解读板块 4 个子块，保留模板其余部分不变。
-- ============================================================

-- 备份当前模板内容到专用备份表（幂等：已存在则跳过）
CREATE TABLE IF NOT EXISTS report_template_backup_v38 LIKE t_report_template;
INSERT INTO report_template_backup_v38
SELECT * FROM t_report_template
WHERE template_code = 'zhiyuan_E1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v38 WHERE template_code = 'zhiyuan_E1');

-- 替换专业解读板块：旧 4 子块 → 新 4 维度
-- 外层块（<#if insight?size gt 0> ... <#else>...</#if>）整体替换，含内部 visionText/bodyText/intentText/evalText
UPDATE t_report_template
SET html_content = REPLACE(
  html_content,
  '<#if insight.visionText??>\n      <table class="sub-title-table"><tr>\n        <td style="width:20px;"><div class="sub-icon" style="background:#2563eb;">视</div></td>\n        <td class="sub-title">视力与体检要求解读</td>\n      </tr></table>\n      <div class="quote-box">${insight.visionText}</div>\n      </#if>',
  '<#if insight.thresholdText??>\n      <table class="sub-title-table"><tr>\n        <td style="width:20px;"><div class="sub-icon" style="background:#dc2626;">门</div></td>\n        <td class="sub-title">硬性门槛预警</td>\n      </tr></table>\n      <div class="quote-box">${insight.thresholdText}</div>\n      </#if>'
),
    version = version + 1
WHERE template_code = 'zhiyuan_E1' AND html_content LIKE '%visionText%';

UPDATE t_report_template
SET html_content = REPLACE(
  html_content,
  '<#if insight.bodyText??>\n      <table class="sub-title-table"><tr>\n        <td style="width:20px;"><div class="sub-icon" style="background:#0ea5e9;">身</div></td>\n        <td class="sub-title">身高与体能适应性</td>\n      </tr></table>\n      <div class="quote-box">${insight.bodyText}</div>\n      </#if>',
  '<#if insight.subjectBridgeText??>\n      <table class="sub-title-table"><tr>\n        <td style="width:20px;"><div class="sub-icon" style="background:#0ea5e9;">衔</div></td>\n        <td class="sub-title">学科衔接分析</td>\n      </tr></table>\n      <div class="quote-box">${insight.subjectBridgeText}</div>\n      </#if>'
)
WHERE template_code = 'zhiyuan_E1' AND html_content LIKE '%bodyText%';

UPDATE t_report_template
SET html_content = REPLACE(
  html_content,
  '<#if insight.intentText??>\n      <table class="sub-title-table"><tr>\n        <td style="width:20px;"><div class="sub-icon" style="background:#22c55e;">意</div></td>\n        <td class="sub-title">个人意向匹配度</td>\n      </tr></table>\n      <div class="quote-box">${insight.intentText}</div>\n      </#if>',
  '<#if insight.careerPathText??>\n      <table class="sub-title-table"><tr>\n        <td style="width:20px;"><div class="sub-icon" style="background:#22c55e;">职</div></td>\n        <td class="sub-title">就业与深造画像</td>\n      </tr></table>\n      <div class="quote-box">${insight.careerPathText}</div>\n      </#if>'
)
WHERE template_code = 'zhiyuan_E1' AND html_content LIKE '%intentText%';

UPDATE t_report_template
SET html_content = REPLACE(
  html_content,
  '<#if insight.evalText??>\n      <div class="quote-box" style="border-left-color:#22c55e; background:#f0fdf4;">\n        <span style="color:#16a34a; font-weight:bold;">&#9670; 个性化评价：</span>${insight.evalText}\n      </div>\n      </#if>',
  '<#if insight.riskCheckText??>\n      <div class="quote-box" style="border-left-color:#f59e0b; background:#fffbeb;">\n        <span style="color:#d97706; font-weight:bold;">&#9670; 志愿风险核验：</span>${insight.riskCheckText}\n      </div>\n      </#if>'
)
WHERE template_code = 'zhiyuan_E1' AND html_content LIKE '%evalText%';
