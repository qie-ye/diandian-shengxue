-- V82_rollback: 移除 ATB 模板数据源装配配置

UPDATE t_atb_template
SET data_source_config = NULL
WHERE template_code = 'shengxue_g1';

ALTER TABLE t_atb_template DROP COLUMN data_source_config;
