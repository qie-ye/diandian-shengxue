-- V78_rollback: 移除 D1 首批 3 个板块级业务组件

DELETE FROM t_atb_component_definition
WHERE component_code IN ('con_01_redlight','con_02_ratio_card','evi_03_conversion');

DELETE FROM t_atb_component_definition_version
WHERE component_code IN ('con_01_redlight','con_02_ratio_card','evi_03_conversion');

DELETE FROM t_atb_component_change_log
WHERE reason = 'REGISTER_BUSINESS_COMPONENT'
  AND component_code IN ('con_01_redlight','con_02_ratio_card','evi_03_conversion');
