-- V83_rollback: 占比/换算组件模板回退 v1.1 -> v1.0（不读 ctx.scoreRank）

UPDATE t_atb_component_definition cd
JOIN t_atb_component_definition_version v
  ON v.component_code = cd.component_code AND v.version = 'v1.0'
SET cd.payload = v.payload, cd.version = 'v1.0', cd.updated_by = 'SYSTEM', cd.updated_at = NOW()
WHERE cd.component_code IN ('con_02_ratio_card', 'evi_03_conversion');

DELETE FROM t_atb_component_definition_version
WHERE version = 'v1.1' AND component_code IN ('con_02_ratio_card', 'evi_03_conversion');

DELETE FROM t_atb_component_change_log
WHERE reason = 'READ_SCORE_RANK_HARD_DATA'
  AND component_code IN ('con_02_ratio_card', 'evi_03_conversion');
