/**
 * GrapesJS Custom Blocks - 升学规划专用组件
 * 
 * 预定义6种Section Type对应组件:
 * - static_header: 报告页头
 * - static_footer: 报告页脚
 * - data_table: 数据表格
 * - ai_advice: AI升学建议
 * - ai_analysis: AI数据分析
 * - ai_policy: AI政策解读
 * 
 * 每个组件:
 * 1. GrapesJS可视化外观（拖拽编辑）
 * 2. FreeMarker HTML片段（后端渲染用）
 * 3. 数据源配置（type + config）
 */

const SECTION_BLOCKS = [
    {
        id: 'dd-header',
        label: '报告页头',
        hint: '报告顶部：机构名/标题',
        category: '基础结构',
        typeCode: 'static_header',
        categoryType: 'static',
        icon: '<svg viewBox="0 0 24 24" width="24" height="24"><rect x="2" y="4" width="20" height="4" rx="1" fill="#7c3aed"/><rect x="2" y="10" width="14" height="2" rx="1" fill="#ddd"/><rect x="2" y="14" width="10" height="2" rx="1" fill="#ddd"/></svg>',
        content: {
            tagName: 'div',
            classes: ['report-header'],
            attributes: { 'data-section-type': 'static_header' },
            components: [
                {
                    tagName: 'div',
                    classes: ['header-logo'],
                    components: '点点升学'
                },
                {
                    tagName: 'h1',
                    classes: ['header-title'],
                    components: '${reportTitle!"升学评估报告"}'
                },
                {
                    tagName: 'div',
                    classes: ['header-meta'],
                    components: [
                        { tagName: 'span', components: '${student.name!""}' },
                        { tagName: 'span', components: ' | ' },
                        { tagName: 'span', components: '${student.schoolName!""}' },
                        { tagName: 'span', components: ' | ' },
                        { tagName: 'span', components: '${.now?string("yyyy年MM月dd日")}' }
                    ]
                }
            ],
            style: {
                'text-align': 'center',
                'padding': '30px 20px',
                'border-bottom': '3px solid #c9a96e',
                'margin-bottom': '20px'
            }
        },
        freemarker: `<div class="report-header" style="text-align:center;padding:30px 20px;border-bottom:3px solid #c9a96e;margin-bottom:20px;">
  <div style="font-size:14px;color:#c9a96e;font-weight:600;margin-bottom:10px;">点点升学</div>
  <h1 style="font-size:24px;color:#1a1a2e;margin:10px 0;">\${reportTitle!"升学评估报告"}</h1>
  <div style="font-size:13px;color:#64748b;">
    \${student.name!""} | \${student.schoolName!""} | \${.now?string("yyyy年MM月dd日")}
  </div>
</div>`,
        dataSource: { type: 'BUILTIN', function: 'getCurrentDate', resultKey: 'generateDate' }
    },
    {
        id: 'dd-footer',
        label: '报告页脚',
        hint: '底部：版权/页码',
        category: '基础结构',
        typeCode: 'static_footer',
        categoryType: 'static',
        icon: '<svg viewBox="0 0 24 24" width="24" height="24"><rect x="2" y="16" width="16" height="2" rx="1" fill="#ddd"/><rect x="2" y="20" width="20" height="2" rx="1" fill="#7c3aed"/></svg>',
        content: {
            tagName: 'div',
            classes: ['report-footer'],
            attributes: { 'data-section-type': 'static_footer' },
            components: [
                {
                    tagName: 'p',
                    components: '本报告由点点升学智能生成 | 仅供参考，请以官方发布为准'
                },
                {
                    tagName: 'p',
                    components: '数据来源：各省教育考试院、高校招生办公开数据'
                }
            ],
            style: {
                'text-align': 'center',
                'font-size': '12px',
                'color': '#64748b',
                'padding': '20px',
                'border-top': '1px solid #e2e8f0',
                'margin-top': '30px'
            }
        },
        freemarker: `<div class="report-footer" style="text-align:center;font-size:12px;color:#64748b;padding:20px;border-top:1px solid #e2e8f0;margin-top:30px;">
  <p>本报告由点点升学智能生成 | 仅供参考，请以官方发布为准</p>
  <p>数据来源：各省教育考试院、高校招生办公开数据</p>
</div>`,
        dataSource: null
    },
    {
        id: 'dd-student-info',
        label: '学生信息卡',
        hint: '姓名/学校/年级等',
        category: '数据展示',
        typeCode: 'data_table',
        categoryType: 'data',
        icon: '<svg viewBox="0 0 24 24" width="24" height="24"><rect x="3" y="3" width="18" height="20" rx="2" fill="#dbeafe"/><circle cx="12" cy="9" r="3" fill="#2563eb"/><path d="M6 18c0-3.3 2.7-6 6-6s6 2.7 6 6" fill="#2563eb"/></svg>',
        content: {
            tagName: 'div',
            classes: ['section', 'student-info-card'],
            attributes: { 'data-section-type': 'data_table', 'data-table-type': 'student' },
            components: [
                { tagName: 'h2', components: '学生基本信息', style: { 'font-size': '16px', 'color': '#1a1a2e', 'border-left': '4px solid #c9a96e', 'padding-left': '10px', 'margin-bottom': '15px' } },
                {
                    tagName: 'div',
                    style: { 'display': 'grid', 'grid-template-columns': '1fr 1fr', 'gap': '10px' },
                    components: [
                        { tagName: 'div', components: [{ tagName: 'span', components: '姓名: ', style: { 'color': '#64748b' } }, { tagName: 'span', components: '${student.name!"-"}', style: { 'font-weight': '500' } }] },
                        { tagName: 'div', components: [{ tagName: 'span', components: '学校: ', style: { 'color': '#64748b' } }, { tagName: 'span', components: '${student.schoolName!"-"}', style: { 'font-weight': '500' } }] },
                        { tagName: 'div', components: [{ tagName: 'span', components: '省份: ', style: { 'color': '#64748b' } }, { tagName: 'span', components: '${student.province!"-"}', style: { 'font-weight': '500' } }] },
                        { tagName: 'div', components: [{ tagName: 'span', components: '选科: ', style: { 'color': '#64748b' } }, { tagName: 'span', components: '${student.subjectCombination!"-"}', style: { 'font-weight': '500' } }] },
                        { tagName: 'div', components: [{ tagName: 'span', components: '总分: ', style: { 'color': '#64748b' } }, { tagName: 'span', components: '${student.totalScore!"-"}', style: { 'font-weight': '500', 'color': '#c9a96e' } }] },
                        { tagName: 'div', components: [{ tagName: 'span', components: '位次: ', style: { 'color': '#64748b' } }, { tagName: 'span', components: '${student.rank!"-"}', style: { 'font-weight': '500', 'color': '#c9a96e' } }] }
                    ]
                }
            ]
        },
        freemarker: `<div class="section student-info-card" style="margin:20px 0;padding:15px;background:#f8fafc;border-radius:8px;">
  <h2 style="font-size:16px;color:#1a1a2e;border-left:4px solid #c9a96e;padding-left:10px;margin-bottom:15px;">学生基本信息</h2>
  <div style="display:grid;grid-template-columns:1fr 1fr;gap:10px;">
    <div><span style="color:#64748b;">姓名:</span> <strong>\${student.name!"-"}</strong></div>
    <div><span style="color:#64748b;">学校:</span> <strong>\${student.schoolName!"-"}</strong></div>
    <div><span style="color:#64748b;">省份:</span> <strong>\${student.province!"-"}</strong></div>
    <div><span style="color:#64748b;">选科:</span> <strong>\${student.subjectCombination!"-"}</strong></div>
    <div><span style="color:#64748b;">总分:</span> <strong style="color:#c9a96e;">\${student.totalScore!"-"}</strong></div>
    <div><span style="color:#64748b;">位次:</span> <strong style="color:#c9a96e;">\${student.rank!"-"}</strong></div>
  </div>
</div>`,
        dataSource: { type: 'BUILTIN', function: 'demoStudent', resultKey: 'student' }
    },
    {
        id: 'dd-score-table',
        label: '成绩表格',
        hint: '各科分数一览',
        category: '数据展示',
        typeCode: 'data_table',
        categoryType: 'data',
        icon: '<svg viewBox="0 0 24 24" width="24" height="24"><rect x="3" y="4" width="18" height="16" rx="2" fill="#dbeafe"/><rect x="6" y="7" width="12" height="2" fill="#2563eb" opacity="0.5"/><rect x="6" y="11" width="8" height="2" fill="#2563eb" opacity="0.3"/><rect x="6" y="15" width="10" height="2" fill="#2563eb" opacity="0.3"/></svg>',
        content: {
            tagName: 'div',
            classes: ['section', 'score-table'],
            attributes: { 'data-section-type': 'data_table', 'data-table-type': 'scores' },
            components: [
                { tagName: 'h2', components: '成绩记录', style: { 'font-size': '16px', 'color': '#1a1a2e', 'border-left': '4px solid #c9a96e', 'padding-left': '10px', 'margin-bottom': '15px' } },
                {
                    tagName: 'table',
                    style: { 'width': '100%', 'border-collapse': 'collapse', 'font-size': '13px' },
                    components: [
                        {
                            tagName: 'thead',
                            components: [{
                                tagName: 'tr',
                                style: { 'background': '#e2e8f0' },
                                components: [
                                    { tagName: 'th', components: '考试类型', style: { 'padding': '8px 10px', 'text-align': 'left' } },
                                    { tagName: 'th', components: '日期', style: { 'padding': '8px 10px', 'text-align': 'left' } },
                                    { tagName: 'th', components: '总分', style: { 'padding': '8px 10px', 'text-align': 'left' } },
                                    { tagName: 'th', components: '校排名', style: { 'padding': '8px 10px', 'text-align': 'left' } }
                                ]
                            }]
                        },
                        {
                            tagName: 'tbody',
                            components: [{
                                tagName: 'tr',
                                style: { 'border-bottom': '1px solid #e2e8f0' },
                                components: [
                                    { tagName: 'td', components: '<#list scores as s>${s.examType}<br/></#list>', style: { 'padding': '8px 10px' } },
                                    { tagName: 'td', components: '...', style: { 'padding': '8px 10px' } },
                                    { tagName: 'td', components: '...', style: { 'padding': '8px 10px' } },
                                    { tagName: 'td', components: '...', style: { 'padding': '8px 10px' } }
                                ]
                            }]
                        }
                    ]
                }
            ]
        },
        freemarker: `<div class="section score-table" style="margin:20px 0;padding:15px;background:#f8fafc;border-radius:8px;">
  <h2 style="font-size:16px;color:#1a1a2e;border-left:4px solid #c9a96e;padding-left:10px;margin-bottom:15px;">成绩记录</h2>
  <table style="width:100%;border-collapse:collapse;font-size:13px;">
    <thead><tr style="background:#e2e8f0;">
      <th style="padding:8px 10px;text-align:left;">考试类型</th>
      <th style="padding:8px 10px;text-align:left;">日期</th>
      <th style="padding:8px 10px;text-align:left;">总分</th>
      <th style="padding:8px 10px;text-align:left;">校排名</th>
    </tr></thead>
    <tbody>
      <#list scores as s>
      <tr style="border-bottom:1px solid #e2e8f0;">
        <td style="padding:8px 10px;">\${s.examType!"-"}</td>
        <td style="padding:8px 10px;">\${s.examDate!"-"}</td>
        <td style="padding:8px 10px;font-weight:600;color:#c9a96e;">\${s.totalScore!"-"}</td>
        <td style="padding:8px 10px;">\${s.schoolRank!"-"}</td>
      </tr>
      </#list>
    </tbody>
  </table>
</div>`,
        dataSource: { type: 'BUILTIN', function: 'demoScores', resultKey: 'scores' }
    },
    {
        id: 'dd-ai-advice',
        label: 'AI 升学建议',
        hint: 'AI 生成的建议文字',
        category: 'AI生成',
        typeCode: 'ai_advice',
        categoryType: 'ai',
        icon: '<svg viewBox="0 0 24 24" width="24" height="24"><rect x="2" y="3" width="20" height="18" rx="2" fill="#fef3c7"/><circle cx="12" cy="10" r="3" fill="#d97706"/><path d="M8 16h8M9 18h6" stroke="#d97706" stroke-width="1.5" stroke-linecap="round"/></svg>',
        content: {
            tagName: 'div',
            classes: ['section', 'ai-advice'],
            attributes: { 'data-section-type': 'ai_advice' },
            components: [
                { tagName: 'h2', components: '🎯 升学建议', style: { 'font-size': '16px', 'color': '#1a1a2e', 'border-left': '4px solid #c9a96e', 'padding-left': '10px', 'margin-bottom': '15px' } },
                {
                    tagName: 'div',
                    style: { 'padding': '15px', 'background': '#fef9ef', 'border-radius': '8px', 'border': '1px solid #fde68a' },
                    components: [
                        { tagName: 'div', classes: ['ai-summary'], components: '${aiAdvice.summary!"AI建议生成中..."}', style: { 'font-size': '14px', 'font-weight': '500', 'margin-bottom': '12px', 'color': '#92400e' } },
                        { tagName: 'div', classes: ['ai-recommendations'], components: '<#list aiAdvice.recommendations as r><p>${r.category}: ${r.content}</p></#list>', style: { 'font-size': '13px', 'line-height': '1.8' } }
                    ]
                }
            ]
        },
        freemarker: `<div class="section ai-advice" style="margin:20px 0;padding:15px;background:#f8fafc;border-radius:8px;">
  <h2 style="font-size:16px;color:#1a1a2e;border-left:4px solid #c9a96e;padding-left:10px;margin-bottom:15px;">&#127919; 升学建议</h2>
  <div style="padding:15px;background:#fef9ef;border-radius:8px;border:1px solid #fde68a;">
    <div style="font-size:14px;font-weight:500;margin-bottom:12px;color:#92400e;">\${aiAdvice.summary!"AI建议生成中..."}</div>
    <#if aiAdvice.recommendations??>
    <#list aiAdvice.recommendations as r>
    <div style="margin:8px 0;padding:8px;background:white;border-radius:6px;">
      <strong style="color:#b45309;">\${r.category!""}</strong>
      <p style="margin:4px 0;font-size:13px;line-height:1.6;">\${r.content!""}</p>
      <span style="font-size:11px;color:#92400e;">置信度: \${r.confidence!"medium"}</span>
    </div>
    </#list>
    </#if>
  </div>
</div>`,
        dataSource: { type: 'AI', model: 'qwen-max', resultKey: 'aiAdvice' }
    },
    {
        id: 'dd-ai-analysis',
        label: 'AI 数据分析',
        hint: 'AI 生成的分析文字',
        category: 'AI生成',
        typeCode: 'ai_analysis',
        categoryType: 'ai',
        icon: '<svg viewBox="0 0 24 24" width="24" height="24"><rect x="2" y="3" width="20" height="18" rx="2" fill="#fef3c7"/><rect x="6" y="14" width="3" height="4" fill="#d97706" rx="1"/><rect x="11" y="10" width="3" height="8" fill="#d97706" rx="1" opacity="0.7"/><rect x="16" y="7" width="3" height="11" fill="#d97706" rx="1" opacity="0.4"/></svg>',
        content: {
            tagName: 'div',
            classes: ['section', 'ai-analysis'],
            attributes: { 'data-section-type': 'ai_analysis' },
            components: [
                { tagName: 'h2', components: '📊 数据分析', style: { 'font-size': '16px', 'color': '#1a1a2e', 'border-left': '4px solid #c9a96e', 'padding-left': '10px', 'margin-bottom': '15px' } },
                {
                    tagName: 'div',
                    style: { 'padding': '15px', 'background': '#fef9ef', 'border-radius': '8px', 'border': '1px solid #fde68a', 'line-height': '1.8' },
                    components: [
                        { tagName: 'p', components: '${aiAnalysis.trendAnalysis!"数据分析生成中..."}', style: { 'font-size': '13px', 'margin-bottom': '10px' } },
                        {
                            tagName: 'div',
                            style: { 'display': 'grid', 'grid-template-columns': '1fr 1fr', 'gap': '10px', 'margin-top': '10px' },
                            components: [
                                { tagName: 'div', components: [{ tagName: 'span', components: '优势学科: ', style: { 'color': '#64748b', 'font-size': '12px' } }, { tagName: 'span', components: '${aiAnalysis.strengthSubjects?join(", ")!"-"}', style: { 'font-weight': '500', 'color': '#10b981' } }] },
                                { tagName: 'div', components: [{ tagName: 'span', components: '薄弱学科: ', style: { 'color': '#64748b', 'font-size': '12px' } }, { tagName: 'span', components: '${aiAnalysis.weakSubjects?join(", ")!"-"}', style: { 'font-weight': '500', 'color': '#ef4444' } }] }
                            ]
                        }
                    ]
                }
            ]
        },
        freemarker: `<div class="section ai-analysis" style="margin:20px 0;padding:15px;background:#f8fafc;border-radius:8px;">
  <h2 style="font-size:16px;color:#1a1a2e;border-left:4px solid #c9a96e;padding-left:10px;margin-bottom:15px;">&#128202; 数据分析</h2>
  <div style="padding:15px;background:#fef9ef;border-radius:8px;border:1px solid #fde68a;line-height:1.8;">
    <p style="font-size:13px;margin-bottom:10px;">\${aiAnalysis.trendAnalysis!"数据分析生成中..."}</p>
    <div style="display:grid;grid-template-columns:1fr 1fr;gap:10px;margin-top:10px;">
      <div><span style="color:#64748b;font-size:12px;">优势学科:</span> <strong style="color:#10b981;">\${aiAnalysis.strengthSubjects?join(", ")!"-"}</strong></div>
      <div><span style="color:#64748b;font-size:12px;">薄弱学科:</span> <strong style="color:#ef4444;">\${aiAnalysis.weakSubjects?join(", ")!"-"}</strong></div>
    </div>
  </div>
</div>`,
        dataSource: { type: 'AI', model: 'qwen-plus', resultKey: 'aiAnalysis' }
    },
    {
        id: 'dd-recommend-list',
        label: '推荐院校表',
        hint: '推荐院校清单',
        category: '数据展示',
        typeCode: 'data_table',
        categoryType: 'data',
        icon: '<svg viewBox="0 0 24 24" width="24" height="24"><rect x="3" y="4" width="18" height="16" rx="2" fill="#dbeafe"/><rect x="6" y="7" width="4" height="4" rx="1" fill="#2563eb" opacity="0.6"/><rect x="12" y="7" width="6" height="2" rx="1" fill="#2563eb" opacity="0.4"/><rect x="6" y="13" width="4" height="4" rx="1" fill="#2563eb" opacity="0.6"/><rect x="12" y="13" width="6" height="2" rx="1" fill="#2563eb" opacity="0.4"/></svg>',
        content: {
            tagName: 'div',
            classes: ['section', 'recommend-list'],
            attributes: { 'data-section-type': 'data_table', 'data-table-type': 'recommend' },
            components: [
                { tagName: 'h2', components: '🎓 推荐院校', style: { 'font-size': '16px', 'color': '#1a1a2e', 'border-left': '4px solid #c9a96e', 'padding-left': '10px', 'margin-bottom': '15px' } },
                {
                    tagName: 'table',
                    style: { 'width': '100%', 'border-collapse': 'collapse', 'font-size': '13px' },
                    components: [
                        {
                            tagName: 'thead',
                            components: [{
                                tagName: 'tr',
                                style: { 'background': '#e2e8f0' },
                                components: [
                                    { tagName: 'th', components: '院校', style: { 'padding': '8px 10px', 'text-align': 'left' } },
                                    { tagName: 'th', components: '匹配度', style: { 'padding': '8px 10px', 'text-align': 'left' } },
                                    { tagName: 'th', components: '档位', style: { 'padding': '8px 10px', 'text-align': 'left' } },
                                    { tagName: 'th', components: '2025录取分', style: { 'padding': '8px 10px', 'text-align': 'left' } }
                                ]
                            }]
                        },
                        {
                            tagName: 'tbody',
                            components: [{
                                tagName: 'tr',
                                style: { 'border-bottom': '1px solid #e2e8f0' },
                                components: [
                                    { tagName: 'td', components: '示例院校', style: { 'padding': '8px 10px' } },
                                    { tagName: 'td', components: '85%', style: { 'padding': '8px 10px', 'color': '#10b981' } },
                                    { tagName: 'td', components: '冲', style: { 'padding': '8px 10px' } },
                                    { tagName: 'td', components: '612', style: { 'padding': '8px 10px' } }
                                ]
                            }]
                        }
                    ]
                }
            ]
        },
        freemarker: `<div class="section recommend-list" style="margin:20px 0;padding:15px;background:#f8fafc;border-radius:8px;">
  <h2 style="font-size:16px;color:#1a1a2e;border-left:4px solid #c9a96e;padding-left:10px;margin-bottom:15px;">&#127891; 推荐院校</h2>
  <table style="width:100%;border-collapse:collapse;font-size:13px;">
    <thead><tr style="background:#e2e8f0;">
      <th style="padding:8px 10px;text-align:left;">院校</th>
      <th style="padding:8px 10px;text-align:left;">匹配度</th>
      <th style="padding:8px 10px;text-align:left;">档位</th>
      <th style="padding:8px 10px;text-align:left;">2025录取分</th>
    </tr></thead>
    <tbody>
      <#list recommendList as r>
      <tr style="border-bottom:1px solid #e2e8f0;">
        <td style="padding:8px 10px;font-weight:500;">\${r.uniName!"-"}</td>
        <td style="padding:8px 10px;color:#10b981;">\${r.probability!"-"}</td>
        <td style="padding:8px 10px;">
          <span style="padding:2px 8px;border-radius:10px;font-size:11px;background:">
            <#if r.tier == "冲">#fde68a;color:#92400e;
            <#elseif r.tier == "稳">#dbeafe;color:#1e40af;
            <#else>#dcfce7;color:#166534;</#if>
            \${r.tier!"-"}</span>
        </td>
        <td style="padding:8px 10px;">\${r.admissionScore!"-"}</td>
      </tr>
      </#list>
    </tbody>
  </table>
</div>`,
        dataSource: { type: 'REMOTE', dataView: 'chongWenBao', resultKey: 'recommendList' }
    },
    {
        id: 'dd-ai-policy',
        label: 'AI 政策解读',
        hint: 'AI 生成的政策解读',
        category: 'AI生成',
        typeCode: 'ai_policy',
        categoryType: 'ai',
        icon: '<svg viewBox="0 0 24 24" width="24" height="24"><rect x="3" y="4" width="18" height="16" rx="2" fill="#fef3c7"/><path d="M12 7v6M9 10h6" stroke="#d97706" stroke-width="1.5" stroke-linecap="round"/></svg>',
        content: {
            tagName: 'div',
            classes: ['section', 'ai-policy'],
            attributes: { 'data-section-type': 'ai_policy' },
            components: [
                { tagName: 'h2', components: '📋 政策解读', style: { 'font-size': '16px', 'color': '#1a1a2e', 'border-left': '4px solid #c9a96e', 'padding-left': '10px', 'margin-bottom': '15px' } },
                {
                    tagName: 'div',
                    style: { 'padding': '15px', 'background': '#fef9ef', 'border-radius': '8px', 'border': '1px solid #fde68a' },
                    components: [
                        { tagName: 'p', components: '${aiPolicy.summary!"政策解读生成中..."}', style: { 'font-size': '13px', 'line-height': '1.8' } }
                    ]
                }
            ]
        },
        freemarker: `<div class="section ai-policy" style="margin:20px 0;padding:15px;background:#f8fafc;border-radius:8px;">
  <h2 style="font-size:16px;color:#1a1a2e;border-left:4px solid #c9a96e;padding-left:10px;margin-bottom:15px;">&#128203; 政策解读</h2>
  <div style="padding:15px;background:#fef9ef;border-radius:8px;border:1px solid #fde68a;">
    <p style="font-size:13px;line-height:1.8;">\${aiPolicy.summary!"政策解读生成中..."}</p>
    <#if aiPolicy.policyChanges??>
    <#list aiPolicy.policyChanges as p>
    <div style="margin:10px 0;padding:10px;background:white;border-radius:6px;border-left:3px solid #c9a96e;">
      <strong style="color:#1a1a2e;">\${p.title!""}</strong>
      <p style="margin:4px 0;font-size:12px;color:#64748b;">\${p.impact!""}</p>
      <p style="margin:4px 0;font-size:12px;color:#92400e;">建议: \${p.suggestion!""}</p>
    </div>
    </#list>
    </#if>
  </div>
</div>`,
        dataSource: { type: 'AI', model: 'qwen-plus', resultKey: 'aiPolicy' }
    }
];

