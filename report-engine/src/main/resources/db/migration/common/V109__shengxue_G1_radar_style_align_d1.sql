-- V109: shengxue_G1 雷达图样式对齐 D1 版（仅样式，段位/目标计算逻辑不变）
-- 依据: 用户拍板 —— 参考 d1-report 雷达图改动，同步四处样式：
--  ① 当前段位圆点 r 4 → 2.5（蓝色 #2563EB 不变，6 科/9 科两分支共 15 处）；
--  ② 新增目标段位圆点 r=2.5 琥珀色 #F59E0B（D1 targetDots 同款；G1 原先无目标圆点）；
--  ③ 目标段位多边形 虚线灰 #C9D2DE / dasharray 4,3 → 琥珀 #F59E0B / 6 4；
--  ④ 当前多边形填充 0.15 → 0.12；图例目标色块 #C9D2DE → #F59E0B。
-- 说明: 目标段位仍取 max(1, T-1)（G1 既有口径，不动 D1 的 v<=2 不提目标逻辑）；标签布局沿用 G1 原坐标。
-- 幂等: 精确 REPLACE + 存在性守卫（锚点均唯一命中 2.16 模板；REPLACE 自身幂等）。
-- 回滚: V109_rollback.sql（从 report_template_backup_v108 恢复模板全文/数据源配置）。

-- 0) 备份模板全文 + 数据源配置（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v108 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  data_source_config JSON NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V109 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v108 (template_code, html_content, data_source_config, version)
SELECT template_code, html_content, data_source_config, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v108 b WHERE b.template_code = t_report_template.template_code);

-- 1) 当前段位圆点缩小（15 处一次性替换）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'r="4" fill="#2563EB"',
'r="2.5" fill="#2563EB"')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%r="4" fill="#2563EB"%';

-- 2) 当前多边形填充对齐 D1（0.15 → 0.12）+ 目标多边形琥珀虚线
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<polygon points="${curPts}" fill="rgba(37, 99, 235, 0.15)" stroke="#2563EB" stroke-width="2"/>',
'<polygon points="${curPts}" fill="rgba(37, 99, 235, 0.12)" stroke="#2563EB" stroke-width="2"/>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%fill="rgba(37, 99, 235, 0.15)"%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<polygon points="${targetPts}" fill="none" stroke="#C9D2DE" stroke-width="2" stroke-dasharray="4,3"/>',
'<polygon points="${targetPts}" fill="none" stroke="#F59E0B" stroke-width="2" stroke-dasharray="6 4"/>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%stroke="#C9D2DE" stroke-width="2" stroke-dasharray="4,3"%';

-- 3) 新增目标段位圆点（琥珀 #F59E0B，r=2.5，D1 targetDots 同款；坐标分支与当前圆点一致，半径用 tr）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'</#if></#list>
</svg>
<div class="chart-cap"><span><i style="background:var(--primary)"></i>当前段位</span><span><i style="background:#C9D2DE"></i>冲 L2 目标段位</span></div></div>',
'</#if></#list>
<#list 0..radarList?size-1 as i><#assign s=radarList[i]><#assign tn=s.tier?replace("T","")?number><#assign targetTn=((tn-1) gt 0)?then(tn-1,1)><#assign tr=R*(8-targetTn)/7>
<#if (radarCount lte 6)><#if i==0><circle cx="${cx}" cy="${cy-tr}" r="2.5" fill="#F59E0B"/><#elseif i==1><circle cx="${cx+tr*0.866}" cy="${cy-tr*0.5}" r="2.5" fill="#F59E0B"/><#elseif i==2><circle cx="${cx+tr*0.866}" cy="${cy+tr*0.5}" r="2.5" fill="#F59E0B"/><#elseif i==3><circle cx="${cx}" cy="${cy+tr}" r="2.5" fill="#F59E0B"/><#elseif i==4><circle cx="${cx-tr*0.866}" cy="${cy+tr*0.5}" r="2.5" fill="#F59E0B"/><#elseif i==5><circle cx="${cx-tr*0.866}" cy="${cy-tr*0.5}" r="2.5" fill="#F59E0B"/></#if>
<#else><#if i==0><circle cx="${cx}" cy="${cy-tr}" r="2.5" fill="#F59E0B"/><#elseif i==1><circle cx="${cx+tr*0.6428}" cy="${cy-tr*0.766}" r="2.5" fill="#F59E0B"/><#elseif i==2><circle cx="${cx+tr*0.9848}" cy="${cy-tr*0.1736}" r="2.5" fill="#F59E0B"/><#elseif i==3><circle cx="${cx+tr*0.866}" cy="${cy+tr*0.5}" r="2.5" fill="#F59E0B"/><#elseif i==4><circle cx="${cx+tr*0.342}" cy="${cy+tr*0.9397}" r="2.5" fill="#F59E0B"/><#elseif i==5><circle cx="${cx-tr*0.342}" cy="${cy+tr*0.9397}" r="2.5" fill="#F59E0B"/><#elseif i==6><circle cx="${cx-tr*0.866}" cy="${cy+tr*0.5}" r="2.5" fill="#F59E0B"/><#elseif i==7><circle cx="${cx-tr*0.9848}" cy="${cy-tr*0.1736}" r="2.5" fill="#F59E0B"/><#elseif i==8><circle cx="${cx-tr*0.6428}" cy="${cy-tr*0.766}" r="2.5" fill="#F59E0B"/></#if>
</#if></#list>
</svg>
<div class="chart-cap"><span><i style="background:var(--primary)"></i>当前段位</span><span><i style="background:#F59E0B"></i>冲 L2 目标段位</span></div></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%stroke="#C9D2DE"></i>冲 L2 目标段位%';

-- 版本号 +1（V107 定版 2.16 → 2.17）
UPDATE t_report_template
SET version = '2.17'
WHERE template_code = 'shengxue_G1';
