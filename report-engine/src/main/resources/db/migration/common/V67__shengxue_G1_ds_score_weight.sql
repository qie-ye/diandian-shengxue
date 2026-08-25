-- V67: shengxue_G1 数据源接入 8084 score_weight_result（成绩权重测评，含 T1-T7 分段）
-- 背景: D1 新模版已挂 shengxue_G1（V65），段位结构图与智能体需要各科 full/rate/tier；
--       8084 数据服务 dataView=score_weight_result + params.bizId 返回 items[{subject,score,fullScore,segment}]。
--       前端提交报告时携带 bizId（gk_score_weight_result.biz_id，如 609），引擎从 context 透传调用 8084，
--       由 ReportGenerationService.mergeScoreWeightResult 按 subjectName 合并进 scores（补 full/rate/tier/segment）。
-- 说明: 保持既有 BUILTIN getCurrentDate 源不变，新增 REMOTE 源；channel/snapshotBuilder 不受影响。
-- 回滚: V67_rollback.sql（恢复仅 getCurrentDate 的数据源配置）

-- 备份当前 data_source_config（幂等，仅首执行时备份）
CREATE TABLE IF NOT EXISTS report_ds_config_backup_v67 (
  template_code VARCHAR(50) NOT NULL,
  data_source_config JSON NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V67 数据源配置备份 (shengxue_G1)';

INSERT IGNORE INTO report_ds_config_backup_v67 (template_code, data_source_config)
SELECT template_code, data_source_config
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_ds_config_backup_v67 b WHERE b.template_code = t_report_template.template_code);

-- 更新 shengxue_G1：加 REMOTE score_weight_result 源（bizId 由前端提交携带，引擎 context 透传）
UPDATE t_report_template
SET data_source_config = '{"sources": [
      {"type": "BUILTIN", "function": "getCurrentDate", "resultKey": "generateDate"},
      {"type": "REMOTE", "dataView": "score_weight_result", "resultKey": "scoreWeightResult"}
    ]}',
    version = '2.1'
WHERE template_code = 'shengxue_G1';