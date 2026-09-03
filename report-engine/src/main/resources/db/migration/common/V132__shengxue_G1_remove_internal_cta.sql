-- V132: shengxue_G1 移除模板内置底部按钮 —— 与 zhiyuan_E1 对齐（按钮统一由小程序宿主页渲染）
-- 依据: 用户要求 —— 所有报告（手机端/电脑端）的"下载/转发"按钮完全统一为 zhiyuan_E1 现设计。
--       E1 模板本身无内置按钮，按钮由小程序宿主页 report-view.vue 渲染（白底蓝描边、纵向堆叠双按钮）。
--       G1 此前经 V126/V129（及 V130）在模板内注入了 fixed-cta 按钮，导致与宿主页按钮双层叠加、样式不一致。
-- 修复: 彻底移除 G1 模板内置的 fixed-cta HTML / DDCTA JS / 相关 CSS。
--       移除后 G1 与 E1/D1 等所有模板行为一致 —— 按钮仅来自宿主页，手机/电脑端样式由 report-view.vue 统一控制。
-- 作用范围: 仅 shengxue_G1。
-- 幂等: 精确 REPLACE + LIKE 守卫；同时兼容 V129 形态（线上现状）与 V130 形态（顺序执行 flyway 的环境）。
-- 回滚: V132_rollback.sql（从 report_template_backup_v132 恢复模板全文 + 版本号）。

-- 0) 备份模板全文（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v132 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V132 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v132 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v132 b WHERE b.template_code = t_report_template.template_code);

-- 1) 删除按钮 HTML + JS（V129 形态：线上现状，"下载报告/转发报告"）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="fixed-cta no-print"><button type="button" class="cta-btn download" onclick="ddReportDownload()">下载报告</button><button type="button" class="cta-btn forward" onclick="ddReportForward()">转发报告</button></div>
<script>/*DDCTA*/function ddReportDownload(){if(window.parent){try{window.parent.postMessage({type:"DD_REPORT_DOWNLOAD"},"*");return;}catch(e){}}try{var p=location.pathname||"";var i=p.indexOf("/html/");if(i>=0){var base=location.origin||"";location.href=(base?base:"")+p.slice(0,i)+"/download/"+p.slice(i+6);}}catch(e2){}}function ddReportForward(){if(window.parent){try{window.parent.postMessage({type:"DD_REPORT_FORWARD"},"*");return;}catch(e){}}try{location.href="mailto:?subject="+encodeURIComponent("点点升学 · 升学评估报告");}catch(e2){}}</script>
',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%class="cta-btn download"%';

-- 2) 删除按钮 HTML + JS（V130 形态："下载PDF/转发邮箱"，顺序执行 flyway 的环境）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="fixed-cta no-print"><div class="cta-row"><button type="button" class="cta-btn" onclick="ddReportDownload()">下载PDF</button><button type="button" class="cta-btn" onclick="ddReportForward()">转发邮箱</button></div></div>
<script>/*DDCTA*/function ddReportDownload(){if(window.parent){try{window.parent.postMessage({type:"DD_REPORT_DOWNLOAD"},"*");return;}catch(e){}}try{var p=location.pathname||"";var i=p.indexOf("/html/");if(i>=0){var base=location.origin||"";location.href=(base?base:"")+p.slice(0,i)+"/download/"+p.slice(i+6);}}catch(e2){}}function ddReportForward(){if(window.parent){try{window.parent.postMessage({type:"DD_REPORT_FORWARD"},"*");return;}catch(e){}}try{location.href="mailto:?subject="+encodeURIComponent("点点升学 · 升学评估报告");}catch(e2){}}</script>
',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%下载PDF%';

-- 3) 删除 V129 形态 CSS（线上现状）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta{position:fixed;bottom:14px;left:0;right:0;z-index:60;display:flex;flex-direction:column;gap:10px;padding:0 24px;box-sizing:border-box}
',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.fixed-cta{position:fixed;bottom:14px%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta .cta-btn{width:100%;height:36px;background:#fff;border-radius:18px;border:1px solid var(--primary);display:flex;align-items:center;justify-content:center;font-size:15px;font-weight:400;letter-spacing:1px;cursor:pointer;-webkit-tap-highlight-color:transparent}
',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.fixed-cta .cta-btn{width:100%;height:36px%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta .cta-btn.download{background:#fff;color:var(--primary)}
',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.fixed-cta .cta-btn.download%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta .cta-btn.forward{background:#fff;color:var(--primary)}
',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.fixed-cta .cta-btn.forward%';

-- 4) 删除 V130 形态 CSS（顺序执行 flyway 的环境）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta{position:fixed;bottom:0;left:0;right:0;z-index:60;padding:0 24px 14px;box-sizing:border-box;background:rgba(255,255,255,.95);backdrop-filter:blur(8px);-webkit-backdrop-filter:blur(8px);border-top:1px solid var(--border)}
',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.fixed-cta{position:fixed;bottom:0%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta .cta-row{display:flex;gap:12px}
',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.fixed-cta .cta-row%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta .cta-btn{flex:1;height:44px;border-radius:22px;background:#fff;color:var(--primary);border:1px solid var(--primary);display:flex;align-items:center;justify-content:center;font-size:15px;font-weight:500;cursor:pointer;-webkit-tap-highlight-color:transparent;transition:all .2s ease}
',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.fixed-cta .cta-btn{flex:1;height:44px%';

-- 5) 删除两种形态共用的 :active / @media print 行（REPLACE 全量替换，多处出现一并清除）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta .cta-btn:active{opacity:.85}
',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.fixed-cta .cta-btn:active{opacity:.85}%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta .cta-btn:active{opacity:.8}
',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.fixed-cta .cta-btn:active{opacity:.8}%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'@media print{.fixed-cta{display:none!important}}
',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%@media print{.fixed-cta{display:none!important}}%';

-- 6) 版本号 +1（2.26 → 2.27）
UPDATE t_report_template
SET version = '2.27'
WHERE template_code = 'shengxue_G1';
