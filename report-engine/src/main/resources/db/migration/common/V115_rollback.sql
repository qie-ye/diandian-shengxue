-- V115 回滚：恢复 xueqing_D3 旧 agent_config 与版本 + 删除 3 个新增 D3 场景 prompt 资产
-- 前提: V115 至少成功执行过一次备份（d3_role_backup_v115 有对应行）
-- 幂等: 按备份行/目标行存在为条件，重复执行零副作用

-- 1) 恢复 t_report_template 旧 agent_config（3 混合 Agent）与旧版本号
UPDATE t_report_template r
JOIN d3_role_backup_v115 b
  ON b.template_code = r.template_code
SET r.agent_config = b.old_agent_config,
    r.version = b.old_version
WHERE r.template_code = 'xueqing_D3';

-- 2) 删除 3 个新增 prompt 资产（主表 / 版本表 / 变更日志）
DELETE FROM t_agent_prompt
WHERE agent_code IN ('xqzd_d3_score_analysis','xqzd_d3_improve','xqzd_d3_plan');

DELETE FROM t_agent_prompt_version
WHERE agent_code IN ('xqzd_d3_score_analysis','xqzd_d3_improve','xqzd_d3_plan');

DELETE FROM t_agent_prompt_change_log
WHERE agent_code IN ('xqzd_d3_score_analysis','xqzd_d3_improve','xqzd_d3_plan')
  AND reason='T7_B2_D3_ROLE_ORCHESTRATION';

-- 3) 删除本迁移备份表（如需保留审计可注释掉本行）
DROP TABLE IF EXISTS d3_role_backup_v115;
