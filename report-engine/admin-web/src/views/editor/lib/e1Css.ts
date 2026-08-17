/**
 * E1 完整报告样式（迁移自 static/editor/editor-main.js E1_TEMPLATE_CSS）。
 * 保存模板时注入 htmlContent，保证发版后报告带完整样式。
 * 纯数据迁移，内容原样搬。
 */
export const E1_TEMPLATE_CSS = `

  @page { size: A4; margin: 14mm 12mm; @bottom-center { content: counter(page); font-size:10px; color:#9ca3af; } }
  * { margin:0; padding:0; }
  body { font-family:"PingFang SC","Microsoft YaHei","SimSun",sans-serif; color:#333; font-size:13px; line-height:1.8; }
  .page { width:794px; margin:0 auto; background:#ffffff; padding:28px 26px 40px 26px; }

  .report-header { background:#1f3d7a; border-radius:10px; padding:20px 24px; position:relative; }
  .report-header .rh-title { color:#ffffff; font-size:20px; font-weight:bold; letter-spacing:2px; }
  .report-header .rh-sub { color:#b9c8e8; font-size:11px; margin-top:6px; letter-spacing:1px; }
  .rh-badge { position:absolute; right:20px; top:20px; padding:3px 14px; border-radius:14px; font-size:12px; font-weight:bold; }
  .badge-ok { background:#22c55e; color:#fff; }
  .badge-risk { background:#f59e0b; color:#fff; }
  .badge-pending { background:#64748b; color:#fff; }

  .sec { margin-top:26px; page-break-inside:auto; }
  .card, .zny-card, .score-card, .chart-box { page-break-inside:avoid; }
  .sec-title-table { width:100%; border-collapse:collapse; }
  .sec-icon { width:26px; height:26px; border-radius:6px; color:#fff; font-size:13px; font-weight:bold; text-align:center; line-height:26px; }
  .sec-name { font-size:15px; font-weight:bold; color:#1f2937; padding-left:8px; }
  .sec-badge { display:inline-block; font-size:11px; color:#3b82f6; border:1px solid #93c5fd; border-radius:10px; padding:1px 10px; background:#eff6ff; line-height:18px; }

  .card { border:1px solid #e5e9f0; border-radius:10px; padding:14px 16px; margin-top:10px; background:#fff; }
  .text-justify { text-align:justify; }
  .hl-blue { color:#2563eb; font-weight:bold; }

  .check-item { margin-top:10px; }
  .check-table { width:100%; border-collapse:collapse; }
  .check-icon { width:22px; height:22px; border-radius:11px; color:#fff; text-align:center; line-height:22px; font-size:12px; font-weight:bold; }
  .ci-ok { background:#22c55e; } .ci-warn { background:#f59e0b; } .ci-risk { background:#ef4444; }
  .check-head { font-size:13px; font-weight:bold; color:#1f2937; padding-left:8px; }
  .check-body { margin:6px 0 0 30px; padding:8px 12px; background:#f8fafc; border:1px solid #eef1f6; border-radius:8px; color:#555; font-size:12px; }

  .major-head-table { width:100%; border-collapse:collapse; }
  .major-top { display:inline-block; background:#2563eb; color:#fff; border-radius:4px; font-size:12px; font-weight:bold; padding:2px 8px; white-space:nowrap; }
  .major-name { font-size:14px; font-weight:bold; color:#111827; padding-left:10px; }
  .major-cat { font-size:11px; color:#6b7280; padding-left:8px; }
  .major-freq { font-size:11px; color:#2563eb; text-align:right; }
  .sub-title-table { width:100%; border-collapse:collapse; margin-top:12px; }
  .sub-icon { width:20px; height:20px; border-radius:10px; color:#fff; text-align:center; line-height:20px; font-size:11px; }
  .sub-title { font-size:13px; font-weight:bold; color:#1f2937; padding-left:6px; }
  .quote-box { margin:8px 0 0 26px; padding:8px 12px; background:#f8fafc; border-left:3px solid #2563eb; border-radius:0 8px 8px 0; color:#555; font-size:12px; }

  .chart-box { border:1px solid #eef1f6; border-radius:10px; padding:12px; margin-top:10px; background:#fff; }
  .chart-legend { text-align:center; font-size:11px; color:#555; margin-bottom:6px; }
  .legend-dot { display:inline-block; width:16px; height:3px; border-radius:2px; vertical-align:middle; margin:0 4px 2px 12px; }

  .mdata-head-table { width:100%; border-collapse:collapse; }
  .mdata-dot { width:10px; height:10px; border-radius:5px; }
  .mdata-name { font-size:13px; font-weight:bold; padding-left:8px; color:#1f2937; }
  .mdata-tag { font-size:11px; color:#16a34a; border:1px solid #bbf7d0; background:#f0fdf4; border-radius:8px; padding:1px 8px; text-align:right; white-space:nowrap; }
  .data-3col { width:100%; border-collapse:collapse; margin-top:8px; }
  .data-3col td { width:33%; text-align:center; padding:4px 0; }
  .data-label { font-size:11px; color:#9ca3af; }
  .data-value { font-size:13px; font-weight:bold; color:#1f2937; }
  .note-box { margin-top:10px; background:#eff6ff; border-radius:8px; padding:8px 12px; font-size:11px; color:#3b6fd4; line-height:1.7; }

  .bar-row { margin-top:10px; }
  .bar-label-table { width:100%; border-collapse:collapse; }
  .bar-label { font-size:12px; color:#374151; }
  .bar-pct { font-size:12px; color:#6b7280; text-align:right; }
  .bar-track { background:#f1f3f7; border-radius:6px; height:12px; margin-top:4px; }
  .bar-fill { height:12px; border-radius:6px; }

  .job-grid { width:100%; border-collapse:separate; border-spacing:8px 8px; margin:2px -8px 0 -8px; }
  .job-cell { width:50%; vertical-align:top; }
  .job-card { border:1px solid #e5e9f0; border-radius:10px; padding:12px 14px; background:#fff; height:100%; }
  .job-name { font-size:13px; font-weight:bold; color:#1f2937; }
  .job-badge { font-size:10px; color:#2563eb; background:#eff6ff; border-radius:4px; padding:1px 6px; margin-left:6px; white-space:nowrap; }
  .job-salary { font-size:13px; font-weight:bold; color:#dc2626; margin-top:6px; }
  .job-req { font-size:11px; color:#6b7280; margin-left:8px; }
  .job-desc { font-size:11px; color:#555; margin-top:4px; line-height:1.6; }
  .tag { display:inline-block; font-size:10px; color:#4b5563; background:#f3f4f6; border-radius:4px; padding:0 6px; margin:6px 4px 0 0; line-height:16px; }

  .zny-card { border:1px solid #e5e9f0; border-radius:10px; margin-top:12px; background:#fff; }
  .zny-head { padding:12px 14px 8px 14px; }
  .zny-head-table { width:100%; border-collapse:collapse; }
  .zny-level { border-radius:6px; color:#fff; font-size:12px; font-weight:bold; padding:3px 10px; white-space:nowrap; }
  .zny-school { font-size:15px; font-weight:bold; color:#1f2937; padding-left:10px; }
  .zny-prob { font-size:12px; font-weight:bold; text-align:right; white-space:nowrap; }
  .zny-major { margin:0 14px; background:#f8fafc; border-radius:8px; padding:6px 12px; font-size:12px; color:#374151; }
  .rank-table { width:100%; border-collapse:collapse; margin-top:6px; }
  .rank-table td { text-align:center; border:1px solid #eef1f6; padding:5px 2px; background:#fff; }
  .rank-label { font-size:10px; color:#9ca3af; }
  .rank-value { font-size:12px; font-weight:bold; color:#1f2937; }
  .rank-cur .rank-value { color:#2563eb; }
  .zny-analysis { margin:8px 14px 12px 14px; font-size:11px; color:#6b7280; line-height:1.7; }
  .zny-body { padding:10px 14px 12px 14px; border-top:1px dashed #eef1f6; }

  .score-card { background:#1f3d7a; border-radius:12px; padding:20px 18px; margin-top:10px; color:#fff; text-align:center; }
  .score-title { font-size:14px; letter-spacing:1px; color:#dbe4f5; }
  .score-grade { font-size:26px; font-weight:bold; color:#ffd34d; margin-top:4px; }
  .score-3col { width:100%; border-collapse:separate; border-spacing:8px 0; margin-top:14px; }
  .score-3col td { width:33%; background:#2a4d92; border-radius:8px; padding:10px 6px; text-align:center; vertical-align:middle; }
  .score-num { font-size:15px; font-weight:bold; color:#ffffff; }
  .score-cap { font-size:10px; color:#b9c8e8; margin-top:2px; }
  .concl-num { width:20px; height:20px; border-radius:10px; background:#2563eb; color:#fff; font-size:11px; text-align:center; line-height:20px; font-weight:bold; }
  .tip-icon { width:20px; height:20px; border-radius:4px; background:#2563eb; color:#fff; font-size:11px; text-align:center; line-height:20px; }
  .footer-note { margin-top:30px; text-align:center; color:#9ca3af; font-size:10px; border-top:1px solid #eef1f6; padding-top:12px; }

  .fallback-card { background:#fff; border:1px solid #e5e9f0; border-radius:10px; padding:20px; margin-top:12px; page-break-inside:avoid; }
  .fallback-text { font-size:13px; color:#94a3b8; text-align:center; padding:12px 0; }
  .fallback-table { width:100%; border-collapse:collapse; margin-top:12px; }
  .fallback-table th { background:#f1f5f9; padding:8px 12px; text-align:left; font-size:12px; color:#475569; font-weight:bold; border-bottom:1px solid #e2e8f0; }
  .fallback-table td { padding:8px 12px; font-size:12px; border-bottom:1px solid #e2e8f0; color:#333; }
`
