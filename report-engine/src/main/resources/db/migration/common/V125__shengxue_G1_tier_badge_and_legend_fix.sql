-- V125: shengxue_G1 段位可视化/深度解读样式修复（用户审查修改意见 第2/3项）
-- 依据: 用户修改意见清单 ——
--  ① 深度解读"数学 T1 段｜…"标题中的 T 段标签丢失徽章样式（.tier 仅 font-weight:800 + t2~t5 四色，缺 t1/t6/t7）→ 改为完整七档圆角徽章（对齐 seg 调色板 T1紫→T7红）；
--  ② 可视化段位条 T1-T7 圆角格与右侧最终段位文字间距过大 → .seg-row gap 8→6、.seg-tag 左对齐并收窄；
--  ③ 底部图例"目标段位"色块为 #C9D2DE 浅灰（V109 图例 REPLACE 的 WHERE 守卫误写 stroke= 未匹配 style="background:" 而静默 0 行）→ 修正为琥珀 #F59E0B（与雷达目标多边形一致）并把文案"冲 L2 目标段位"收敛为"目标段位"（V110 意图同样未生效）。
-- 作用范围: 仅 shengxue_G1（xueqing_D1 为旧桌面模板，无 .tier/seg 结构）。
-- 幂等: 精确 REPLACE + 存在性守卫（每个 REPLACE 自身幂等）。
-- 回滚: V125_rollback.sql（从 report_template_backup_v125 恢复模板全文 + 版本号）。

-- 0) 备份模板全文（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v125 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V125 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v125 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v125 b WHERE b.template_code = t_report_template.template_code);

-- 1) 深度解读 T 段徽章（七档圆角胶囊，T1紫→T7红，浅底深字）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.tier{font-weight:800}.tier-t2{color:#1D4ED8}.tier-t3{color:#0891B2}.tier-t4{color:#059669}.tier-t5{color:#D97706}',
'.tier{display:inline-flex;align-items:center;justify-content:center;min-width:36px;padding:2px 8px;border-radius:999px;font-size:13px;font-weight:800;line-height:1.6;vertical-align:middle}
.tier-t1{background:#F3E8FF;color:#7C3AED}
.tier-t2{background:#DBEAFE;color:#1D4ED8}
.tier-t3{background:#D1FAE5;color:#047857}
.tier-t4{background:#CCFBF1;color:#0F766E}
.tier-t5{background:#FEF3C7;color:#B45309}
.tier-t6{background:#FFEDD5;color:#C2410C}
.tier-t7{background:#FEE2E2;color:#B91C1C}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.tier{font-weight:800}%'
  AND html_content NOT LIKE '%.tier-t1{background%';

-- 2) 段位条间距：.seg-row gap 8px→6px
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.seg-row{display:flex;align-items:center;gap:8px;padding:9px 0;border-bottom:1px solid #F2F4F8}',
'.seg-row{display:flex;align-items:center;gap:6px;padding:9px 0;border-bottom:1px solid #F2F4F8}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.seg-row{display:flex;align-items:center;gap:8px%';

-- 3) 段位条间距：.seg-tag 收窄并左对齐（贴近圆角格）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.seg-tag{flex:none;width:30px;font-size:11px;font-weight:800;text-align:right}',
'.seg-tag{flex:none;width:28px;font-size:11px;font-weight:800;text-align:left}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.seg-tag{flex:none;width:30px%';

-- 4) 图例目标段位色块 #C9D2DE→#F59E0B + 文案"冲 L2 目标段位"→"目标段位"（修正 V109/V110 未生效）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="chart-cap"><span><i style="background:var(--primary)"></i>当前段位</span><span><i style="background:#C9D2DE"></i>冲 L2 目标段位</span></div></div>',
'<div class="chart-cap"><span><i style="background:var(--primary)"></i>当前段位</span><span><i style="background:#F59E0B"></i>目标段位</span></div></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%background:#C9D2DE"></i>冲 L2 目标段位%';

-- 5) 版本号 +1（线上 2.21 → 2.22）
UPDATE t_report_template
SET version = '2.22'
WHERE template_code = 'shengxue_G1';
