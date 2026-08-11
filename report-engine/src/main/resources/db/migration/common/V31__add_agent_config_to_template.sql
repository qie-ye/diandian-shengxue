-- V31: t_report_template 增加 agent_config 列
-- ReportTemplate 实体有 @Column(agent_config)，远端 DB 手动维护导致缺失，JPA 查询报错
-- 远端已手动加过该列，此迁移仅用于全新环境初始化 + 历史留档
ALTER TABLE t_report_template ADD COLUMN agent_config JSON DEFAULT NULL COMMENT 'Agent配置(JSON)' AFTER ai_schema;
