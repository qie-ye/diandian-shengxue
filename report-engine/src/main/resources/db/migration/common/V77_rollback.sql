-- V77_rollback: 移除 D1 首批组件八要素 meta 登记
-- 回滚: JSON_REMOVE 顶层 meta + 删除对应改动日志

UPDATE t_atb_component_definition
SET payload = JSON_REMOVE(payload, '$.meta')
WHERE component_code IN ('student_info_card','pyramid_chart','report_page_header','report_page_footer');

DELETE FROM t_atb_component_change_log
WHERE reason = 'ADD_META_EIGHT_ELEMENTS'
  AND component_code IN ('student_info_card','pyramid_chart','report_page_header','report_page_footer');
