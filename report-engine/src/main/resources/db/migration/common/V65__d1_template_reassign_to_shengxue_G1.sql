-- V65: 新模版（高一学业定位与适应性诊断报告·移动端 D1）改挂 升学评估 shengxue_G1；
--      学情诊断 xueqing_D1 回退旧模版（V35 桌面 4-agent 版）
-- 决策: 产品拍板 —— ① 学情诊断 reportId=13 切回旧模版；② 新模版（单 agent xqzd_d1_report 移动端）
--       接到 升学评估 shengxue_G1（reportId=5）。
-- 实现思路:
--   1) 将 xueqing_D1 现行内容(新模版) 复制到 shengxue_G1
--      —— agent_config 引用 xqzd_d1_report：该 agent 由 AgentRegistry 从 t_agent_prompt(V52 种子) 动态注册/热加载，
--         零引擎代码改动（配置驱动，无 templateCode/agentCode 分支）；
--   2) xueqing_D1 从 report_template_backup_v51（V51 升级前备份 = V35 旧模版）恢复；
--   3) 路由字典修正（幂等 JSON_SET，兼容 V64 无论是否已应用）:
--      label=5 → shengxue_G1（channel/snapshotBuilder 保留 evaluate 原值）
--      label=13 → xueqing_D1
--   4) shengxue_G1 页脚归属文案 "学情诊断 · D1" → "升学评估 · D1"（新模版归升学评估）
-- 幂等: 备份按主键去重；复制/恢复/路由为无条件覆盖，重复执行结果一致。
-- 回滚: V65_rollback.sql（从 report_template_backup_v65_g1 / _d1_new / report_route_config_backup_v65 恢复）
-- 前置: 依赖 report_template_backup_v51 存在（V51_backup.sql 已随 V51 应用生成）；缺失时第 5 步 JOIN 静默跳过，
--       需人工从 V35__xueqing_report_upgrade.sql 原文恢复 xueqing_D1。
-- 注意: 按项目惯例（V35 注释同），migration 需在 fkw_ava 库手工执行 + 手工写 flyway history。

-- 1) 备份 shengxue_G1 现行整行（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v65_g1 (
  template_code VARCHAR(50) NOT NULL,
  template_name VARCHAR(100) NULL,
  category VARCHAR(20) NULL,
  html_content LONGTEXT NOT NULL,
  data_source_config JSON NULL,
  version VARCHAR(20) NOT NULL,
  status TINYINT NULL,
  version_gray_percent INT NULL,
  agent_gray_percent INT NULL,
  agent_config JSON NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V65 模板变更前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v65_g1 (template_code, template_name, category, html_content, data_source_config, version, status, version_gray_percent, agent_gray_percent, agent_config)
SELECT template_code, template_name, category, html_content, data_source_config, version, status, version_gray_percent, agent_gray_percent, agent_config
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v65_g1 b WHERE b.template_code = t_report_template.template_code);

-- 2) 备份 xueqing_D1 现行(新模版)整行（审计 + 回滚源，幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v65_d1_new (
  template_code VARCHAR(50) NOT NULL,
  template_name VARCHAR(100) NULL,
  category VARCHAR(20) NULL,
  html_content LONGTEXT NOT NULL,
  data_source_config JSON NULL,
  version VARCHAR(20) NOT NULL,
  status TINYINT NULL,
  version_gray_percent INT NULL,
  agent_gray_percent INT NULL,
  agent_config JSON NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V65 备份 (xueqing_D1 升级前=新模版)';

INSERT IGNORE INTO report_template_backup_v65_d1_new (template_code, template_name, category, html_content, data_source_config, version, status, version_gray_percent, agent_gray_percent, agent_config)
SELECT template_code, template_name, category, html_content, data_source_config, version, status, version_gray_percent, agent_gray_percent, agent_config
FROM t_report_template
WHERE template_code = 'xueqing_D1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v65_d1_new b WHERE b.template_code = t_report_template.template_code);

-- 3) 新模版复制到 shengxue_G1（必须先于第 5 步回退执行）
UPDATE t_report_template g
JOIN t_report_template d ON d.template_code = 'xueqing_D1'
SET g.html_content = d.html_content,
    g.data_source_config = d.data_source_config,
    g.agent_config = d.agent_config,
    g.version = '2.0',
    g.status = 2,
    g.version_gray_percent = 100,
    g.agent_gray_percent = 100
WHERE g.template_code = 'shengxue_G1';

-- 4) shengxue_G1 页脚归属文案修正（新模版归升学评估；内容源 V57 页脚为"学情诊断 · D1"）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
      '点点升学 · 学情诊断 · D1 | 本报告基于历史数据与公开信息生成，仅供参考',
      '点点升学 · 升学评估 · D1 | 本报告基于历史数据与公开信息生成，仅供参考')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%点点升学 · 学情诊断 · D1%';

-- 5) xueqing_D1 回退旧模版（V35 桌面 4-agent 版，来源 = V51 升级前备份）
UPDATE t_report_template d
JOIN report_template_backup_v51 b ON d.template_code = b.template_code
SET d.html_content = b.html_content,
    d.data_source_config = b.data_source_config,
    d.version = b.version,
    d.status = b.status,
    d.version_gray_percent = b.version_gray_percent,
    d.agent_gray_percent = b.agent_gray_percent,
    d.agent_config = b.agent_config
WHERE d.template_code = 'xueqing_D1';

-- 6) 路由字典备份 + 修正（兼容 V64 已应用/未应用两种状态）
CREATE TABLE IF NOT EXISTS report_route_config_backup_v65 (
  id BIGINT NOT NULL,
  dict_type VARCHAR(100) NOT NULL,
  label VARCHAR(50) NOT NULL,
  value TEXT,
  sort INT,
  status TINYINT,
  deleted CHAR(1) DEFAULT '0',
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V65 切流字典备份 (report_route_config / reportId 5,13)';

INSERT IGNORE INTO report_route_config_backup_v65 (id, dict_type, label, value, sort, status, deleted)
SELECT id, dict_type, label, value, sort, status, deleted
FROM system_dict_data
WHERE dict_type = 'report_route_config'
  AND label IN ('5', '13')
  AND deleted = 0
  AND NOT EXISTS (SELECT 1 FROM report_route_config_backup_v65 b WHERE b.id = system_dict_data.id);

-- 升学评估高一入口：新模版在 shengxue_G1 → 路由指回 G1
UPDATE system_dict_data
SET value = JSON_SET(value, '$.templateCode', 'shengxue_G1'),
    updater = 'admin',
    update_time = NOW()
WHERE dict_type = 'report_route_config'
  AND label = '5'
  AND deleted = 0;

-- 学情诊断高一入口：回退旧模版 → xueqing_D1（幂等保险）
UPDATE system_dict_data
SET value = JSON_SET(value, '$.templateCode', 'xueqing_D1'),
    updater = 'admin',
    update_time = NOW()
WHERE dict_type = 'report_route_config'
  AND label = '13'
  AND deleted = 0;