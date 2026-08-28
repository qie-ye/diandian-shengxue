-- V100: shengxue_G1 段位图/雷达 —— 多份成绩取时间戳最新一份；数据源移除废弃的 score_weight_result
-- 依据: 用户拍板 + 《成绩等级模板引擎入参文档》——
--       ① 8084 新接口 GET /app-api/gk/score-weight/by-scores-id 由小程序调用（getScoreWeightByScoresIds），
--          分段结果（fullScore/segment→tier）由前端透传进 scores[].scores[]；旧 score_weight_result(execute-query) 废弃；
--       ② 成绩可能多份，取时间戳最新的一份画段位图/雷达（createTime → examDate 优先，无则第一份）；
--       ③ 小程序 buildSxpgSnapshot 已透传 exam 层 createTime/examDate（同批前端改动）。
-- 实现: ① 2.1 segList 构建前先选 latestExam（按 createTime/examDate 取最大，均空取第一份）；
--       ② data_source_config 移除 score_weight_result（REMOTE），保留 getCurrentDate/score_rank/province_control；
--       ③ 真实 tier 仍优先，无 tier 继续走 V88 的 AI 参考段位兜底（V89 提示词 v9 配合）。
-- 幂等: 精确 REPLACE + 存在性守卫（%latestExam% / %score_weight_result%）。
-- 回滚: V100_rollback.sql（从 report_template_backup_v100 + report_ds_config_backup_v100 恢复）。

-- 0) 备份模板 + 数据源（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v100 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V100 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v100 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v100 b WHERE b.template_code = t_report_template.template_code);

CREATE TABLE IF NOT EXISTS report_ds_config_backup_v100 (
  template_code VARCHAR(50) NOT NULL,
  data_source_config JSON NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V100 数据源配置备份 (shengxue_G1)';

INSERT IGNORE INTO report_ds_config_backup_v100 (template_code, data_source_config)
SELECT template_code, data_source_config
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_ds_config_backup_v100 b WHERE b.template_code = t_report_template.template_code);

-- 1) 模板 2.1：先选 latestExam（createTime/examDate 取最大，均空取第一份），再构建 segList
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#assign segList=[]><#list scores as exam><#list exam.scores![] as it><#if it?? && it.subjectName??><#assign segList=segList + [it]></#if></#list></#list>
<#if segList?size gt 0>',
'<#assign latestExam=scores[0]><#assign latestNum=-1>
<#list scores as exam><#assign examTs=""><#if exam.createTime?? && exam.createTime?has_content><#assign examTs=exam.createTime><#elseif exam.examDate?? && exam.examDate?has_content><#assign examTs=exam.examDate></#if><#assign examNum=-1><#if examTs?has_content><#assign examNum=(examTs?replace("[^0-9]","","r"))?number></#if><#if examNum gt latestNum><#assign latestNum=examNum><#assign latestExam=exam></#if></#list>
<#assign segList=[]><#list latestExam.scores![] as it><#if it?? && it.subjectName??><#assign segList=segList + [it]></#if></#list>
<#if segList?size gt 0>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<#assign segList=[]><#list scores as exam>%'
  AND html_content NOT LIKE '%latestExam%';

-- 2) 数据源：移除废弃的 score_weight_result（接口已改为 by-scores-id，由前端透传）
UPDATE t_report_template
SET data_source_config = '{"sources": [
      {"type": "BUILTIN", "function": "getCurrentDate", "resultKey": "generateDate"},
      {"type": "REMOTE", "dataView": "score_rank", "resultKey": "scoreRank"},
      {"type": "REMOTE", "dataView": "province_control", "resultKey": "provinceControl"}
    ]}'
WHERE template_code = 'shengxue_G1'
  AND data_source_config LIKE '%score_weight_result%';

-- 3) 版本号 +1（V88 定版 3.1 → 3.2）
UPDATE t_report_template
SET version = '3.2'
WHERE template_code = 'shengxue_G1';