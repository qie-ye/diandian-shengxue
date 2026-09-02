-- V129: shengxue_G1 可视化科目名间距收紧 + 底部按钮还原小程序标准样式（合并上线）
-- 依据: 用户反馈 ——
--   ① 可视化分析"科目名（如语文）↔ 成绩"间隔仍太宽，不协调 → .seg-name 44px 收紧为 32px；
--   ② 底部"下载/转发"按钮：此前 V126 新造的按钮样式/高度与小程序标准不符，回退为小程序标准样式
--      （白底蓝描边圆角、高36px、蓝字、纵向两个按钮），底部距离保持 +14px（bottom:14px）；
--   ③ 一并还原 V125 对段位条的无谓样式改动（.seg-row gap 8px、.seg-tag 右对齐 30px），仅保留科目名收紧。
-- 作用范围: 仅 shengxue_G1。
-- 幂等: 精确 REPLACE（锚点均为上一版实际内容；已应用后再次执行 0 匹配空转）+ 存在性守卫。
-- 回滚: V129_rollback.sql（从 report_template_backup_v129 恢复模板全文 + 版本号）。

-- 0) 备份模板全文（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v129 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V129 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v129 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v129 b WHERE b.template_code = t_report_template.template_code);

-- 1) 还原 V125 段位条样式：.seg-row gap 6px → 8px
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.seg-row{display:flex;align-items:center;gap:6px;padding:9px 0;border-bottom:1px solid #F2F4F8}',
'.seg-row{display:flex;align-items:center;gap:8px;padding:9px 0;border-bottom:1px solid #F2F4F8}')
WHERE template_code = 'shengxue_G1' AND html_content LIKE '%.seg-row{display:flex;align-items:center;gap:6px%';

-- 2) 还原 V125 段位条样式：.seg-tag 左对齐 28px → 右对齐 30px
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.seg-tag{flex:none;width:28px;font-size:11px;font-weight:800;text-align:left}',
'.seg-tag{flex:none;width:30px;font-size:11px;font-weight:800;text-align:right}')
WHERE template_code = 'shengxue_G1' AND html_content LIKE '%.seg-tag{flex:none;width:28px%';

-- 3) 科目名收紧：.seg-name width 44px → 32px（缩短"语文"与成绩间隔）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.seg-name{flex:none;width:44px;font-size:13px;font-weight:600}',
'.seg-name{flex:none;width:32px;font-size:13px;font-weight:600}')
WHERE template_code = 'shengxue_G1' AND html_content LIKE '%.seg-name{flex:none;width:44px%';

-- 4) 底部按钮还原小程序标准样式（白底蓝描边圆角、高36px、蓝字、纵向排列），底部距离保持 +14px
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta{position:fixed;bottom:14px;left:0;right:0;z-index:60;display:flex;gap:10px;padding:0 16px;box-sizing:border-box}',
'.fixed-cta{position:fixed;bottom:14px;left:0;right:0;z-index:60;display:flex;flex-direction:column;gap:10px;padding:0 24px;box-sizing:border-box}')
WHERE template_code = 'shengxue_G1' AND html_content LIKE '%.fixed-cta{position:fixed;bottom:14px%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta .cta-btn{flex:1;height:44px;border-radius:22px;display:flex;align-items:center;justify-content:center;font-size:15px;font-weight:600;border:none;cursor:pointer;-webkit-tap-highlight-color:transparent}',
'.fixed-cta .cta-btn{width:100%;height:36px;background:#fff;border-radius:18px;border:1px solid var(--primary);display:flex;align-items:center;justify-content:center;font-size:15px;font-weight:400;letter-spacing:1px;cursor:pointer;-webkit-tap-highlight-color:transparent}')
WHERE template_code = 'shengxue_G1' AND html_content LIKE '%.fixed-cta .cta-btn{flex:1;height:44px%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta .cta-btn.download{background:var(--primary);color:#fff;box-shadow:0 4px 12px rgba(37,99,235,.3)}',
'.fixed-cta .cta-btn.download{background:#fff;color:var(--primary)}')
WHERE template_code = 'shengxue_G1' AND html_content LIKE '%.fixed-cta .cta-btn.download{background:var(--primary)%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta .cta-btn.forward{background:#fff;color:var(--primary);border:1.5px solid var(--primary)}',
'.fixed-cta .cta-btn.forward{background:#fff;color:var(--primary)}')
WHERE template_code = 'shengxue_G1' AND html_content LIKE '%.fixed-cta .cta-btn.forward%';

-- 5) 版本号 +1（2.25 → 2.26）
UPDATE t_report_template
SET version = '2.26'
WHERE template_code = 'shengxue_G1';
