-- V69: shengxue_G1 接入 score_rank 数据源（近3年省控线 + 省份规则），模板 2.2/2.5 改读数据服务
-- 背景: 用户要求 ① 特控线/本科线展示近3年，以数据服务为准，数据不全显"暂无数据"；
--       ② 新高考规则/政策解读同样以数据服务为准（score_rank.provinceRule），数据缺失显"暂无数据"。
--       score_rank(dataView=score_rank, params={gkInfoId}) 返回:
--         provinceControlLines[]: 近3年省控线（year/score/rank/batchName）
--         provinceRule: 省份填报规则（gkMode=3+1+2 / admissionMode=院校专业组 / aspirationNum / majorNum / isAdjust）
--         topColleges[]: 省内985/211/双一流
-- 实现: ① data_source_config 加 REMOTE score_rank 源（resultKey=scoreRank，gkInfoId 由 context 透传）；
--       ② 模板 2.2 全省数据基线: 读 scoreRank.provinceControlLines（近3年，逐年渲染，缺数据单元格显示"暂无"）；
--       ③ 模板 2.5 规则速览: 读 scoreRank.provinceRule（gkMode/admissionMode/志愿数/调剂建议），缺数据显示暂无。
-- 幂等: REPLACE 精确替换模板片段 + 整体覆写数据源（可重复执行）。
-- 回滚: V69_rollback.sql（从 report_ds_config_backup_v69 + 反向 REPLACE 恢复）

-- 1) 备份当前 data_source_config（幂等）
CREATE TABLE IF NOT EXISTS report_ds_config_backup_v69 (
  template_code VARCHAR(50) NOT NULL,
  data_source_config JSON NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V69 数据源配置备份 (shengxue_G1)';

INSERT IGNORE INTO report_ds_config_backup_v69 (template_code, data_source_config)
SELECT template_code, data_source_config
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_ds_config_backup_v69 b WHERE b.template_code = t_report_template.template_code);

-- 2) 数据源配置：getCurrentDate + score_weight_result + score_rank
UPDATE t_report_template
SET data_source_config = '{"sources": [
      {"type": "BUILTIN", "function": "getCurrentDate", "resultKey": "generateDate"},
      {"type": "REMOTE", "dataView": "score_weight_result", "resultKey": "scoreWeightResult"},
      {"type": "REMOTE", "dataView": "score_rank", "resultKey": "scoreRank"}
    ]}',
    version = '2.2'
WHERE template_code = 'shengxue_G1';

-- 3) 模板 2.2 全省数据基线：改读 scoreRank.provinceControlLines（近3年，缺数据显示"暂无"）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
  '<div class="card-header"><div><div class="card-title">这条赛道是什么格局？</div><div class="card-sub">广东省物理类分数线（2023-2026）</div></div><span class="tag tag-info">免费</span></div>
<#if ai.reportData.baseline?? && ai.reportData.baseline?is_sequence && (ai.reportData.baseline?size > 0)>
<table class="data-table"><thead><tr><th>年份</th><th>特控线</th><th>本科线</th></tr></thead><tbody>
<#list ai.reportData.baseline as b><tr><td>${b.year}</td><td>${b.special}</td><td>${b.undergraduate}</td></tr></#list>
</tbody></table>
<#else><div class="degraded">基线数据暂不可用。</div></#if>',
  '<div class="card-header"><div><div class="card-title">这条赛道是什么格局？</div><div class="card-sub">本省近3年省控线</div></div><span class="tag tag-info">免费</span></div>
<#if scoreRank?? && scoreRank.provinceControlLines?? && scoreRank.provinceControlLines?is_sequence && (scoreRank.provinceControlLines?size > 0)>
<table class="data-table"><thead><tr><th>年份</th><th>选科</th><th>批次</th><th>省控线</th><th>对应位次</th></tr></thead><tbody>
<#list scoreRank.provinceControlLines as l><tr><td>${l.year!\"暂无\"}</td><td>${l.typeName!\"暂无\"}</td><td>${l.batchName!\"暂无\"}</td><td>${l.score!\"暂无\"}</td><td>${l.rank!\"暂无\"}</td></tr></#list>
</tbody></table>
<#else><div class="degraded">暂无省控线数据。</div></#if>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%ai.reportData.baseline%';

-- 4) 模板 2.5 规则速览：改读 scoreRank.provinceRule（缺数据显示"暂无"）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
  '<div class="collapse"><div class="collapse-header">广东"3+1+2"模式与赋分规则<svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg></div>
<div class="collapse-body"><table class="data-table"><thead><tr><th>规则</th><th>一句话讲清</th></tr></thead><tbody>
<tr><td>广东模式"3+1+2"</td><td>语数外统考 + 物理/历史二选一 + 化学生物政治地理四选二</td></tr>
<tr><td>等级赋分</td><td>四选二科目按排名赋分，不按卷面分</td></tr>
<tr><td>批次与投档</td><td>本科批按"院校专业组"平行志愿投档</td></tr>
</tbody></table></div></div>',
  '<div class="collapse"><div class="collapse-header">${(scoreRank.provinceRule.gkMode)!\"\"}模式与投档规则<svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg></div>
<div class="collapse-body"><table class="data-table"><thead><tr><th>规则</th><th>一句话讲清</th></tr></thead><tbody>
<tr><td>高考模式</td><td>${(scoreRank.provinceRule.gkMode)!\"暂无\"}</td></tr>
<tr><td>投档模式</td><td>${(scoreRank.provinceRule.admissionMode)!\"暂无\"}</td></tr>
<tr><td>志愿数量</td><td>最多可填 ${(scoreRank.provinceRule.aspirationNum)!\"暂无\"} 个志愿，每志愿 ${(scoreRank.provinceRule.majorNum)!\"暂无\"} 个专业</td></tr>
<tr><td>调剂建议</td><td>${(scoreRank.provinceRule.isAdjust?? && scoreRank.provinceRule.isAdjust)?string(\"建议服从调剂\",\"不建议服从调剂\")}</td></tr>
</tbody></table></div></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%广东模式"3+1+2"%';