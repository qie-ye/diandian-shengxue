-- V126: shengxue_G1 新增底部固定操作栏（下载报告/转发报告）—— 用户审查修改意见 第4项
-- 依据: 用户修改意见清单 —— 报告底部"下载报告/转发报告"两个按钮需整体上移 14px。
--       线上模板当前无该操作栏（打印 CSS 已预留 .fixed-cta 隐藏选择器），按 .fixed-cta 意图新增：
--       position:fixed;bottom:14px（相对贴底整体上移 14px），@media print 隐藏（openhtmltopdf/chromium 出 PDF 零影响）。
-- 功能: 下载报告 → 解析当前 /html/{taskId} 拼 /download/{taskId} 打开；失败降级向宿主 postMessage(DD_REPORT_DOWNLOAD)。
--       转发报告 → 向宿主 postMessage(DD_REPORT_FORWARD)；宿主未监听时 mailto 兜底。
-- 作用范围: 仅 shengxue_G1。
-- 幂等: 精确 REPLACE + 存在性守卫（%fixed-cta%）。
-- 回滚: V126_rollback.sql（从 report_template_backup_v126 恢复模板全文 + 版本号）。

-- 0) 备份模板全文（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v126 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V126 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v126 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v126 b WHERE b.template_code = t_report_template.template_code);

-- 1) 注入 .fixed-cta 样式（锚定单行 .chart-cap i 规则，避免 CRLF/多行匹配问题）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.chart-cap i{display:inline-block;width:10px;height:10px;border-radius:3px;margin-right:4px;vertical-align:-1px}',
'.chart-cap i{display:inline-block;width:10px;height:10px;border-radius:3px;margin-right:4px;vertical-align:-1px}
.fixed-cta{position:fixed;bottom:14px;left:0;right:0;z-index:60;display:flex;gap:10px;padding:0 16px;box-sizing:border-box}
.fixed-cta .cta-btn{flex:1;height:44px;border-radius:22px;display:flex;align-items:center;justify-content:center;font-size:15px;font-weight:600;border:none;cursor:pointer;-webkit-tap-highlight-color:transparent}
.fixed-cta .cta-btn.download{background:var(--primary);color:#fff;box-shadow:0 4px 12px rgba(37,99,235,.3)}
.fixed-cta .cta-btn.forward{background:#fff;color:var(--primary);border:1.5px solid var(--primary)}
.fixed-cta .cta-btn:active{opacity:.85}
@media print{.fixed-cta{display:none!important}}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.chart-cap i{display:inline-block;width:10px;height:10px%'
  AND html_content NOT LIKE '%.fixed-cta{position:fixed%';

-- 2) 注入固定操作栏 HTML + 点击 JS（锚定 </body></html>）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'</body></html>',
'<div class="fixed-cta no-print"><button type="button" class="cta-btn download" onclick="ddReportDownload()">下载报告</button><button type="button" class="cta-btn forward" onclick="ddReportForward()">转发报告</button></div>
<script>/*DDCTA*/function ddReportDownload(){if(window.parent){try{window.parent.postMessage({type:"DD_REPORT_DOWNLOAD"},"*");return;}catch(e){}}try{var p=location.pathname||"";var i=p.indexOf("/html/");if(i>=0){var base=location.origin||"";location.href=(base?base:"")+p.slice(0,i)+"/download/"+p.slice(i+6);}}catch(e2){}}function ddReportForward(){if(window.parent){try{window.parent.postMessage({type:"DD_REPORT_FORWARD"},"*");return;}catch(e){}}try{location.href="mailto:?subject="+encodeURIComponent("点点升学 · 升学评估报告");}catch(e2){}}</script>
</body></html>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%</body></html>%'
  AND html_content NOT LIKE '%DDCTA%';

-- 3) 版本号 +1（2.22 → 2.23）
UPDATE t_report_template
SET version = '2.23'
WHERE template_code = 'shengxue_G1';
