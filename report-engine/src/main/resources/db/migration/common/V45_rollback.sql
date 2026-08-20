-- V45 回滚：DROP 模板域四表 + 引用派生表（按依赖逆序）
-- 注意：执行前确认 t_atb_template 无业务数据（或已另行备份）
DROP TABLE IF EXISTS t_atb_component_ref;
DROP TABLE IF EXISTS t_atb_template_change_log;
DROP TABLE IF EXISTS t_atb_template_version;
DROP TABLE IF EXISTS t_atb_template_draft;
DROP TABLE IF EXISTS t_atb_template;
