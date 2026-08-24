-- V58 rollback: 删除批 1 志愿分析组件种子批 2（5 组件，ATB 组件域四表全清）
-- 仅删 V58 注册的 5 个组件（report_page_header/footer、agent_insight_card、industry_bar_list、job_grid）
DELETE FROM t_atb_component_definition_version
WHERE component_code IN ('report_page_header', 'report_page_footer', 'agent_insight_card', 'industry_bar_list', 'job_grid');
DELETE FROM t_atb_component_definition_draft
WHERE component_code IN ('report_page_header', 'report_page_footer', 'agent_insight_card', 'industry_bar_list', 'job_grid');
DELETE FROM t_atb_component_change_log
WHERE component_code IN ('report_page_header', 'report_page_footer', 'agent_insight_card', 'industry_bar_list', 'job_grid');
DELETE FROM t_atb_component_definition
WHERE component_code IN ('report_page_header', 'report_page_footer', 'agent_insight_card', 'industry_bar_list', 'job_grid');
