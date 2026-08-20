-- V50 回滚：删除 6 个志愿分析组件种子
DELETE FROM t_atb_component_definition_version WHERE component_code IN ('salary_trend_chart', 'employment_trend_chart', 'agent_check_card', 'agent_kv_card', 'agent_conclusion_card', 'agent_recommend_card');
DELETE FROM t_atb_component_definition_draft WHERE component_code IN ('salary_trend_chart', 'employment_trend_chart', 'agent_check_card', 'agent_kv_card', 'agent_conclusion_card', 'agent_recommend_card');
DELETE FROM t_atb_component_change_log WHERE component_code IN ('salary_trend_chart', 'employment_trend_chart', 'agent_check_card', 'agent_kv_card', 'agent_conclusion_card', 'agent_recommend_card');
DELETE FROM t_atb_component_definition WHERE component_code IN ('salary_trend_chart', 'employment_trend_chart', 'agent_check_card', 'agent_kv_card', 'agent_conclusion_card', 'agent_recommend_card');
