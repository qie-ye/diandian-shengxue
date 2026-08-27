-- V86: shengxue_G1 省控线改用真实数据（8.0 §4.11 province_control）+ 数据不全时兜底生成
-- 依据: 用户拍板 —— ① 省控线直接改用真实数据（dataView=province_control，按省份查，无需 gkInfoId，
--       返回 items[{batch,batchName,year,score,rank,scoreSection,diff}]）；② 真实数据不全时兜底生成
--       （AI 生成 baseline 参考线，再不行显示"暂无"）。
-- 数据源: 新增 REMOTE province_control → resultKey=provinceControl；params 由引擎 context 透传（province 已含，
--         ReportGenerationService 已加 student.enrollArea 兜底，见同版本 Java 改动）。
-- 模板 2.2: 优先级 ① provinceControl.items（真实省控线）→ ② scoreRank.provinceControlLines（8084 score_rank 近3年）
--          → ③ ai.reportData.baseline（AI 兜底生成，标注"数据暂缺，以下为智能体参考线"）→ ④ 暂无。
-- 幂等: 精确 REPLACE + 存在性守卫（%provinceControl.items%）。
-- 回滚: V86_rollback.sql（从 report_ds_config_backup_v86 + report_template_backup_v86 恢复）。

-- 0) 备份数据源配置 + 模板全文（幂等）
CREATE TABLE IF NOT EXISTS report_ds_config_backup_v86 (
  template_code VARCHAR(50) NOT NULL,
  data_source_config JSON NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V86 数据源配置备份 (shengxue_G1)';

INSERT IGNORE INTO report_ds_config_backup_v86 (template_code, data_source_config)
SELECT template_code, data_source_config
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_ds_config_backup_v86 b WHERE b.template_code = t_report_template.template_code);

CREATE TABLE IF NOT EXISTS report_template_backup_v86 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V86 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v86 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v86 b WHERE b.template_code = t_report_template.template_code);

-- 1) 数据源：新增 province_control（真实省控线，按省份）
UPDATE t_report_template
SET data_source_config = '{"sources": [
      {"type": "BUILTIN", "function": "getCurrentDate", "resultKey": "generateDate"},
      {"type": "REMOTE", "dataView": "score_weight_result", "resultKey": "scoreWeightResult"},
      {"type": "REMOTE", "dataView": "score_rank", "resultKey": "scoreRank"},
      {"type": "REMOTE", "dataView": "province_control", "resultKey": "provinceControl"}
    ]}'
WHERE template_code = 'shengxue_G1';

-- 2) 模板 2.2：真实省控线优先 → score_rank 近3年 → AI 兜底生成 → 暂无
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="card-header"><div><div class="card-title">这条赛道是什么格局？</div><div class="card-sub">本省近3年省控线</div></div><span class="tag tag-info">免费</span></div>
<#if scoreRank?? && scoreRank.provinceControlLines?? && scoreRank.provinceControlLines?is_sequence && (scoreRank.provinceControlLines?size > 0)>
<table class="data-table"><thead><tr><th>年份</th><th>选科</th><th>批次</th><th>省控线</th><th>对应位次</th></tr></thead><tbody>
<#list scoreRank.provinceControlLines as l><tr><td>${l.year!"暂无"}</td><td>${l.typeName!"暂无"}</td><td>${l.batchName!"暂无"}</td><td>${l.score!"暂无"}</td><td>${l.rank!"暂无"}</td></tr></#list>
</tbody></table>
<#else><div class="degraded">暂无省控线数据。</div></#if>',
'<div class="card-header"><div><div class="card-title">这条赛道是什么格局？</div><div class="card-sub">本省省控线（真实数据，缺失时智能体生成参考线）</div></div><span class="tag tag-info">免费</span></div>
<#assign ctrlLines=[]>
<#if provinceControl?? && provinceControl.items?? && provinceControl.items?is_sequence && (provinceControl.items?size > 0)><#assign ctrlLines=provinceControl.items>
<#elseif scoreRank?? && scoreRank.provinceControlLines?? && scoreRank.provinceControlLines?is_sequence && (scoreRank.provinceControlLines?size > 0)><#assign ctrlLines=scoreRank.provinceControlLines></#if>
<#if ctrlLines?size gt 0>
<#assign hasType=(ctrlLines[0].typeName??)>
<table class="data-table"><thead><tr><th>年份</th><#if hasType><th>选科</th></#if><th>批次</th><th>省控线</th><th>对应位次</th></tr></thead><tbody>
<#list ctrlLines as l><tr><td>${(l.year)!"暂无"}</td><#if hasType><td>${(l.typeName)!"暂无"}</td></#if><td>${(l.batchName)!"暂无"}</td><td>${(l.score)!"暂无"}</td><td>${(l.rank)!"暂无"}</td></tr></#list>
</tbody></table>
<#elseif ai.reportData?? && ai.reportData?is_hash && ai.reportData.baseline?? && ai.reportData.baseline?is_sequence && (ai.reportData.baseline?size > 0)>
<div class="text-sm text-sub mb-8">省控线数据暂缺，以下为智能体按公开政策生成的参考线。</div>
<table class="data-table"><thead><tr><th>年份</th><th>特控线</th><th>本科线</th></tr></thead><tbody>
<#list ai.reportData.baseline as b><tr><td>${(b.year)!"暂无"}</td><td>${(b.special)!"暂无"}</td><td>${(b.undergraduate)!"暂无"}</td></tr></#list>
</tbody></table>
<#else><div class="degraded">暂无省控线数据。</div></#if>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%本省近3年省控线%'
  AND html_content NOT LIKE '%provinceControl.items%';

-- 2b) 修复 2.5 调剂建议的 FTL 空安全 Bug（V69/V84 生成表达式在 scoreRank 或 scoreRank.provinceRule 缺失时抛异常，
--      导致整份报告渲染失败；8.0 文档注明省份规则查不到时 provinceRule 可能为空/缺失）。
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'${(scoreRank.provinceRule.isAdjust?? && scoreRank.provinceRule.isAdjust)?string("建议服从调剂","不建议服从调剂")}',
'${(scoreRank?? && scoreRank.provinceRule?? && scoreRank.provinceRule.isAdjust?? && scoreRank.provinceRule.isAdjust)?then("建议服从调剂","不建议服从调剂")}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%scoreRank.provinceRule.isAdjust?? && scoreRank.provinceRule.isAdjust)%'
  AND html_content NOT LIKE '%scoreRank?? && scoreRank.provinceRule.isAdjust??%';

-- 3) 版本号 +1（V85 定版 2.8 → 2.9）
UPDATE t_report_template
SET version = '2.9'
WHERE template_code = 'shengxue_G1';