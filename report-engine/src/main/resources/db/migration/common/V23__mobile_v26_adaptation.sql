-- V23: E1 模板移动端适配层 v2.6（小程序 web-view 自适应，PDF 零影响）
-- 版本变更: v1.3 → v1.4
-- 策略: 只加不改 —— 在 <head> 注入 viewport meta，在 </style> 前注入
--       @media screen and (max-width:768px) 适配层（v2.6 最终形态），
--       在 </body> 前注入职位卡标签沉底对齐 JS。
-- PDF 安全（金丝雀测试已实证零泄漏）:
--   · openhtmltopdf 渲染媒介为 print，@media screen 整块跳过；
--   · <script> 不执行、不参与渲染（openhtmltopdf 忽略），PDF 输出不变。
-- 回滚: 执行 V22 恢复 v1.3（适配层整体移除）。

-- ============================================================
-- 1. 注入 viewport meta + 移动端适配层 CSS
--    锚点: V19 的 '<meta charset="UTF-8"/><title>${reportTitle!...}</title><!-- THEME_CSS --><style>'
--    在 </style> 前（即 </head> 前）追加适配层
-- ============================================================
UPDATE t_report_template SET
  html_content = REPLACE(html_content,
    '</style>',
    '  /* ============================================================
     移动端适配层 v2.6 —— 仅小程序 web-view / 手机浏览器生效
     · @media screen 规则在 openhtmltopdf 中不生效（渲染媒介为 print，
       screen 规则整块跳过），PDF 输出不受影响（金丝雀测试已实证零泄漏）；
     · 桌面浏览器（>768px）不命中媒体查询，预览保持桌面版式；
     · v2.6 终态：字号/留白加大保证可读性；职位卡"单元格即卡片"
       （table 等高，不定死高度、不截断）；标签行沉底由 JS 补齐（可降级）。
     ============================================================ */
  @media screen and (max-width: 768px) {
    html, body { max-width:100%; overflow-x:hidden; }
    body { font-size:15px; line-height:1.85; }
    .page { width:auto; max-width:100%; padding:18px 14px 34px 14px; }
    .page div { word-wrap:break-word; overflow-wrap:break-word; }
    .page [style*="font-size:11px"] { font-size:12px !important; }
    .page [style*="font-size:12px"] { font-size:13px !important; }
    .report-header { padding:20px 16px; }
    .report-header .rh-title { font-size:19px; letter-spacing:1px; }
    .report-header .rh-sub { font-size:12px; margin-top:8px; }
    .sec { margin-top:34px; }
    .sec-icon { width:30px; height:30px; line-height:30px; font-size:14px; }
    .sec-name { font-size:16px; }
    .sec-badge { font-size:11px; padding:2px 10px; white-space:nowrap; }
    .card { padding:16px 14px; margin-top:12px; }
    .check-item { margin-top:14px; }
    .check-icon { width:24px; height:24px; line-height:24px; border-radius:12px; }
    .check-head { font-size:15px; }
    .check-body { font-size:14px; line-height:1.85; padding:10px 14px; margin-top:8px; }
    .major-head-table { table-layout:fixed; }
    .major-head-table td:nth-child(2) { width:40%; }
    .major-head-table td:nth-child(4) { width:66px; }
    .major-top { font-size:12px; padding:2px 8px; }
    .major-name { font-size:14px; padding-left:8px; }
    .major-cat { font-size:10px; padding-left:6px; }
    .major-freq { font-size:10px; }
    .sub-title { font-size:14px; }
    .quote-box { font-size:14px; line-height:1.85; padding:10px 14px; }
    .chart-box { padding:12px 8px; }
    .chart-box svg { width:100% !important; height:auto !important; }
    .chart-box img { width:100% !important; height:auto !important; }
    .chart-legend { font-size:12px; }
    .mdata-name { font-size:14px; }
    .mdata-tag { font-size:11px; }
    .data-3col td { padding:6px 0; }
    .data-label { font-size:11px; }
    .data-value { font-size:14px; }
    .note-box { font-size:12px; padding:10px 14px; line-height:1.8; }
    .bar-row { margin-top:14px; }
    .bar-label, .bar-pct { font-size:13px; }
    .bar-track, .bar-fill { height:14px; }
    .job-card { padding:12px 12px; }
    .job-name { font-size:13px; }
    .job-badge { font-size:10px; margin-left:4px; }
    .job-salary { font-size:13px; }
    .job-req { font-size:11px; }
    .job-desc { font-size:12px; line-height:1.7; }
    .tag { font-size:10px; padding:0 6px; line-height:17px; }
    .zny-head { padding:14px 14px 10px 14px; }
    .zny-school { font-size:15px; }
    .zny-prob { font-size:12px; }
    .zny-major { font-size:13px; padding:8px 12px; }
    .zny-body > div:first-child { font-size:12px !important; }
    .rank-table td { padding:8px 2px; }
    .rank-label { font-size:10px; }
    .rank-value { font-size:13px; }
    .zny-analysis { font-size:13px; line-height:1.8; }
    .zny-body { padding:12px 14px 14px 14px; }
    .score-card { padding:22px 14px; }
    .score-title { font-size:15px; }
    .score-grade { font-size:24px; margin-top:8px; }
    .score-3col td { padding:12px 4px; }
    .score-num { font-size:14px; }
    .score-cap { font-size:10px; }
    .footer-note { margin-top:26px; font-size:11px; }

    /* ==== v2.2 真机批注修正 ==== */
    /* 1) 第8/9节 tab（线上模板 .tabs/.tab-bar/.tab-btn/.tab-panel 方案）：
       一排均分、不换行，字号收紧防宽字体溢出 */
    .tab-bar { display:table; width:100%; table-layout:fixed; border-collapse:separate; border-spacing:6px 0; margin:12px -6px 0 -6px; }
    .tab-btn { display:table-cell; margin:0; padding:7px 2px; font-size:11px; text-align:center; white-space:nowrap; }

    /* 2) 职位卡 v2.5：单元格即卡片 —— table 布局天然等高同宽，
       不依赖 flex / height:100% / JS 测量，微信X5任意主题字体行为一致；
       不定死高度、不截断，内容多长卡片就多高 */
    .job-grid { table-layout:fixed; }
    .job-grid td.job-cell { border:1px solid #e5e9f0; border-radius:10px; background:#ffffff; padding:14px 13px; vertical-align:top; overflow-wrap:break-word; }
    .job-grid td.job-cell:empty { border:none; padding:0; }
    .job-grid .job-card { border:none; border-radius:0; padding:0; height:auto; display:flex; flex-direction:column; }
    .job-grid .job-card > div:last-child { margin-top:auto; }

    /* 3) 第10节学校名：flex 头行，校名横排；一行放不下时概率落第二行右对齐 */
    .zny-head-table, .zny-head-table tbody { display:block; }
    .zny-head-table tr { display:flex; flex-wrap:wrap; align-items:center; }
    .zny-head-table td { display:block; width:auto !important; text-align:left !important; }
    .zny-head-table td:nth-child(1) { white-space:nowrap; }
    .zny-head-table td:nth-child(2) { flex:1 1 auto; min-width:120px; }
    .zny-head-table td:nth-child(3) { margin-left:auto; white-space:nowrap; }
    .zny-level { font-size:11px; padding:3px 8px; }
    .zny-school { font-size:14px; }
    .zny-prob { font-size:11px; }

    /* 4) 专业头行对齐参考稿：TOP+名称+频次一行，类别挪第二行 */
    .major-head-table, .major-head-table tbody { display:block; }
    .major-head-table tr { display:flex; flex-wrap:wrap; align-items:center; }
    .major-head-table td { display:block; width:auto !important; text-align:left !important; padding:1px 0; }
    .major-head-table td:nth-child(2) { flex:1; }
    .major-head-table td:nth-child(3) { width:100% !important; }
    .major-name { font-size:15px; padding-left:8px; }
    .major-cat { font-size:11px; padding-left:0; }
    .major-freq { font-size:11px; white-space:nowrap; }
  }
  </style>')
WHERE template_code = 'zhiyuan_E1';

-- ============================================================
-- 2. 注入 viewport meta（head 内）
-- ============================================================
UPDATE t_report_template SET
  html_content = REPLACE(html_content,
    '<meta charset="UTF-8"/><title>',
    '<meta charset="UTF-8"/><meta name="viewport" content="width=device-width, initial-scale=1.0"/><title>')
WHERE template_code = 'zhiyuan_E1';

-- ============================================================
-- 3. 注入职位卡标签沉底对齐 JS（</body> 前）
--    锚点: V19 结尾 '</div></body></html>'
--    openhtmltopdf 不执行 JS，PDF 输出零影响
-- ============================================================
UPDATE t_report_template SET
  html_content = REPLACE(html_content,
    '</div></body></html>',
    '</div>
<script>
/* ==== 手机端职位卡标签沉底对齐（增强项） ====
   原理：JS 把同一行两张卡的内容高度补到一致（px 值，不用 height:100%），
   配合 CSS flex 的 margin-top:auto 让标签行沉底，两卡标签自然对齐。
   安全性：隐藏面板直接跳过、切 tab/旋转后自动重校；JS 不运行时页面保持原样，
   openhtmltopdf 不执行 JS，PDF 输出零影响 */
(function(){
  if (!document.querySelectorAll) return;
  function alignRow(tr){
    if (tr.offsetParent === null) return;
    var cards = tr.querySelectorAll(''.job-card'');
    if (cards.length < 2) return;
    var i, max = 0;
    for (i = 0; i < cards.length; i++) cards[i].style.minHeight = '''';
    for (i = 0; i < cards.length; i++) { var h = cards[i].offsetHeight; if (h > max) max = h; }
    for (i = 0; i < cards.length; i++) cards[i].style.minHeight = max + ''px'';
  }
  function alignAll(){
    var rows = document.querySelectorAll(''.job-grid tr'');
    for (var i = 0; i < rows.length; i++) alignRow(rows[i]);
  }
  if (document.readyState !== ''loading'') alignAll();
  window.addEventListener(''load'', alignAll);
  setTimeout(alignAll, 800);
  var rt = null;
  window.addEventListener(''resize'', function(){ if (rt) clearTimeout(rt); rt = setTimeout(alignAll, 200); });
  document.addEventListener(''click'', function(e){
    var t = e.target;
    while (t && t !== document.body) {
      if (t.classList && (t.classList.contains(''tab-btn'') || t.classList.contains(''tab-bar'') || t.classList.contains(''tabs''))) {
        setTimeout(alignAll, 60); setTimeout(alignAll, 260);
        return;
      }
      t = t.parentNode;
    }
  });
  document.addEventListener(''change'', function(){ setTimeout(alignAll, 60); });
})();
</script>
</body></html>')
WHERE template_code = 'zhiyuan_E1';

-- ============================================================
-- 4. 版本号
-- ============================================================
UPDATE t_report_template SET version = '1.4'
WHERE template_code = 'zhiyuan_E1';
