-- V110: shengxue_G1 去除子卡片右上角标签 + 小字文案清理（内部术语不对家长端漏出）
-- 依据: 用户拍板 ——
--  ① 子卡片右上角「免费」「已解锁」标签全部去掉（3+5 处，card-header 内 span 整体移除）；
--  ② 小字清理（逐条审出的不合适文案）：
--     a. 「各科段位待 8084 分段后展示。」→ 内部服务名 8084 不应对家长端漏出；
--     b. 换算卡默认注「校排 → 校内百分位 → 省排占比换算（数据服务优先，缺数据显示暂无）」→ 内部取数逻辑术语，
--        改为家长可读口径「先看校内排名，再折算全省占比；数据缺失时显示暂无」；
--     c. 页脚「点点升学 · 升学评估 · D1」→ 内部代号 D1 去除；
--     d. 规则卡「暂无数据，规则数据接入中。」（2 处）→「暂无数据。」（"接入中"为内部研发状态措辞）；
--     e. 雷达图图例「冲 L2 目标段位」→「目标段位」（G1 段位体系是 T1-T7，L2 是 D1 院校层次概念，跨报告误用）。
-- 说明: V110 锚点基于 V109 应用后的 2.17 模板（雷达图图例行已被 V109 改为 #F59E0B），执行顺序必须 V109 → V110。
-- 幂等: 精确 REPLACE + 存在性守卫。
-- 回滚: V110_rollback.sql（从 report_template_backup_v110 恢复模板全文/数据源配置）。

-- 0) 备份模板全文 + 数据源配置（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v110 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  data_source_config JSON NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V110 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v110 (template_code, html_content, data_source_config, version)
SELECT template_code, html_content, data_source_config, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v110 b WHERE b.template_code = t_report_template.template_code);

-- 1) 去掉卡片右上角标签（免费 3 处 / 已解锁 5 处；card-header 结构保持闭合）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<span class="tag tag-info">免费</span></div>',
'</div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<span class="tag tag-info">免费</span>%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<span class="tag tag-info">已解锁</span></div>',
'</div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<span class="tag tag-info">已解锁</span>%';

-- 2a) 段位降级文案去内部服务名
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'各科段位待 8084 分段后展示。',
'暂无各科段位数据，成绩分段后展示。')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%8084 分段后展示%';

-- 2b) 换算卡默认注去内部取数术语
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'校排 → 校内百分位 → 省排占比换算（数据服务优先，缺数据显示暂无）',
'先看校内排名，再折算全省占比；数据缺失时显示暂无')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%（数据服务优先，缺数据显示暂无）%';

-- 2c) 页脚去内部代号 D1
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'点点升学 · 升学评估 · D1',
'点点升学 · 升学评估')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%升学评估 · D1%';

-- 2d) 规则卡「接入中」措辞（2 处形态）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'暂无数据，规则数据接入中。',
'暂无数据。')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%规则数据接入中。%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#else>暂无数据，规则数据接入中</#if>',
'<#else>暂无数据</#if>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%暂无数据，规则数据接入中<%';

-- 2e) 雷达图图例去 D1 概念（L2 为 D1 院校层次；G1 目标=上一段位，锚为 V109 应用后的 #F59E0B 图例行）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<i style="background:#F59E0B"></i>冲 L2 目标段位',
'<i style="background:#F59E0B"></i>目标段位')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%冲 L2 目标段位%';

-- 版本号 +1（V109 定版 2.17 → 2.18）
UPDATE t_report_template
SET version = '2.18'
WHERE template_code = 'shengxue_G1';
