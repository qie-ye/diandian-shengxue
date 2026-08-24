-- V57: xueqing_D1 段位结构图适配前端嵌套 scores 结构
-- 背景: 前端 buildXqzdSnapshot 上报的 scores 为嵌套 [{examName, scores:[{subjectName,score,classRank,schoolRank}]}]，
--       D1 模板原按扁平 {subject,score,full,tier} 处理，导致成绩无法展示（科目段位图渲染为空/报错）。
-- 修复: D1 段位结构图改为两层迭代 exam.scores[]，展示科目+得分；full/tier 暂置空（后续由数据服务 8084 提供）。
-- 幂等: 直接写入当前线上 v2.4 模板全文（含 V53/V54/V55 已固化改动），新环境部署后与之完全一致。
-- 回滚: V57_rollback.sql（从备份表恢复）

CREATE TABLE IF NOT EXISTS report_template_backup_v57 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V57 模板升级前备份 (xueqing_D1)';

INSERT IGNORE INTO report_template_backup_v57 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'xueqing_D1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v57 b WHERE b.template_code = t_report_template.template_code);

UPDATE t_report_template
SET html_content = '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0,user-scalable=no"/><title>${reportTitle!"高一学业定位与适应性诊断报告"}</title><style>
:root{--primary:#2563EB;--primary-hover:#1D4ED8;--primary-light:#EFF6FF;--success:#10B981;--success-bg:#ECFDF5;--warning:#F59E0B;--warning-bg:#FFFBEB;--danger:#EF4444;--danger-bg:#FEF2F2;--info:#3B82F6;--info-bg:#EFF6FF;--bg:#F8FAFC;--surface:#FFFFFF;--border:#E2E8F0;--text:#1F2937;--text-sub:#64748B;--text-muted:#94A3B8;--radius-sm:8px;--radius-md:12px;--radius-lg:16px;--radius-xl:24px;--shadow-sm:0 1px 2px rgba(15,23,42,.04);--shadow-md:0 4px 12px rgba(15,23,42,.08);--shadow-lg:0 12px 32px rgba(15,23,42,.12)}
*{box-sizing:border-box;margin:0;padding:0;-webkit-tap-highlight-color:transparent}
body{font-family:"PingFang SC","Hiragino Sans GB","Microsoft YaHei",sans-serif;background:var(--bg);color:var(--text);line-height:1.7;-webkit-font-smoothing:antialiased;padding-bottom:80px}
.container{max-width:480px;margin:0 auto;padding:0 16px}
.hero-bg{position:fixed;top:0;left:50%;transform:translateX(-50%);width:100%;max-width:480px;height:320px;background:linear-gradient(180deg,#EFF6FF 0%,var(--bg) 100%);pointer-events:none;z-index:-1}
.hero-bg::after{content:"";position:absolute;inset:0;background-image:radial-gradient(#CBD5E1 1px,transparent 1px);background-size:20px 20px;opacity:.35}
.top-nav{position:sticky;top:0;z-index:40;background:rgba(248,250,252,.92);backdrop-filter:blur(10px);border-bottom:1px solid var(--border)}
.nav-inner{max-width:480px;margin:0 auto;padding:10px 8px;display:flex;gap:6px;overflow-x:auto;scrollbar-width:none}
.nav-inner::-webkit-scrollbar{display:none}
.nav-item{flex:0 0 auto;padding:6px 14px;border-radius:999px;font-size:13px;color:var(--text-sub);text-decoration:none;white-space:nowrap;transition:all .2s ease}
.nav-item.active{background:var(--primary);color:#fff}
h1{font-size:28px;line-height:1.35;font-weight:700;letter-spacing:-0.02em}
h2{font-size:22px;line-height:1.4;font-weight:700}
h3{font-size:18px;line-height:1.45;font-weight:600}
h4{font-size:16px;line-height:1.5;font-weight:600}
p,li{font-size:15px;color:var(--text)}
.text-sub{color:var(--text-sub)}.text-muted{color:var(--text-muted)}.text-sm{font-size:13px}.text-xs{font-size:12px}
.mt-8{margin-top:8px}.mt-12{margin-top:12px}.mt-16{margin-top:16px}.mt-24{margin-top:24px}.mb-12{margin-bottom:12px}.mb-16{margin-bottom:16px}.mb-24{margin-bottom:24px}
.card{background:var(--surface);border:1px solid var(--border);border-radius:var(--radius-lg);box-shadow:var(--shadow-sm);padding:20px;margin-bottom:16px}
.card-header{display:flex;align-items:flex-start;justify-content:space-between;gap:12px;margin-bottom:12px}
.card-title{font-size:17px;font-weight:700;line-height:1.4}
.card-sub{font-size:13px;color:var(--text-sub);margin-top:4px}
.tag{display:inline-flex;align-items:center;gap:4px;padding:4px 10px;border-radius:999px;font-size:12px;font-weight:600}
.tag-info{background:var(--info-bg);color:#1D4ED8}
.tag-success{background:var(--success-bg);color:#047857}
.tag-warning{background:var(--warning-bg);color:#B45309}
.tag-danger{background:var(--danger-bg);color:#B91C1C}
.section{padding-top:24px}
.section-label{display:inline-flex;align-items:center;gap:8px;font-size:13px;font-weight:700;color:var(--primary);margin-bottom:12px}
.section-label .dot{width:8px;height:8px;border-radius:50%;background:var(--primary)}
.section-title{font-size:24px;font-weight:700;margin-bottom:6px}
.section-desc{font-size:14px;color:var(--text-sub);margin-bottom:16px}
.hero{padding:32px 0 24px;text-align:center}
.hero-badge{display:inline-flex;align-items:center;gap:6px;padding:6px 14px;background:var(--surface);border:1px solid var(--border);border-radius:999px;font-size:13px;color:var(--text-sub);margin-bottom:16px}
.hero h1{margin-bottom:10px}.hero .subtitle{font-size:16px;color:var(--text-sub);margin-bottom:24px}
.student-card{text-align:left;background:var(--surface);border:1px solid var(--border);border-radius:var(--radius-lg);box-shadow:var(--shadow-md);padding:20px}
.student-row{display:flex;justify-content:space-between;padding:8px 0;border-bottom:1px dashed var(--border);font-size:14px}
.student-row:last-child{border-bottom:none}
.student-row span:first-child{color:var(--text-sub)}
.student-row span:last-child{font-weight:600}
.summary-box{background:linear-gradient(135deg,#EFF6FF 0%,#DBEAFE 100%);border:1px solid #BFDBFE;border-radius:var(--radius-lg);padding:18px;font-size:15px;line-height:1.75;color:#1E3A8A}
.insight-list{display:flex;flex-direction:column;gap:12px}
.insight-item{display:flex;gap:12px;padding:16px;background:var(--surface);border:1px solid var(--border);border-radius:var(--radius-md)}
.insight-icon{flex:0 0 32px;width:32px;height:32px;border-radius:50%;display:grid;place-items:center}
.insight-icon.success{background:var(--success-bg);color:var(--success)}
.insight-icon.warning{background:var(--warning-bg);color:var(--warning)}
.insight-icon.danger{background:var(--danger-bg);color:var(--danger)}
.insight-icon.info{background:var(--info-bg);color:var(--info)}
.insight-body{flex:1}
.insight-label{font-size:13px;color:var(--text-sub);margin-bottom:2px}
.insight-value{font-size:16px;font-weight:700;line-height:1.45}
.insight-note{font-size:13px;color:var(--text-sub);margin-top:4px}
.data-table{width:100%;border-collapse:collapse;font-size:13px}
.data-table th,.data-table td{padding:10px 8px;text-align:left;border-bottom:1px solid var(--border)}
.data-table th{background:#F1F5F9;color:var(--text-sub);font-weight:600}
.data-table tr:last-child td{border-bottom:none}
.tier{font-weight:800}.tier-t2{color:#1D4ED8}.tier-t3{color:#0891B2}.tier-t4{color:#059669}.tier-t5{color:#D97706}
.seg-chart{margin:6px 0 16px}
.seg-row{display:flex;align-items:center;gap:8px;padding:9px 0;border-bottom:1px solid #F2F4F8}
.seg-row:last-child{border-bottom:none}
.seg-name{flex:none;width:44px;font-size:13px;font-weight:600}
.seg-score{flex:none;width:64px;font-size:12px;color:var(--text-sub);text-align:right}
.seg-track{flex:1;display:flex;gap:3px}
.seg-cell{flex:1;height:22px;border-radius:5px;background:#EEF1F5;display:flex;align-items:center;justify-content:center;font-size:9px;color:#B6BECB;font-weight:600}
.seg-cell.on{color:#fff;font-weight:800;font-size:10px;box-shadow:0 2px 6px rgba(0,0,0,.15);transform:scaleY(1.18)}
.seg-tag{flex:none;width:30px;font-size:11px;font-weight:800;text-align:right}
.seg-c1.on{background:linear-gradient(135deg,#8B5CF6,#7C4DEB)}
.seg-c2.on{background:linear-gradient(135deg,#3B82F6,#2F74E8)}
.seg-c3.on{background:linear-gradient(135deg,#10B981,#0CA172)}
.seg-c4.on{background:linear-gradient(135deg,#34C98E,#25B57B)}
.seg-c5.on{background:linear-gradient(135deg,#F59E0B,#EE8F00)}
.seg-c6.on{background:linear-gradient(135deg,#F97316,#EA6A0B)}
.seg-c7.on{background:linear-gradient(135deg,#EF4444,#E03232)}
.seg-t1{color:#7C4DEB}.seg-t2{color:#2F74E8}.seg-t3{color:#0CA172}.seg-t4{color:#1FA06B}.seg-t5{color:#D98A00}.seg-t6{color:#EA6A0B}.seg-t7{color:#E03232}
.chart-wrap{background:#FAFBFD;border:1px solid var(--border);border-radius:var(--radius-md);padding:14px 8px 8px;margin-top:16px}
.chart-cap{display:flex;justify-content:center;gap:16px;font-size:11px;color:var(--text-sub);padding:8px 0 4px}
.chart-cap i{display:inline-block;width:10px;height:10px;border-radius:3px;margin-right:4px;vertical-align:-1px}
.so-what{background:var(--info-bg);border-left:3px solid var(--info);border-radius:0 var(--radius-sm) var(--radius-sm) 0;padding:10px 12px;font-size:12.5px;color:#2C4A7A;margin-top:14px;line-height:1.7}
.pyramid{display:flex;flex-direction:column;gap:8px}
.pyramid-level{display:flex;align-items:center;gap:12px;padding:12px 14px;border-radius:var(--radius-md);border:1px solid var(--border);background:var(--surface)}
.pyramid-level.target{border-color:var(--primary);background:var(--primary-light)}
.pyramid-level.current{border-color:var(--success);background:var(--success-bg)}
.pyramid-level.safe{border-color:#D1D5DB;background:#F9FAFB}
.pyramid-badge{width:44px;height:44px;border-radius:50%;display:grid;place-items:center;font-weight:800;font-size:13px;flex:0 0 44px;background:#F1F5F9;color:var(--text-sub)}
.pyramid-level.target .pyramid-badge{background:var(--primary);color:#fff}
.pyramid-level.current .pyramid-badge{background:var(--success);color:#fff}
.pyramid-text{flex:1}
.pyramid-title{font-weight:700;font-size:15px}
.pyramid-school{font-size:12px;color:var(--text-sub)}
.pyramid-job{font-size:12px;color:var(--text-muted);margin-top:2px}
.pyramid-mark{font-size:11px;font-weight:700;padding:3px 8px;border-radius:999px;white-space:nowrap}
.pyramid-mark.target{background:var(--primary);color:#fff}
.pyramid-mark.current{background:var(--success);color:#fff}
.pyramid-mark.safe{background:#E5E7EB;color:#4B5563}
.collapse{border:1px solid var(--border);border-radius:var(--radius-md);overflow:hidden;margin-bottom:12px}
.collapse-header{width:100%;display:flex;align-items:center;justify-content:space-between;padding:14px 16px;background:var(--surface);border:none;font-size:15px;font-weight:600;color:var(--text)}
.collapse-body{max-height:0;overflow:hidden;transition:max-height .35s ease;background:var(--surface)}
.collapse.open .collapse-body{max-height:1200px;padding:0 16px 16px}
.action-card{border-left:4px solid var(--primary)}
.action-card .who-when{font-size:12px;color:var(--text-muted);margin-bottom:8px}
.action-card ul{padding-left:18px}.action-card li{margin-bottom:6px;color:var(--text)}
.habit-card{border-left:4px solid var(--warning);background:var(--warning-bg)}
.week-table{width:100%;border-collapse:collapse;font-size:13px}
.week-table th,.week-table td{padding:10px;border:1px solid var(--border);text-align:left}
.week-table th{background:#F1F5F9;color:var(--text-sub);width:28%}
.next-card{display:flex;gap:12px;align-items:flex-start;padding:16px;background:var(--surface);border:1px solid var(--border);border-radius:var(--radius-md);margin-bottom:12px}
.next-icon{flex:0 0 40px;width:40px;height:40px;border-radius:10px;background:var(--primary-light);color:var(--primary);display:grid;place-items:center}
.next-title{font-weight:700;font-size:15px}
.next-relation{font-size:13px;color:var(--text);font-weight:600;margin-top:4px}
.next-price{font-size:13px;color:var(--primary);font-weight:600;margin-top:4px}
.next-desc{font-size:13px;color:var(--text-sub);margin-top:4px}
.degraded{background:#FFF7ED;border:1px solid #FDBA74;border-radius:8px;padding:12px 14px;margin:10px 0;font-size:13px;color:#C2410C}
.animate{animation:fadeUp .5s ease-out both}
@keyframes fadeUp{from{opacity:0;transform:translateY(16px)}to{opacity:1;transform:translateY(0)}}
</style></head><body>
<div class="hero-bg"></div>
<nav class="top-nav"><div class="nav-inner"><a href="#overview" class="nav-item active">概览</a><a href="#l1" class="nav-item">结论</a><a href="#l2" class="nav-item">分析</a><a href="#l3" class="nav-item">解读</a><a href="#action" class="nav-item">行动</a></div></nav>
<main class="container">
<#assign deg="__AGENT_DEGRADED__">
<#-- ====== Section: Overview ====== -->
<section id="overview" class="section">
<div class="hero"><div class="hero-badge"><svg xmlns="http://www.w3.org/2000/svg" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/><line x1="16" y1="13" x2="8" y2="13"/><line x1="16" y1="17" x2="8" y2="17"/></svg>D1 诊断型报告</div>
<h1>高一学业定位与<br>适应性诊断报告</h1>
<p class="subtitle">第一次大考后，10 分钟知道孩子的全省坐标</p>
<div class="student-card">
<div class="student-row"><span>学生</span><span>${(student.name)!"-"}</span></div>
<div class="student-row"><span>学校班级</span><span>${(student.highSchoolName)!"-"} ${(student.className)!""}</span></div>
<div class="student-row"><span>数据节点</span><span><#if student.exam?? && student.exam != "">${student.exam} </#if>${(student.grade)!"-"}</span></div>
<div class="student-row"><span>报告日期</span><span>${(generateDate)!"-"} ${(student.date)!""}</span></div>
</div></div>
</section>
<#-- ====== Section: L1 — 核心结论 ====== -->
<section id="l1" class="section">
<div class="section-label"><span class="dot"></span>第一章 · 先知道答案</div>
<h2 class="section-title">核心结论</h2>
<p class="section-desc">约 30 秒读完，先抓重点</p>
<#if ai.reportData?? && ai.reportData?is_hash>

<div class="summary-box mb-16">${(ai.reportData.summary)!"报告生成中，请稍后查看。"}</div>
<div class="insight-list">
<div class="insight-item"><div class="insight-icon success"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M22 11.08V12a10 10 0 1 1-5.93-9.14"/><polyline points="22 4 12 14.01 9 11.01"/></svg></div><div class="insight-body"><div class="insight-label">孩子适应高中了吗？</div><div class="insight-value">适应指数 ${(ai.reportData.adaptability.score)!"-"}/100，${(ai.reportData.adaptability.label)!"-"}。</div><div class="insight-note">${(ai.reportData.adaptability.trend)!"-"}，${(ai.reportData.adaptability.note)!"-"}</div></div></div>
<div class="insight-item"><div class="insight-icon info"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 10c0 7-9 13-9 13s-9-6-9-13a9 9 0 0 1 18 0z"/><circle cx="12" cy="10" r="3"/></svg></div><div class="insight-body"><div class="insight-label">在全省大概什么位置？</div><div class="insight-value">预估全省同选科（${(ai.reportData.province.type)!"-"}）前 ${(ai.reportData.province.range)!"-"}</div><div class="insight-note">区间估算 · 信心徽标：${(ai.reportData.province.confidence)!"-"} · 置信度 ${(ai.reportData.province.confidenceValue)!"-"}</div></div></div>
<div class="insight-item"><div class="insight-icon warning"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"/><circle cx="12" cy="12" r="6"/><circle cx="12" cy="12" r="2"/></svg></div><div class="insight-body"><div class="insight-label">能冲什么层次的大学？</div><div class="insight-value">当前对应 ${(ai.reportData.target.current)!"-"}，建议目标 ${(ai.reportData.target.next)!"-"}</div><div class="insight-note">差距约 ${(ai.reportData.target.gapPoints)!"-"} 分，每科 3-4 分的事</div></div></div>
<div class="insight-item"><div class="insight-icon danger"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z"/><line x1="12" y1="9" x2="12" y2="13"/><line x1="12" y1="17" x2="12.01" y2="17"/></svg></div><div class="insight-body"><div class="insight-label">有什么要当心的？</div><div class="insight-value">${(ai.reportData.warning.text)!"-"}</div><div class="insight-note">${(ai.reportData.warning.detail)!"-"}</div></div></div>
<div class="insight-item"><div class="insight-icon info"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M9 18h6"/><path d="M10 22h4"/><path d="M12 2v1"/><path d="M12 7a5 5 0 0 0-5 5c0 2.5 2 4 2 6h6c0-2 2-3.5 2-6a5 5 0 0 0-5-5z"/></svg></div><div class="insight-body"><div class="insight-label">现在最该做什么？</div><div class="insight-value">① 用错题三问法吃透化学错题；② 家长本周找化学老师聊 15 分钟。</div><div class="insight-note">先别急着报班</div></div></div>
</div>

<#else><div class="degraded">该板块暂未生成。</div></#if>
</section>
<#-- ====== Section: L2 — 可视化分析 ====== -->
<section id="l2" class="section">
<div class="section-label"><span class="dot"></span>第二章 · 看明白依据</div>
<h2 class="section-title">可视化分析</h2>
<p class="section-desc">约 4 分钟，看懂数据背后的逻辑</p>
<#-- 2.1 段位结构图 -->
<div class="card"><div class="card-header"><div><div class="card-title">孩子的强弱科一目了然吗？</div><div class="card-sub">段位结构图：得分率 + 相对位次双锚定段位</div></div><span class="tag tag-info">免费</span></div>
<#if scores?? && scores?is_sequence && (scores?size > 0)>
<#assign subCnt=0><#list scores as exam><#assign subCnt=subCnt + (exam.scores![])?size></#list>
<#if subCnt gt 0>
<table class="data-table"><thead><tr><th>科目</th><th>得分</th></tr></thead><tbody>
<#list scores as exam><#list exam.scores![] as it><#if it?? && it.subjectName??><tr><td>${it.subjectName}</td><td>${it.score}</td></tr></#if></#list></#list>
</tbody></table>
<#else><div class="degraded">暂无科目成绩数据。</div></#if>
<#else><div class="degraded">暂无科目成绩数据。</div></#if>
</div>
<#-- 2.2-2.6: AI-driven sections -->
<#if ai.reportData?? && ai.reportData?is_hash>

<#-- 2.2 全省数据基线 -->
<div class="card"><div class="card-header"><div><div class="card-title">这条赛道是什么格局？</div><div class="card-sub">广东省物理类分数线（2023-2026）</div></div><span class="tag tag-info">免费</span></div>
<#if ai.reportData.baseline?? && ai.reportData.baseline?is_sequence && (ai.reportData.baseline?size > 0)>
<table class="data-table"><thead><tr><th>年份</th><th>特控线</th><th>本科线</th></tr></thead><tbody>
<#list ai.reportData.baseline as b><tr><td>${b.year}</td><td>${b.special}</td><td>${b.undergraduate}</td></tr></#list>
</tbody></table>
<#else><div class="degraded">基线数据暂不可用。</div></#if>
<div class="mt-12 text-sm text-sub">上本科越来越容易，上好大学还是那么难。中段分数，一分压倒上千人。</div></div>
<#-- 2.3 院校金字塔 -->
<div class="card"><div class="card-header"><div><div class="card-title">孩子站在金字塔哪一层？</div><div class="card-sub">每层附就业市场现实含义</div></div><span class="tag tag-info">免费</span></div>
<#if ai.reportData.pyramid?? && ai.reportData.pyramid?is_sequence && (ai.reportData.pyramid?size > 0)>
<div class="pyramid"><#list ai.reportData.pyramid as p>
<div class="pyramid-level ${(p.mark)!""}"><div class="pyramid-badge">${p.level}</div><div class="pyramid-text"><div class="pyramid-title">${p.name}</div><div class="pyramid-school">${p.schools}</div><div class="pyramid-job">${p.job}</div></div><#if p.mark=="target"><span class="pyramid-mark target">进步目标</span><#elseif p.mark=="current"><span class="pyramid-mark current">当前位置</span><#elseif p.mark=="safe"><span class="pyramid-mark safe">安全垫</span></#if></div>
</#list></div>
<#else><div class="degraded">金字塔数据暂不可用。</div></#if>
<div class="mt-16 text-sm text-sub">${(ai.reportData.target.gapPoints)!"-"} 分差距，分摊到六科每科 3-4 分——踮踮脚够得着。</div></div>
<#-- 2.4 换算过程 -->
<div class="card"><div class="card-header"><div><div class="card-title">这个结论靠谱吗？</div><div class="card-sub">校排 → 省排占比换算全过程</div></div><span class="tag tag-info">已解锁</span></div>
<p class="text-sm text-sub">${(ai.reportData.conversion.rank)!"-"} → 校内百分位 ${(ai.reportData.conversion.schoolPct)!"-"} → 预估全省占比 ${(ai.reportData.conversion.output)!"-"}<br>${(ai.reportData.conversion.note)!"结合本校近三年毕业生去向映射"}</p></div>
<#-- 2.5 规则速览 -->
<div class="card"><div class="card-header"><div><div class="card-title">新高考怎么考、怎么招？</div><div class="card-sub">高一首次附，可折叠</div></div><span class="tag tag-info">已解锁</span></div>
<div class="collapse"><div class="collapse-header">广东"3+1+2"模式与赋分规则<svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg></div>
<div class="collapse-body"><table class="data-table"><thead><tr><th>规则</th><th>一句话讲清</th></tr></thead><tbody>
<tr><td>广东模式"3+1+2"</td><td>语数外统考 + 物理/历史二选一 + 化学生物政治地理四选二</td></tr>
<tr><td>等级赋分</td><td>四选二科目按排名赋分，不按卷面分</td></tr>
<tr><td>批次与投档</td><td>本科批按"院校专业组"平行志愿投档</td></tr>
</tbody></table></div></div></div>
<#-- 2.6 兴趣测评 -->
<#if ai.reportData.interest??>
<div class="card"><div class="card-header"><div><div class="card-title">孩子的兴趣密码是什么？</div><div class="card-sub">霍兰德六型测评结果</div></div><span class="tag tag-info">已解锁</span></div>
<div class="insight-list">
<div class="insight-item"><div class="insight-icon info"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/></svg></div><div class="insight-body"><div class="insight-label">主导型</div><div class="insight-value">${(ai.reportData.interest.main)!"-"}</div><div class="insight-note">${(ai.reportData.interest.mainDesc)!"-"}</div></div></div>
<div class="insight-item"><div class="insight-icon info"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/></svg></div><div class="insight-body"><div class="insight-label">次导型</div><div class="insight-value">${(ai.reportData.interest.sub)!"-"}</div><div class="insight-note">${(ai.reportData.interest.subDesc)!"-"}</div></div></div>
</div></div>
</#if>
</#if>
</section>
<#-- ====== Section: L3 — 深度解读 ====== -->
<section id="l3" class="section">
<div class="section-label"><span class="dot"></span>第三章 · 读懂读透</div>
<h2 class="section-title">深度解读</h2>
<p class="section-desc">约 14 分钟，像是升学顾问和班主任一起开的小范围家长会</p>
<div class="card"><p class="text-sm text-sub" style="border-left:3px solid var(--warning);padding-left:12px;">以下分段画像来自调研报告对全省同分段学生的群体归纳，是假设不是判决。每科我们都把"闪光面"放在明面上。</p></div>
<#if ai.reportData?? && ai.reportData?is_hash>

<#-- 3.1 等级结构形态诊断 -->
<#if ai.reportData.diagnosis??><div class="card"><div class="card-title mb-12">六科等级摆在一起，看出什么门道？</div><div class="text-sm">${ai.reportData.diagnosis}</div></div></#if>
<#-- 3.2 六科画像 -->
<#if ai.reportData.portraits?? && ai.reportData.portraits?is_sequence>
<#list ai.reportData.portraits as p>
<div class="card"><div class="card-header"><div><div class="card-title">${p.subject} <span class="tier tier-${p.tier?lower_case}">${p.tier}</span> 段｜${(p.title)!"-"}</div><div class="card-sub">${(p.level)!"-"}</div></div></div>
<div class="text-sm" style="margin-bottom:12px;"><span class="text-sub" style="font-weight:600;">画像速览</span><br>${(p.quick)!"-"}</div>
<div class="text-sm" style="margin-bottom:12px;"><span class="text-sub" style="font-weight:600;">闪光面</span><br>${(p.shine)!"-"}</div>
<div class="text-sm"><span class="text-sub" style="font-weight:600;">给家长的话</span><br>${(p.parent)!"-"}</div>
</div>
</#list></#if>
<#-- 3.3 区间解读 -->
<#if ai.reportData.intervalNote??><div class="card"><div class="card-title mb-12">这个区间意味着什么？</div><p class="text-sm">${ai.reportData.intervalNote}</p></div></#if>
<#-- 3.4 提分性价比 -->
<#if ai.reportData.priority?? && ai.reportData.priority?is_sequence>
<div class="card"><div class="card-title mb-12">15-25 分从哪来？</div>
<table class="data-table"><thead><tr><th>优先级</th><th>科目</th><th>现状→目标</th><th>提分</th></tr></thead><tbody>
<#list ai.reportData.priority as pr><tr><td>${pr.rank}</td><td><strong>${pr.subject}</strong></td><td>${pr.from} → ${pr.to}</td><td>${pr.points}</td></tr></#list>
</tbody></table>
<div class="mt-16 text-sm text-sub">取舍说清楚：把增量时间投给化学，代价是数学不再追加投入、语文英语不搞突击。</div></div>
</#if>
</#if>
</section>
<#-- ====== Section: Action — 行动清单 ====== -->
<section id="action" class="section">
<div class="section-label"><span class="dot"></span>行动清单</div>
<h2 class="section-title">照着做就行</h2>
<p class="section-desc">本周要办的几件事 + 要慢慢养成的一件事</p>
<#if ai.reportData?? && ai.reportData?is_hash>

<#if ai.reportData.actions?? && ai.reportData.actions?is_sequence>
<#list ai.reportData.actions as a>
<div class="card action-card"><div class="who-when">${(a.who)!"-"} / ${(a.when)!"-"}</div><div class="card-title mb-12">${(a.title)!"-"}</div>
<#if a.items?? && a.items?is_sequence><ul class="text-sm"><#list a.items as i><li>${i}</li></#list></ul></#if>
</div>
</#list></#if>
<#if ai.reportData.habit??>
<div class="card habit-card"><div class="card-title mb-12">要慢慢养成的一件事</div>
<div class="text-sm">${(ai.reportData.habit.who)!"-"} / ${(ai.reportData.habit.when)!"-"}</div>
<p class="text-sm mt-8">${(ai.reportData.habit.item)!"-"}</p></div>
</#if>
<#if ai.reportData.weekPlan?? && ai.reportData.weekPlan?is_sequence>
<div class="card"><div class="card-title mb-12">一张能执行的周表</div>
<table class="week-table"><thead><tr><th>时段</th><th>安排</th></tr></thead><tbody>
<#list ai.reportData.weekPlan as w><tr><td>${w.time}</td><td><strong>${(w.plan)!"-"}</strong><#if w.note??><br><span class="text-xs text-sub">${w.note}</span></#if></td></tr></#list>
</tbody></table></div>
</#if>
<#if ai.reportData.next?? && ai.reportData.next?is_sequence>
<div class="card"><div class="card-title mb-12">推荐配套报告</div><div class="card-sub mb-16">基于本次诊断，这些报告能帮孩子持续定位、科学决策</div>
<#list ai.reportData.next as n>
<div class="next-card"><div class="next-icon"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M22 10v6M2 10l10-5 10 5-10 5z"/><path d="M6 12v5c3 3 9 3 12 0v-5"/></svg></div>
<div><div class="next-title">${(n.product)!"-"}</div><div class="next-relation">关联：${(n.relation)!"-"}</div><div class="next-price">${(n.price)!"-"}</div><div class="next-desc">${(n.desc)!"-"}</div></div></div>
</#list></div>
</#if>

<#else><div class="degraded">该板块暂未生成。</div></#if>
</section>
</main>
<div class="footer-note" style="text-align:center;color:#9ca3af;font-size:10px;border-top:1px solid #eef1f6;padding:12px;margin-top:16px;">点点升学 · 学情诊断 · D1 | 本报告基于历史数据与公开信息生成，仅供参考</div>
<script>/*D1NAV*/(function(){function d1nv(){var L=document.querySelectorAll(''.top-nav .nav-item'');var M={};
L.forEach(function(a){M[a.getAttribute(''href'').slice(1)]=a;});var S=Object.keys(M).map(function(id){return document.getElementById(id);}).filter(Boolean);function set(t){L.forEach(function(a){a.classList.toggle(''active'',a===t);});}L.forEach(function(a){a.addEventListener(''click'',function(){set(a);});});function os(){var y=window.scrollY+96,cur=S[0];S.forEach(function(s){if(!(s.offsetTop>y+0))cur=s;});if(cur&&M[cur.id])set(M[cur.id]);}window.addEventListener(''scroll'',os,{passive:true});os();}d1nv();})();</script>
</body></html>',
    version = '2.4'
WHERE template_code = 'xueqing_D1';
