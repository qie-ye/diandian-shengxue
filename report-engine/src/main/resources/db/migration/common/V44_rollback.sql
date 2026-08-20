-- V44 回滚：DROP 组件域四表（按依赖逆序）
-- 注意：执行前确认 t_atb_component_definition 无业务数据（或已另行备份）
DROP TABLE IF EXISTS t_atb_component_change_log;
DROP TABLE IF EXISTS t_atb_component_definition_version;
DROP TABLE IF EXISTS t_atb_component_definition_draft;
DROP TABLE IF EXISTS t_atb_component_definition;
