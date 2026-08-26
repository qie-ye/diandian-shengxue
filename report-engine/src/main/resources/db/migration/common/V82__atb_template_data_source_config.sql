-- V82: ATB 模板数据源装配 - t_atb_template 加 data_source_config（score_rank/score_weight_result 硬数据接入）
-- 背景: D1 ATB 新树（shengxue_g1 v1.2）占比仍读 AI 预估；旧域 V69/V73 已接 score_rank 硬数据。
--       本迁移给 ATB 模板加数据源配置列，渲染前由 AtbDataAssembler 执行 REMOTE 装配进 ctx.data。
--       遵循对接原则: 数据一律从数据服务(8084)获取，report-engine 不直连业务库。
-- 回滚: V82_rollback.sql

ALTER TABLE t_atb_template
  ADD COLUMN data_source_config JSON NULL
  COMMENT '数据源配置(REMOTE dataView 等，渲染前由 AtbDataAssembler 装配进 data；scoreRank/scoreWeightResult 硬数据)'
  AFTER agent_config;

-- shengxue_g1（D1 高一学业评估）：接入 score_rank（位次/省排名占比/近3年省控线/省份规则/985·211）+ score_weight_result（各科段位）
UPDATE t_atb_template
SET data_source_config = '{"sources": [
      {"type": "REMOTE", "dataView": "score_weight_result", "resultKey": "scoreWeightResult"},
      {"type": "REMOTE", "dataView": "score_rank", "resultKey": "scoreRank"}
    ]}'
WHERE template_code = 'shengxue_g1'
  AND data_source_config IS NULL;