// 基础布局块（GrapesJS内置扩展）
const BASIC_BLOCKS = [
    {
        id: 'container',
        label: '容器',
        hint: '装内容的虚线框',
        category: '布局',
        media: '<svg viewBox="0 0 24 24" width="28" height="28"><rect x="3" y="4" width="18" height="16" rx="2" fill="none" stroke="#64748b" stroke-width="1.5"/><rect x="6" y="7" width="12" height="3" rx="1" fill="#e2e8f0"/><rect x="6" y="12" width="8" height="2" rx="1" fill="#e2e8f0"/></svg>',
        content: {
            tagName: 'div',
            style: { 'padding': '20px', 'min-height': '100px', 'background': '#f8fafc', 'border': '1px dashed #d1d5db', 'border-radius': '8px' },
            attributes: { 'data-empty': 'true' }
        }
    },
    {
        id: 'grid-2',
        label: '两列网格',
        hint: '左右两栏并排',
        category: '布局',
        media: '<svg viewBox="0 0 24 24" width="28" height="28"><rect x="2" y="4" width="9" height="16" rx="1" fill="#e2e8f0"/><rect x="13" y="4" width="9" height="16" rx="1" fill="#e2e8f0"/></svg>',
        content: {
            tagName: 'div',
            style: { 'display': 'grid', 'grid-template-columns': '1fr 1fr', 'gap': '15px' },
            components: [
                { tagName: 'div', style: { 'padding': '15px', 'background': '#f8fafc', 'border': '1px dashed #d1d5db', 'border-radius': '6px', 'min-height': '60px' } },
                { tagName: 'div', style: { 'padding': '15px', 'background': '#f8fafc', 'border': '1px dashed #d1d5db', 'border-radius': '6px', 'min-height': '60px' } }
            ]
        }
    },
    {
        id: 'text',
        label: '文本',
        hint: '一段文字',
        category: '基础',
        media: '<svg viewBox="0 0 24 24" width="28" height="28"><text x="6" y="17" font-size="14" fill="#64748b" font-family="serif">T</text><line x1="6" y1="19" x2="18" y2="19" stroke="#e2e8f0" stroke-width="2"/></svg>',
        content: { type: 'text', content: '在此输入文本...', style: { 'font-size': '14px', 'line-height': '1.6' } }
    },
    {
        id: 'heading',
        label: '标题',
        hint: '大号加粗标题',
        category: '基础',
        media: '<svg viewBox="0 0 24 24" width="28" height="28"><text x="5" y="18" font-size="16" fill="#1a1a2e" font-weight="bold" font-family="serif">H1</text></svg>',
        content: { type: 'text', tagName: 'h2', content: '标题文本', style: { 'font-size': '18px', 'color': '#1a1a2e', 'margin-bottom': '10px' } }
    },
    {
        id: 'image',
        label: '图片',
        hint: '插入一张图',
        category: '基础',
        media: '<svg viewBox="0 0 24 24" width="28" height="28"><rect x="3" y="5" width="18" height="14" rx="2" fill="#e2e8f0"/><circle cx="9" cy="10" r="2" fill="#94a3b8"/><path d="M3 15l5-5 4 4 6-6 3 3v5H3z" fill="#cbd5e1"/></svg>',
        content: { type: 'image', style: { 'max-width': '100%' }, attributes: { src: 'https://via.placeholder.com/600x200/f8fafc/c9a96e?text=%E5%9B%BE%E7%89%87%E5%8D%A0%E4%BD%8D%E7%AC%A6' } }
    },
    {
        id: 'divider',
        label: '分隔线',
        hint: '上下内容间的横线',
        category: '基础',
        media: '<svg viewBox="0 0 24 24" width="28" height="28"><line x1="4" y1="12" x2="20" y2="12" stroke="#d1d5db" stroke-width="2" stroke-linecap="round"/></svg>',
        content: { tagName: 'hr', style: { 'border': 'none', 'border-top': '1px solid #e2e8f0', 'margin': '15px 0' } }
    }
];
