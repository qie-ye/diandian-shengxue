-- V21: 志愿分析报告 E1  v1.2 — CSS修复 + Tab切换版
-- 版本变更: v1.0 → v1.2
-- 改动:
--   1. PDF渲染修复: .page width 794px→100%, .sec-title-table +page-break-after:avoid (解决右侧裁切/标题孤行)
--   2. 卡片8/9 改为纯CSS radio tab切换: Web端可点击切换专业; PDF端@media print全部展开堆叠
--   3. 数据模型不变 (recommendMajors.majors → topMajors, m.industries/m.jobs/palette)
-- 回滚: 执行 V19 恢复 v1.0

-- ============================================================
-- 1. PDF渲染修复: .page 宽度自适应 (修复A4右侧裁切)
-- ============================================================
UPDATE t_report_template SET
  html_content = REPLACE(html_content,
    '.page { width:794px;',
    '.page { width:100%;')
WHERE template_code = 'zhiyuan_E1';

-- ============================================================
-- 2. PDF渲染修复: 章节标题避免孤行
-- ============================================================
UPDATE t_report_template SET
  html_content = REPLACE(html_content,
    '.sec-title-table { width:100%; border-collapse:collapse; }',
    '.sec-title-table { width:100%; border-collapse:collapse; page-break-after:avoid; }')
WHERE template_code = 'zhiyuan_E1';

