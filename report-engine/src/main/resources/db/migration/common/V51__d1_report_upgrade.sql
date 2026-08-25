-- V51: 替换 xueqing_D1（高一学业定位与适应性诊断报告）为全新移动端 D1 报告
-- 改动说明：
--   1. 完整 D1 报告 HTML（移动端 max-width:480px，含段位结构图/雷达图/金字塔/画像/行动清单）
--   2. agent_config 改为单 agent xqzd_d1_report（结构化 JSON 输出，模板用 ?eval 解析）
--   3. data_source_config 不变（getCurrentDate）
--   4. version 升级至 2.0
-- 回滚: V51_rollback.sql；备份: V51_backup.sql
-- 注意: 线上若已存在 xueqing_D1 则为 UPDATE 替换；首次部署若不存在则跳过（由 V35 首次 INSERT）——幂等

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
<div class="student-row"><span>数据节点</span><span>${(student.exam)!"-"} ${(student.grade)!"-"}</span></div>
<div class="student-row"><span>报告日期</span><span>${(generateDate)!"-"} ${(student.date)!""}</span></div>
</div></div>
</section>
<#-- ====== Section: L1 — 核心结论 ====== -->
<section id="l1" class="section">
<div class="section-label"><span class="dot"></span>第一章 · 先知道答案</div>
<h2 class="section-title">核心结论</h2>
<p class="section-desc">约 30 秒读完，先抓重点</p>
<#if ai.reportData?? && ai.reportData != deg>
<#attempt><#assign d1=ai.reportData?eval>
<div class="summary-box mb-16">${(d1.summary)!"报告生成中，请稍后查看。"}</div>
<div class="insight-list">
<div class="insight-item"><div class="insight-icon success"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M22 11.08V12a10 10 0 1 1-5.93-9.14"/><polyline points="22 4 12 14.01 9 11.01"/></svg></div><div class="insight-body"><div class="insight-label">孩子适应高中了吗？</div><div class="insight-value">适应指数 ${(d1.adaptability.score)!"-"}/100，${(d1.adaptability.label)!"-"}。</div><div class="insight-note">${(d1.adaptability.trend)!"-"}，${(d1.adaptability.note)!"-"}</div></div></div>
<div class="insight-item"><div class="insight-icon info"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 10c0 7-9 13-9 13s-9-6-9-13a9 9 0 0 1 18 0z"/><circle cx="12" cy="10" r="3"/></svg></div><div class="insight-body"><div class="insight-label">在全省大概什么位置？</div><div class="insight-value">预估全省同选科（${(d1.province.type)!"-"}）前 ${(d1.province.range)!"-"}</div><div class="insight-note">区间估算 · 信心徽标：${(d1.province.confidence)!"-"} · 置信度 ${(d1.province.confidenceValue)!"-"}</div></div></div>
<div class="insight-item"><div class="insight-icon warning"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"/><circle cx="12" cy="12" r="6"/><circle cx="12" cy="12" r="2"/></svg></div><div class="insight-body"><div class="insight-label">能冲什么层次的大学？</div><div class="insight-value">当前对应 ${(d1.target.current)!"-"}，建议目标 ${(d1.target.next)!"-"}</div><div class="insight-note">差距约 ${(d1.target.gapPoints)!"-"} 分，每科 3-4 分的事</div></div></div>
<div class="insight-item"><div class="insight-icon danger"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z"/><line x1="12" y1="9" x2="12" y2="13"/><line x1="12" y1="17" x2="12.01" y2="17"/></svg></div><div class="insight-body"><div class="insight-label">有什么要当心的？</div><div class="insight-value">${(d1.warning.text)!"-"}</div><div class="insight-note">${(d1.warning.detail)!"-"}</div></div></div>
<div class="insight-item"><div class="insight-icon info"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M9 18h6"/><path d="M10 22h4"/><path d="M12 2v1"/><path d="M12 7a5 5 0 0 0-5 5c0 2.5 2 4 2 6h6c0-2 2-3.5 2-6a5 5 0 0 0-5-5z"/></svg></div><div class="insight-body"><div class="insight-label">现在最该做什么？</div><div class="insight-value">① 用错题三问法吃透化学错题；② 家长本周找化学老师聊 15 分钟。</div><div class="insight-note">先别急着报班</div></div></div>
</div>
<#recover><div class="degraded">数据加载中，请稍后查看完整结论。</div></#attempt>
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
<div class="seg-chart"><#list scores as s><#assign tn=s.tier?replace("T","")?number>
<div class="seg-row"><div class="seg-name">${s.subject}</div><div class="seg-score">${s.score}/${s.full}</div><div class="seg-track"><#list 1..7 as i><div class="seg-cell seg-c${i}<#if i==tn> on</#if>">T${i}</div></#list></div><div class="seg-tag seg-t${tn}">${s.tier}</div></div>
</#list></div>
<div class="chart-wrap"><svg viewBox="0 0 260 260" style="width:100%;max-width:320px;margin:0 auto;display:block">
<#-- 6-subject radar chart, center=(130,130), radius=80 -->
<#-- 固定网格线和坐标轴（和志愿分析一致，预写） -->
<#-- tier 1..7 background polygons -->
<polygon points="130,50 199.28,90 199.28,170 130,210 60.72,170 60.72,90" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,61.43 188.5,95.71 188.5,164.29 130,198.57 71.5,164.29 71.5,95.71" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,72.86 177.71,101.43 177.71,158.57 130,187.14 82.29,158.57 82.29,101.43" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,84.29 166.93,107.14 166.93,152.86 130,175.71 93.07,152.86 93.07,107.14" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,95.71 156.14,112.86 156.14,147.14 130,164.29 103.86,147.14 103.86,112.86" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,107.14 145.36,118.57 145.36,141.43 130,152.86 114.64,141.43 114.64,118.57" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,118.57 134.57,121.21 134.57,138.79 130,141.43 125.43,138.79 125.43,121.21" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<#-- 6 axis lines (中心到各顶点) -->
<line x1="130" y1="50" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="199.28" y1="90" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="199.28" y1="170" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="130" y1="210" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="60.72" y1="170" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="60.72" y1="90" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<#-- 科目标签（从scores读取科目名，if-else定6个固定位置，无三角函数） -->
<#list 0..scores?size-1 as i><#assign s=scores[i]>
<#if i==0><text x="130" y="44" text-anchor="middle" font-size="11" fill="#64748B">${s.subject}</text>
<#elseif i==1><text x="208" y="96" text-anchor="start" font-size="11" fill="#64748B">${s.subject}</text>
<#elseif i==2><text x="208" y="178" text-anchor="start" font-size="11" fill="#64748B">${s.subject}</text>
<#elseif i==3><text x="130" y="224" text-anchor="middle" font-size="11" fill="#64748B">${s.subject}</text>
<#elseif i==4><text x="52" y="178" text-anchor="end" font-size="11" fill="#64748B">${s.subject}</text>
<#elseif i==5><text x="52" y="96" text-anchor="end" font-size="11" fill="#64748B">${s.subject}</text>
</#if></#list>
<#-- 当前多边形（从scores读tier，if-else定6个顶点位置，纯算术无三角函数） -->
<#assign cx=130 cy=130 R=80>
<#assign curPts=""><#assign targetPts="">
<#list 0..scores?size-1 as i><#assign s=scores[i]><#assign tn=s.tier?replace("T","")?number><#assign r=R*(8-tn)/7>
<#assign targetTn=((tn-1) gt 0)?then(tn-1,1)><#assign tr=R*(8-targetTn)/7>
<#if i==0><#assign curPts=curPts + "${cx},${cy-r} "><#assign targetPts=targetPts + "${cx},${cy-tr} ">
<#elseif i==1><#assign curPts=curPts + "${cx+r*0.866},${cy-r*0.5} "><#assign targetPts=targetPts + "${cx+tr*0.866},${cy-tr*0.5} ">
<#elseif i==2><#assign curPts=curPts + "${cx+r*0.866},${cy+r*0.5} "><#assign targetPts=targetPts + "${cx+tr*0.866},${cy+tr*0.5} ">
<#elseif i==3><#assign curPts=curPts + "${cx},${cy+r} "><#assign targetPts=targetPts + "${cx},${cy+tr} ">
<#elseif i==4><#assign curPts=curPts + "${cx-r*0.866},${cy+r*0.5} "><#assign targetPts=targetPts + "${cx-tr*0.866},${cy+tr*0.5} ">
<#elseif i==5><#assign curPts=curPts + "${cx-r*0.866},${cy-r*0.5} "><#assign targetPts=targetPts + "${cx-tr*0.866},${cy-tr*0.5} ">
</#if></#list>
<polygon points="${curPts}" fill="rgba(37, 99, 235, 0.15)" stroke="#2563EB" stroke-width="2"/>
<polygon points="${targetPts}" fill="none" stroke="#C9D2DE" stroke-width="2" stroke-dasharray="4,3"/>
<#-- 顶点圆点 -->
<#list 0..scores?size-1 as i><#assign s=scores[i]><#assign tn=s.tier?replace("T","")?number><#assign r=R*(8-tn)/7>
<#if i==0><circle cx="${cx}" cy="${cy-r}" r="4" fill="#2563EB"/>
<#elseif i==1><circle cx="${cx+r*0.866}" cy="${cy-r*0.5}" r="4" fill="#2563EB"/>
<#elseif i==2><circle cx="${cx+r*0.866}" cy="${cy+r*0.5}" r="4" fill="#2563EB"/>
<#elseif i==3><circle cx="${cx}" cy="${cy+r}" r="4" fill="#2563EB"/>
<#elseif i==4><circle cx="${cx-r*0.866}" cy="${cy+r*0.5}" r="4" fill="#2563EB"/>
<#elseif i==5><circle cx="${cx-r*0.866}" cy="${cy-r*0.5}" r="4" fill="#2563EB"/>
</#if></#list>
</svg>
<div class="chart-cap"><span><i style="background:var(--primary)"></i>当前段位</span><span><i style="background:#C9D2DE"></i>冲 L2 目标段位</span></div></div>
<div class="so-what">结构形态：<strong>主科强＋首选稳＋再选单点塌陷</strong>——四种偏科形态里最好办的一种。不看结构，您只知道"化学不好"；看了结构，您知道"只有化学不好"。</div>
<#else><div class="degraded">暂无科目成绩数据。</div></#if>
</div>
<#-- 2.2-2.6: AI-driven sections -->
<#if ai.reportData?? && ai.reportData != deg>
<#attempt><#assign d1=ai.reportData?eval>
<#-- 2.2 全省数据基线 -->
<div class="card"><div class="card-header"><div><div class="card-title">这条赛道是什么格局？</div><div class="card-sub">广东省物理类分数线（2023-2026）</div></div><span class="tag tag-info">免费</span></div>
<#if d1.baseline?? && d1.baseline?is_sequence && (d1.baseline?size > 0)>
<table class="data-table"><thead><tr><th>年份</th><th>特控线</th><th>本科线</th></tr></thead><tbody>
<#list d1.baseline as b><tr><td>${b.year}</td><td>${b.special}</td><td>${b.undergraduate}</td></tr></#list>
</tbody></table>
<#else><div class="degraded">基线数据暂不可用。</div></#if>
<div class="mt-12 text-sm text-sub">上本科越来越容易，上好大学还是那么难。中段分数，一分压倒上千人。</div></div>
<#-- 2.3 院校金字塔 -->
<div class="card"><div class="card-header"><div><div class="card-title">孩子站在金字塔哪一层？</div><div class="card-sub">每层附就业市场现实含义</div></div><span class="tag tag-info">免费</span></div>
<#if d1.pyramid?? && d1.pyramid?is_sequence && (d1.pyramid?size > 0)>
<div class="pyramid"><#list d1.pyramid as p>
<div class="pyramid-level ${(p.mark)!""}"><div class="pyramid-badge">${p.level}</div><div class="pyramid-text"><div class="pyramid-title">${p.name}</div><div class="pyramid-school">${p.schools}</div><div class="pyramid-job">${p.job}</div></div><#if p.mark=="target"><span class="pyramid-mark target">进步目标</span><#elseif p.mark=="current"><span class="pyramid-mark current">当前位置</span><#elseif p.mark=="safe"><span class="pyramid-mark safe">安全垫</span></#if></div>
</#list></div>
<#else><div class="degraded">金字塔数据暂不可用。</div></#if>
<div class="mt-16 text-sm text-sub">${(d1.target.gapPoints)!"-"} 分差距，分摊到六科每科 3-4 分——踮踮脚够得着。</div></div>
<#-- 2.4 换算过程 -->
<div class="card"><div class="card-header"><div><div class="card-title">这个结论靠谱吗？</div><div class="card-sub">校排 → 省排占比换算全过程</div></div><span class="tag tag-info">已解锁</span></div>
<p class="text-sm text-sub">${(d1.conversion.rank)!"-"} → 校内百分位 ${(d1.conversion.schoolPct)!"-"} → 预估全省占比 ${(d1.conversion.output)!"-"}<br>${(d1.conversion.note)!"结合本校近三年毕业生去向映射"}</p></div>
<#-- 2.5 规则速览 -->
<div class="card"><div class="card-header"><div><div class="card-title">新高考怎么考、怎么招？</div><div class="card-sub">高一首次附，可折叠</div></div><span class="tag tag-info">已解锁</span></div>
<div class="collapse"><div class="collapse-header">广东"3+1+2"模式与赋分规则<svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg></div>
<div class="collapse-body"><table class="data-table"><thead><tr><th>规则</th><th>一句话讲清</th></tr></thead><tbody>
<tr><td>广东模式"3+1+2"</td><td>语数外统考 + 物理/历史二选一 + 化学生物政治地理四选二</td></tr>
<tr><td>等级赋分</td><td>四选二科目按排名赋分，不按卷面分</td></tr>
<tr><td>批次与投档</td><td>本科批按"院校专业组"平行志愿投档</td></tr>
</tbody></table></div></div></div>
<#-- 2.6 兴趣测评 -->
<#if d1.interest??>
<div class="card"><div class="card-header"><div><div class="card-title">孩子的兴趣密码是什么？</div><div class="card-sub">霍兰德六型测评结果</div></div><span class="tag tag-info">已解锁</span></div>
<div class="insight-list">
<div class="insight-item"><div class="insight-icon info"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/></svg></div><div class="insight-body"><div class="insight-label">主导型</div><div class="insight-value">${(d1.interest.main)!"-"}</div><div class="insight-note">${(d1.interest.mainDesc)!"-"}</div></div></div>
<div class="insight-item"><div class="insight-icon info"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/></svg></div><div class="insight-body"><div class="insight-label">次导型</div><div class="insight-value">${(d1.interest.sub)!"-"}</div><div class="insight-note">${(d1.interest.subDesc)!"-"}</div></div></div>
</div></div>
</#if>
<#recover></#attempt></#if>
</section>
<#-- ====== Section: L3 — 深度解读 ====== -->
<section id="l3" class="section">
<div class="section-label"><span class="dot"></span>第三章 · 读懂读透</div>
<h2 class="section-title">深度解读</h2>
<p class="section-desc">约 14 分钟，像是升学顾问和班主任一起开的小范围家长会</p>
<div class="card"><p class="text-sm text-sub" style="border-left:3px solid var(--warning);padding-left:12px;">以下分段画像来自调研报告对全省同分段学生的群体归纳，是假设不是判决。每科我们都把"闪光面"放在明面上。</p></div>
<#if ai.reportData?? && ai.reportData != deg>
<#attempt><#assign d1=ai.reportData?eval>
<#-- 3.1 等级结构形态诊断 -->
<#if d1.diagnosis??><div class="card"><div class="card-title mb-12">六科等级摆在一起，看出什么门道？</div><div class="text-sm">${d1.diagnosis}</div></div></#if>
<#-- 3.2 六科画像 -->
<#if d1.portraits?? && d1.portraits?is_sequence>
<#list d1.portraits as p>
<div class="card"><div class="card-header"><div><div class="card-title">${p.subject} <span class="tier tier-${p.tier?lower_case}">${p.tier}</span> 段｜${(p.title)!"-"}</div><div class="card-sub">${(p.level)!"-"}</div></div></div>
<div class="text-sm" style="margin-bottom:12px;"><span class="text-sub" style="font-weight:600;">画像速览</span><br>${(p.quick)!"-"}</div>
<div class="text-sm" style="margin-bottom:12px;"><span class="text-sub" style="font-weight:600;">闪光面</span><br>${(p.shine)!"-"}</div>
<div class="text-sm"><span class="text-sub" style="font-weight:600;">给家长的话</span><br>${(p.parent)!"-"}</div>
</div>
</#list></#if>
<#-- 3.3 区间解读 -->
<#if d1.intervalNote??><div class="card"><div class="card-title mb-12">这个区间意味着什么？</div><p class="text-sm">${d1.intervalNote}</p></div></#if>
<#-- 3.4 提分性价比 -->
<#if d1.priority?? && d1.priority?is_sequence>
<div class="card"><div class="card-title mb-12">15-25 分从哪来？</div>
<table class="data-table"><thead><tr><th>优先级</th><th>科目</th><th>现状→目标</th><th>提分</th></tr></thead><tbody>
<#list d1.priority as pr><tr><td>${pr.rank}</td><td><strong>${pr.subject}</strong></td><td>${pr.from} → ${pr.to}</td><td>${pr.points}</td></tr></#list>
</tbody></table>
<div class="mt-16 text-sm text-sub">取舍说清楚：把增量时间投给化学，代价是数学不再追加投入、语文英语不搞突击。</div></div>
</#if>
<#recover></#attempt></#if>
</section>
<#-- ====== Section: Action — 行动清单 ====== -->
<section id="action" class="section">
<div class="section-label"><span class="dot"></span>行动清单</div>
<h2 class="section-title">照着做就行</h2>
<p class="section-desc">本周要办的几件事 + 要慢慢养成的一件事</p>
<#if ai.reportData?? && ai.reportData != deg>
<#attempt><#assign d1=ai.reportData?eval>
<#if d1.actions?? && d1.actions?is_sequence>
<#list d1.actions as a>
<div class="card action-card"><div class="who-when">${(a.who)!"-"} / ${(a.when)!"-"}</div><div class="card-title mb-12">${(a.title)!"-"}</div>
<#if a.items?? && a.items?is_sequence><ul class="text-sm"><#list a.items as i><li>${i}</li></#list></ul></#if>
</div>
</#list></#if>
<#if d1.habit??>
<div class="card habit-card"><div class="card-title mb-12">要慢慢养成的一件事</div>
<div class="text-sm">${(d1.habit.who)!"-"} / ${(d1.habit.when)!"-"}</div>
<p class="text-sm mt-8">${(d1.habit.item)!"-"}</p></div>
</#if>
<#if d1.weekPlan?? && d1.weekPlan?is_sequence>
<div class="card"><div class="card-title mb-12">一张能执行的周表</div>
<table class="week-table"><thead><tr><th>时段</th><th>安排</th></tr></thead><tbody>
<#list d1.weekPlan as w><tr><td>${w.time}</td><td><strong>${(w.plan)!"-"}</strong><#if w.note??><br><span class="text-xs text-sub">${w.note}</span></#if></td></tr></#list>
</tbody></table></div>
</#if>
<#if d1.next?? && d1.next?is_sequence>
<div class="card"><div class="card-title mb-12">推荐配套报告</div><div class="card-sub mb-16">基于本次诊断，这些报告能帮孩子持续定位、科学决策</div>
<#list d1.next as n>
<div class="next-card"><div class="next-icon"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M22 10v6M2 10l10-5 10 5-10 5z"/><path d="M6 12v5c3 3 9 3 12 0v-5"/></svg></div>
<div><div class="next-title">${(n.product)!"-"}</div><div class="next-relation">关联：${(n.relation)!"-"}</div><div class="next-price">${(n.price)!"-"}</div><div class="next-desc">${(n.desc)!"-"}</div></div></div>
</#list></div>
</#if>
<#recover><div class="degraded">行动清单数据加载中。</div></#attempt>
<#else><div class="degraded">该板块暂未生成。</div></#if>
</section>
</main>
<div class="footer-note" style="text-align:center;color:#9ca3af;font-size:10px;border-top:1px solid #eef1f6;padding:12px;margin-top:16px;">点点升学 · 学情诊断 · D1 | 本报告基于历史数据与公开信息生成，仅供参考</div>
</body></html>',
    agent_config = '{"orchestrator":"generic_parallel","agents":[{"agentCode":"xqzd_d1_report","outputKey":"reportData","timeoutSeconds":120,"fallback":"MARKER"}]}',
    data_source_config = '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}',
    version = '2.0',
    status = 2,
    version_gray_percent = 100,
    agent_gray_percent = 100
WHERE template_code = 'xueqing_D1';