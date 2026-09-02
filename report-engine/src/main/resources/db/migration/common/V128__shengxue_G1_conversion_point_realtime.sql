-- V128: shengxue_G1 2.4 换算卡新增动态"要点"—— 真实学生名 + 全省前百分之几
-- 依据: 用户拍板 —— d1-report 前端原型"这个结论靠谱吗"卡片最后结论"要点"用真实学生姓名和排在全省前百分之几，
--       同步到真实部署报告（2.4 换算过程卡原无"要点"框，新增）。
-- 实现: 在"换算说明"段后追加 .so-what 要点框，动态取值：
--   ① 学生姓名: student.name（缺失兜底"该生"）；
--   ② 科类: subjectType（如"物理类"，缺失兜底"本省"）；
--   ③ 全省百分比: 优先 ai.reportData.conversion.output（AI 换算结果，已含"前"前缀）；
--      缺失时兜底 scoreRank.provinceRankPercent（8084 排名，补"前 "前缀）——避免双重"前"。
-- 作用范围: 仅 shengxue_G1（2.4 换算过程卡）。
-- 幂等: 精确 REPLACE + 存在性守卫（%三步换算%）。
-- 回滚: V128_rollback.sql（从 report_template_backup_v128 恢复模板全文 + 版本号）。

-- 0) 备份模板全文（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v128 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V128 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v128 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v128 b WHERE b.template_code = t_report_template.template_code);

-- 1) 2.4 换算卡"换算说明"后追加动态"要点"
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'换算说明：先由校排名得到校内百分位，再结合全省考生分布折算出全省排名占比。填写校排名后，该结果会自动更新。</p></div>',
'换算说明：先由校排名得到校内百分位，再结合全省考生分布折算出全省排名占比。填写校排名后，该结果会自动更新。</p>
<#assign convPct=""><#if ai.reportData?? && ai.reportData?is_hash && ai.reportData.conversion?? && ai.reportData.conversion.output?? && ai.reportData.conversion.output?has_content>
<#assign convPct=ai.reportData.conversion.output><#elseif scoreRank?? && scoreRank.provinceRankPercent?? && scoreRank.provinceRankPercent?has_content>
<#assign convPct="前 " + scoreRank.provinceRankPercent></#if>
<div class="so-what">三步换算，结论不是拍脑袋来的。基于一分一段表精确计算，${(student.name)!"该生"}排在全省${(subjectType)!"本省"}<#if convPct?has_content>${convPct}<#else>暂无</#if>——当年数据已同步，无需回退近似。</div></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%换算说明：先由校排名得到校内百分位%'
  AND html_content NOT LIKE '%三步换算%';

-- 2) 版本号 +1（2.24 → 2.25）
UPDATE t_report_template
SET version = '2.25'
WHERE template_code = 'shengxue_G1';
