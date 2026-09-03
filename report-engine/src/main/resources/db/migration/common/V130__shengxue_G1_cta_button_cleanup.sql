-- V130: shengxue_G1 底部按钮清理 - 删除旧按钮残留，统一为新样式
-- 依据: 用户反馈 —— 底部出现两层按钮（旧"下载报告"占位块 + 新"下载PDF/转发邮箱"按钮）
-- 问题: V126 注入的旧按钮 HTML 没有被清理，与新按钮同时渲染
-- 修复: 1) 删除旧按钮 HTML；2) 注入新按钮 HTML；3) 更新样式
-- 作用范围: 仅 shengxue_G1。
-- 幂等: 精确 REPLACE + 存在性守卫。
-- 回滚: V130_rollback.sql。

-- 0) 备份模板全文（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v130 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V130 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v130 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v130 b WHERE b.template_code = t_report_template.template_code);

-- 1) 删除旧按钮 HTML（V126 注入的旧版本，没有 cta-row div）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="fixed-cta no-print"><button type="button" class="cta-btn download" onclick="ddReportDownload()">下载报告</button><button type="button" class="cta-btn forward" onclick="ddReportForward()">转发报告</button></div>',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<div class="fixed-cta no-print"><button type="button" class="cta-btn download"%';

-- 2) 删除旧按钮 JS（如果存在）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<script>/*DDCTA*/function ddReportDownload(){if(window.parent){try{window.parent.postMessage({type:"DD_REPORT_DOWNLOAD"},"*");return;}catch(e){}}try{var p=location.pathname||"";var i=p.indexOf("/html/");if(i>=0){var base=location.origin||"";location.href=(base?base:"")+p.slice(0,i)+"/download/"+p.slice(i+6);}}catch(e2){}}function ddReportForward(){if(window.parent){try{window.parent.postMessage({type:"DD_REPORT_FORWARD"},"*");return;}catch(e){}}try{location.href="mailto:?subject="+encodeURIComponent("点点升学 · 升学评估报告");}catch(e2){}}</script>',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<script>/*DDCTA*/function ddReportDownload()%';

-- 3) 更新样式：删除旧的 .fixed-cta 相关样式
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta{position:fixed;bottom:14px;left:0;right:0;z-index:60;display:flex;flex-direction:column;gap:10px;padding:0 24px;box-sizing:border-box}',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.fixed-cta{position:fixed;bottom:14px%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta .cta-btn{width:100%;height:36px;background:#fff;border-radius:18px;border:1px solid var(--primary);display:flex;align-items:center;justify-content:center;font-size:15px;font-weight:400;letter-spacing:1px;cursor:pointer;-webkit-tap-highlight-color:transparent}',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.fixed-cta .cta-btn{width:100%;height:36px%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta .cta-btn.download{background:#fff;color:var(--primary)}',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.fixed-cta .cta-btn.download{background:#fff%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta .cta-btn.forward{background:#fff;color:var(--primary)}',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.fixed-cta .cta-btn.forward{background:#fff%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.fixed-cta .cta-btn:active{opacity:.85}',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.fixed-cta .cta-btn:active{opacity:.85}%';

-- 4) 注入新样式（锚定 .chart-cap i 规则）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.chart-cap i{display:inline-block;width:10px;height:10px;border-radius:3px;margin-right:4px;vertical-align:-1px}',
'.chart-cap i{display:inline-block;width:10px;height:10px;border-radius:3px;margin-right:4px;vertical-align:-1px}
.fixed-cta{position:fixed;bottom:0;left:0;right:0;z-index:60;padding:0 24px 14px;box-sizing:border-box;background:rgba(255,255,255,.95);backdrop-filter:blur(8px);-webkit-backdrop-filter:blur(8px);border-top:1px solid var(--border)}
.fixed-cta .cta-row{display:flex;gap:12px}
.fixed-cta .cta-btn{flex:1;height:44px;border-radius:22px;background:#fff;color:var(--primary);border:1px solid var(--primary);display:flex;align-items:center;justify-content:center;font-size:15px;font-weight:500;cursor:pointer;-webkit-tap-highlight-color:transparent;transition:all .2s ease}
.fixed-cta .cta-btn:active{opacity:.8}
@media print{.fixed-cta{display:none!important}}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.chart-cap i{display:inline-block;width:10px;height:10px%'
  AND html_content NOT LIKE '%.fixed-cta{position:fixed;bottom:0%';

-- 5) 注入新按钮 HTML（锚定 </body></html>）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'</body></html>',
'<div class="fixed-cta no-print"><div class="cta-row"><button type="button" class="cta-btn" onclick="ddReportDownload()">下载PDF</button><button type="button" class="cta-btn" onclick="ddReportForward()">转发邮箱</button></div></div>
<script>/*DDCTA*/function ddReportDownload(){if(window.parent){try{window.parent.postMessage({type:"DD_REPORT_DOWNLOAD"},"*");return;}catch(e){}}try{var p=location.pathname||"";var i=p.indexOf("/html/");if(i>=0){var base=location.origin||"";location.href=(base?base:"")+p.slice(0,i)+"/download/"+p.slice(i+6);}}catch(e2){}}function ddReportForward(){if(window.parent){try{window.parent.postMessage({type:"DD_REPORT_FORWARD"},"*");return;}catch(e){}}try{location.href="mailto:?subject="+encodeURIComponent("点点升学 · 升学评估报告");}catch(e2){}}</script>
</body></html>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%</body></html>%'
  AND html_content NOT LIKE '%下载PDF%';

-- 6) 版本号 +1（2.26 → 2.27）
UPDATE t_report_template
SET version = '2.27'
WHERE template_code = 'shengxue_G1';