-- ============================================================
-- 3. 卡片8/9 Tab切换 CSS (纯CSS radio, @media print 全部展开)
--    nth-of-type 规则固定生成8档(TOP8以内高频专业均可覆盖)
-- ============================================================
UPDATE t_report_template SET
  html_content = REPLACE(html_content,
    '.fallback-card { background:#fff; border:1px solid #e5e9f0; border-radius:10px; padding:20px; margin-top:12px; page-break-inside:avoid; }',
    '.fallback-card { background:#fff; border:1px solid #e5e9f0; border-radius:10px; padding:20px; margin-top:12px; page-break-inside:avoid; }
  .m-tabs { position:relative; }
  .m-tabs > input { position:absolute; opacity:0; width:0; height:0; pointer-events:none; }
  .m-tabs > input + label { display:inline-block; padding:3px 12px; margin:0 6px 8px 0; font-size:12px; color:#2563eb; background:#eff6ff; border:1px solid #93c5fd; border-radius:14px; cursor:pointer; }
  .m-tabs > input:checked + label { background:#2563eb; color:#fff; border-color:#2563eb; }
  .m-tabs .m-body > .mj-panel { display:none; }
  .m-tabs > input:nth-of-type(1):checked ~ .m-body > .mj-panel:nth-of-type(1) { display:block; }
  .m-tabs > input:nth-of-type(2):checked ~ .m-body > .mj-panel:nth-of-type(2) { display:block; }
  .m-tabs > input:nth-of-type(3):checked ~ .m-body > .mj-panel:nth-of-type(3) { display:block; }
  .m-tabs > input:nth-of-type(4):checked ~ .m-body > .mj-panel:nth-of-type(4) { display:block; }
  .m-tabs > input:nth-of-type(5):checked ~ .m-body > .mj-panel:nth-of-type(5) { display:block; }
  .m-tabs > input:nth-of-type(6):checked ~ .m-body > .mj-panel:nth-of-type(6) { display:block; }
  .m-tabs > input:nth-of-type(7):checked ~ .m-body > .mj-panel:nth-of-type(7) { display:block; }
  .m-tabs > input:nth-of-type(8):checked ~ .m-body > .mj-panel:nth-of-type(8) { display:block; }
  @media print { .m-tabs .m-body > .mj-panel { display:block !important; } .m-tabs > input, .m-tabs > label { display:none !important; } }')
WHERE template_code = 'zhiyuan_E1';

-- ============================================================
-- 4. 卡片8: 就业行业分布 → Tab切换
-- ============================================================
UPDATE t_report_template SET
  html_content = REPLACE(html_content,
    '    <div class="text-justify" style="margin-top:8px; color:#555;">展示TOP${topMajors?size}高频专业毕业生入职的主流行业结构分布：</div>
    <#list topMajors as m>
      <#if m.industries?? && (m.industries?size gt 0)>
      <div class="card">
        <table class="mdata-head-table"><tr>
          <td class="mdata-name" style="padding-left:0;">【${m.majorName!"-"}】毕业去向分布</td>
          <td style="text-align:right; font-size:11px; color:#6b7280;">100% 统计分布</td>
        </tr></table>
        <#list m.industries as ind>
        <div class="bar-row">
          <table class="bar-label-table"><tr>
            <td class="bar-label">${ind.name!""}</td><td class="bar-pct">${ind.pct!0}%</td>
          </tr></table>
          <div class="bar-track"><div class="bar-fill" style="width:${ind.pct!0}%; background:${palette[ind_index % 5]};"></div></div>
        </div>
        </#list>
      </div>
      </#if>
    </#list>',
    '    <div class="text-justify" style="margin-top:8px; color:#555;">展示TOP${topMajors?size}高频专业毕业生入职的主流行业结构分布（可点击切换专业）：</div>
    <div class="m-tabs">
    <#list topMajors as m>
      <#if m.industries?? && (m.industries?size gt 0)>
      <input type="radio" name="mj8" id="mj8_${m_index}" class="mj8-in" <#if m_index == 0>checked</#if>/>
      <label for="mj8_${m_index}" class="mj8-lbl">${m.majorName!"-"}</label>
      </#if>
    </#list>
    <div class="m-body">
    <#list topMajors as m>
      <#if m.industries?? && (m.industries?size gt 0)>
      <div class="mj-panel">
      <div class="card">
        <table class="mdata-head-table"><tr>
          <td class="mdata-name" style="padding-left:0;">【${m.majorName!"-"}】毕业去向分布</td>
          <td style="text-align:right; font-size:11px; color:#6b7280;">100% 统计分布</td>
        </tr></table>
        <#list m.industries as ind>
        <div class="bar-row">
          <table class="bar-label-table"><tr>
            <td class="bar-label">${ind.name!""}</td><td class="bar-pct">${ind.pct!0}%</td>
          </tr></table>
          <div class="bar-track"><div class="bar-fill" style="width:${ind.pct!0}%; background:${palette[ind_index % 5]};"></div></div>
        </div>
        </#list>
      </div>
      </div>
      </#if>
    </#list>
    </div>
    </div>')
WHERE template_code = 'zhiyuan_E1';

-- ============================================================
-- 5. 卡片9: 适合的职位 → Tab切换
-- ============================================================
UPDATE t_report_template SET
  html_content = REPLACE(html_content,
    '    <div class="text-justify" style="margin-top:8px; color:#555;">从志愿表TOP${topMajors?size}专业出发，每个专业对口精选最具潜力的主流岗位：</div>
    <#list topMajors as m>
    <div style="margin-top:8px; font-size:12px; color:#2563eb; font-weight:bold;">【${m.majorName!"-"}】对口推荐岗位</div>
      <#if m.jobs?? && (m.jobs?size gt 0)>
      <table class="job-grid">
        <#list m.jobs?chunk(2) as row>
        <tr>
          <#list row as j>
          <td class="job-cell">
            <div class="job-card">
              <div class="job-name">${j.name!""}<#if j.badge??><span class="job-badge">${j.badge}</span></#if></div>
              <#if j.salary??><div class="job-salary">${j.salary}<#if j.demand??><span class="job-req">需求: ${j.demand}</span></#if></div></#if>
              <#if j.desc??><div class="job-desc">${j.desc}</div></#if>
              <#if j.tags??><div><#list j.tags as t><span class="tag">${t}</span></#list></div></#if>
            </div>
          </td>
          </#list>
          <#if row?size == 1><td class="job-cell"></td></#if>
        </tr>
        </#list>
      </table>
      <#elseif m.careers?? && (m.careers?size gt 0)>
      <div style="margin-top:6px;"><#list m.careers as c><span class="tag" style="font-size:12px; line-height:22px;">${c}</span></#list></div>
      </#if>
    </#list>',
    '    <div class="text-justify" style="margin-top:8px; color:#555;">从志愿表TOP${topMajors?size}专业出发，每个专业对口精选最具潜力的主流岗位（可点击切换专业）：</div>
    <div class="m-tabs">
    <#list topMajors as m>
      <input type="radio" name="mj9" id="mj9_${m_index}" class="mj9-in" <#if m_index == 0>checked</#if>/>
      <label for="mj9_${m_index}" class="mj9-lbl">${m.majorName!"-"}</label>
    </#list>
    <div class="m-body">
    <#list topMajors as m>
      <div class="mj-panel">
      <div style="margin-top:8px; font-size:12px; color:#2563eb; font-weight:bold;">【${m.majorName!"-"}】对口推荐岗位</div>
      <#if m.jobs?? && (m.jobs?size gt 0)>
      <table class="job-grid">
        <#list m.jobs?chunk(2) as row>
        <tr>
          <#list row as j>
          <td class="job-cell">
            <div class="job-card">
              <div class="job-name">${j.name!""}<#if j.badge??><span class="job-badge">${j.badge}</span></#if></div>
              <#if j.salary??><div class="job-salary">${j.salary}<#if j.demand??><span class="job-req">需求: ${j.demand}</span></#if></div></#if>
              <#if j.desc??><div class="job-desc">${j.desc}</div></#if>
              <#if j.tags??><div><#list j.tags as t><span class="tag">${t}</span></#list></div></#if>
            </div>
          </td>
          </#list>
          <#if row?size == 1><td class="job-cell"></td></#if>
        </tr>
        </#list>
      </table>
      <#elseif m.careers?? && (m.careers?size gt 0)>
      <div style="margin-top:6px;"><#list m.careers as c><span class="tag" style="font-size:12px; line-height:22px;">${c}</span></#list></div>
      </#if>
      </div>
    </#list>
    </div>
    </div>')
WHERE template_code = 'zhiyuan_E1';

-- ============================================================
-- 6. 版本号
-- ============================================================
UPDATE t_report_template SET version = '1.2'
WHERE template_code = 'zhiyuan_E1';
