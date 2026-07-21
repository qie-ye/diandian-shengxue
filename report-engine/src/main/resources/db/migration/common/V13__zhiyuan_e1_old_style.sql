-- V13: 志愿分析报告 E1 — 老样式完整模板 (12卡片, 3Agent编排, 等级分层)

-- V13.1: 更新模板 html_content + data_source_config
UPDATE t_report_template SET
  html_content = '<!DOCTYPE html><html><head><meta charset="UTF-8"><title>${reportTitle!"志愿诊断报告"}</title><!-- THEME_CSS --><style>
  body{font-family:"PingFang SC","Source Han Sans SC","SimSun",serif;font-size:14px;color:#333;line-height:1.8;background:#EDF2FB;margin:0;padding:0}
  .page{padding:0 24px 40px;max-width:720px;margin:0 auto}
  /* hero */
  .hero{background:linear-gradient(180deg,#4C6DE9 0%,#6B8AF0 100%);border-radius:0 0 12px 12px;padding:32px 24px 24px;color:#fff;position:relative}
  .hero-title{font-size:24px;font-weight:700;color:#fff;margin-bottom:8px}
  .hero-no{font-size:14px;color:rgba(255,255,255,0.85);margin-bottom:8px}
  .hero-info{font-size:14px;color:rgba(255,255,255,0.85)}
  .hero-badge{position:absolute;right:20px;top:50%;transform:translateY(-50%);padding:4px 16px;border-radius:20px;font-size:16px;font-weight:700}
  .badge-ok{background:rgba(31,183,128,0.15);color:#1FB780}
  .badge-risk{background:rgba(242,153,74,0.15);color:#F2994A}
  .badge-pending{background:rgba(148,163,184,0.15);color:#94a3b8}
  /* card */
  .card{background:#fff;border-radius:8px;margin-bottom:12px;overflow:hidden;page-break-inside:avoid}
  .card-hd{padding:16px 20px;border-left:4px solid #4C6DE9;font-size:16px;font-weight:700;color:#333}
  .card-bd{padding:0 20px 16px}
  .card-bd p{color:#3D3D3D;margin:0 0 8px}
  .card-bd .hl{color:#4C6DE9;font-size:20px;font-weight:700}
  /* rationality check items */
  .chk-item{display:table-row}
  .chk-icon{display:table-cell;width:24px;font-size:16px;padding:4px 0;vertical-align:top}
  .chk-icon.icon-ok{color:#1FB780}
  .chk-icon.icon-fail{color:#F2994A}
  .chk-text{display:table-cell;font-size:14px;color:#333;padding:4px 0;line-height:1.6}
  .chk-table{display:table;width:100%}
  /* progress bar */
  .prog-row{margin-bottom:16px}
  .prog-top{display:table;width:100%;margin-bottom:6px}
  .prog-name{display:table-cell;font-size:13px;color:#333;font-weight:700}
  .prog-val{display:table-cell;text-align:right;font-size:14px;color:#4C6DE9;font-weight:700}
  .prog-track{width:100%;height:6px;background:#EDF2FB;border-radius:3px;overflow:hidden}
  .prog-fill{height:100%;background:#4C6DE9;border-radius:3px}
  /* industry list */
  .ind-row{display:table;width:100%;margin-bottom:12px}
  .ind-name{display:table-cell;width:100px;font-size:13px;color:#333;font-weight:700;vertical-align:middle}
  .ind-bar{display:table-cell;vertical-align:middle;padding:0 12px}
  .ind-pct{display:table-cell;width:60px;text-align:right;font-size:14px;color:#4C6DE9;font-weight:700;vertical-align:middle}
  /* position grid */
  .pos-grid{display:table;width:100%}
  .pos-cell{display:table-cell;width:48%;padding:12px;background:#F8F9FA;border-radius:6px;margin-bottom:8px}
  .pos-cell+.pos-cell{padding-left:12px}
  .pos-name{font-size:16px;color:#333;font-weight:700;margin-bottom:4px}
  .pos-tag{font-size:12px;color:#4C6DE9;font-weight:700}
  /* recommend card */
  .rec-card{position:relative}
  .rec-badge{position:absolute;right:0;top:0;width:72px;height:26px;background:#4C6DE9;border-bottom-left-radius:32px;text-align:center;color:#fff;font-size:12px;font-weight:700;line-height:26px}
  .rec-box{background:#F6F7FE;border-radius:8px;padding:16px 20px;margin-bottom:12px}
  .rec-title{font-size:20px;color:#333;font-weight:700;margin-bottom:4px}
  .rec-major{font-size:12px;color:#4C6DE9;font-weight:700}
  .rec-why{font-size:14px;color:#3D3D3D;line-height:1.6}
  .prob-hl{color:#4C6DE9}
  /* trend simple */
  .trend-simple{display:table;width:100%}
  .trend-row{display:table-row}
  .trend-yr{display:table-cell;font-size:13px;color:#333;font-weight:700;padding:6px 0}
  .trend-rk{display:table-cell;text-align:right;font-size:14px;color:#4C6DE9;font-weight:700;padding:6px 0}
  /* suggestions */
  .sug-item{margin-bottom:6px;font-size:14px;color:#3D3D3D}
  .sug-dot{color:#4C6DE9;font-weight:700;margin-right:6px}
  /* fallback card */
  .fallback-card{background:#fff;border-radius:8px;padding:20px;margin-bottom:12px;page-break-inside:avoid}
  .fallback-text{font-size:14px;color:#94a3b8;text-align:center;padding:20px 0}
  .fallback-table{width:100%;border-collapse:collapse;margin-top:12px}
  .fallback-table th{background:#f1f5f9;padding:8px 12px;text-align:left;font-size:13px;color:#475569;font-weight:700;border-bottom:1px solid #e2e8f0}
  .fallback-table td{padding:8px 12px;font-size:13px;border-bottom:1px solid #e2e8f0;color:#333}
  /* footer */
  .ft{text-align:center;font-size:11px;color:#94a3b8;margin-top:20px;padding-top:12px;border-top:1px solid #e2e8f0}
  .ft p{margin:4px 0}
  .ft .note{font-style:italic}
  /* subtitle */
  .sub-t{font-size:12px;color:#8E8E8E;margin-bottom:12px}
  /* spacer */
  .icon-success{background-image:url(data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAMAAABEpIrGAAAAnFBMVEUAAABAvwBttgBqqhVmqhFgnxBgrxBgryBrrhtdohddrhdgqhVjqhVmqhdkqhlkqxdlqhlkqhhjqBhkqhdkqRdjqRhlqhhjrBdkqhhjqRljqRhiqRhjqhhkqxhkqhdjqRlkqhhjqxhjqhhjqhhjqhhkqhhjqhhjqhhjqhhjqhhjqxhjqhhjqhhjqhhjqxhjqhhjqRdjqhdjqhhjqhinLQO7AAAAM3RSTlMABAcMDxAQEBMWFhgkLTNPUVRVV1lfYGJ1homMk5eZm72/wsfIytTh4urs8/T4+Pn6+v18BTbpAAABJUlEQVQ4y4WT2VaDQBBES1BEQgIJSlgURBDZZIT6/3/zgYSw6fTbnNs1vQOjqU6UlW1bZpGjYm1m3HC0JjYXWAl+SJH4rmW5fiJIEShTvkvJytOvT92ryHR34/uCfahNFVrYs9iP+oK1vczJrllc/lBS1od11oea6ZBHwN7eKAt2zwAATMEQmxZSmABiVtq2g1YxBtSG3prdvz4D8NiocCj0Nf/kFwBd0EHEZIv3LwCQMEJGf4ufAQA+M5R0AeDuceQPI4fLEi0tAHj/Pq30gMX26vDB7rTUDw6XEEbO7rjQDyGuSQ4ecw6f2a1MI2d3nnMkjCaNMnJyznVBZ9pqI5/zodXTYT29HdfDko9bujDylZMurXzt5YcDKIH49/Tkx/v3+f8Cgbs0VuL49l0AAAAASUVORK5CYII=);background-size:contain;background-repeat:no-repeat;display:inline-block} .icon-fail{background-image:url(data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAMAAABEpIrGAAAAvVBMVEUAAAD/VVX/SUn/OTn/QED/Ozv/Nzf/MzPxOTn0QED2QED3QED/Ojr/QED5Pj7/QED/Pj7/QED7QUH7Pz/7Pz/8Pz/8PT38PT38QUH8Pj78PT38Pj75Pj78Pz/6Pj76Pz/9PT36PT37Pz/7Pj77Pj75Pj75Pj77Pj77Pz/6Pj76Pj76PT38PT38Pz/7PT36Pj77Pj76Pj76Pj76Pj77Pj76Pj77Pj76Pj76Pj77Pj77PT36Pj76Pj76PT36Pj69mtJ9AAAAPnRSTlMAAwcJDA0ODxIYHCAjLC0wMTQ/QUVJS09PUlNXWl1ebnBxcnN0g4eIipeZmpqbq73GyOLq6+7y9Pj4+fv8/fyr+f4AAAEtSURBVDjLhVPbVoNADJwiWqqotVVQEbUigqDlWm7K/P9n+WDtLlt7yNNOstmdJBNgZ7oTZUXbFlnk6Ng3M665szo2lbAWdGST+K5luX7SkF2gyfFZSpae8QcNryTTmYhf5OzDqZwxDXvm57v8nJWtcrIr5ts3tJTVfJ/1vGL6yyNgb/9TFm57BgBgdgyF9+RYnEN2JoAPloLfK/ksmJaMAb2mJ5I+yXeBPNY6HDaGcL2RvkBGQwcRE4nYC/kkwYQRMjkFj+SDBH1mKOhKnhvyWoIuC7S0JM8VeSlBi61y4Yw8VS4Mvzj6/tKUL4YkcX8HheSwTCyXUMocNmpFrpRGDVu9JtdKqxHLw1psNgtlWMq4J5O9cR8UjL0VzLjkRkU7LvvxxRlfvfHlPbz+PwQEPT1/mIqDAAAAAElFTkSuQmCC);background-size:contain;background-repeat:no-repeat;display:inline-block} .icon-reasonable{background-image:url(data:image/png;base64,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);background-size:contain;background-repeat:no-repeat;display:inline-block}
  .spc{height:40px}
</style></head><body><div class="page">

<#-- ============ HERO ============ -->
<#assign prov = (student.province!"-")>
<#assign subj = (student.subjectCombination!"-")>
<#assign tScore = (student.totalScore!"-")>
<#assign rnk = (student.rank!"-")>

<div class="hero">
  <div class="hero-title">志愿填报解读</div>
  <div class="hero-no">志愿${.now?string("yyyyMMdd")}</div>
  <div class="hero-info">${prov}/${subj}/${tScore}分/${rnk}</div>
  <#if ai?? && ai.meta??>
    <#if ai.meta.overall == "ALL_FAILED" || ai.meta.rationality == "FALLBACK">
      <div class="hero-badge badge-pending">待人工复核</div>
    <#else>
      <#assign evalText = (ai.overallEvaluation!"") + (ai.conclusionAdvice.overallSummary!"")>
      <#assign isRisk = evalText?matches(".*(风险|不合理|危险|严重|问题).*")>
      <div class="hero-badge ${isRisk?then("badge-risk","badge-ok")}">${isRisk?then("存在风险","合理")}</div>
    </#if>
  <#else>
    <div class="hero-badge badge-pending">数据速览</div>
  </#if>
</div>

<#-- ============ STATUS BAR: 灰度提示 ============ -->
<#if !ai??>
  <div class="fallback-card"><div class="fallback-text">AI 分析正在灰度开放中，当前为您展示数据速览版报告</div></div>
</#if>

<#-- ============ CARDS 1-4: 合理性诊断 (L1, Agent1) ============ -->
<#assign hasRationality = (ai?? && ai.meta?? && ai.meta.rationality == "OK")>

<#if !ai?? || ai.meta.rationality != "SKIPPED">
  <#if hasRationality>

    <!-- Card 1: overall evaluation -->
    <div class="card">
      <div class="card-hd">填报合理性解读</div>
      <div class="card-bd"><p>${ai.overallEvaluation!""}</p></div>
    </div>

    <!-- Card 2: rationality 6 checks -->
    <#if ai.rationalityCheck??>
    <#assign rc = ai.rationalityCheck>
    <#function isOk expected text> <#local kw = (text!"")?split("[，,]","r")?first?trim> <#return kw == expected> </#function>
    <div class="card">
      <div class="card-hd">填报合理性6条</div>
      <div class="card-bd">
        <div class="chk-table">
          <#if rc.subjectMatch??>
          <div class="chk-item"><div class="chk-icon"><span class="${isOk("匹配",rc.subjectMatch)?then("icon-success","icon-fail")}"></span></div><div class="chk-text">${rc.subjectMatch}</div></div>
          </#if>
          <#if rc.tierReasonable??>
          <div class="chk-item"><div class="chk-icon"><span class="${isOk("合理",rc.tierReasonable)?then("icon-success","icon-fail")}"></span></div><div class="chk-text">${rc.tierReasonable}</div></div>
          </#if>
          <#if rc.lackSafeVolunteer??>
          <div class="chk-item"><div class="chk-icon"><span class="${isOk("安全",rc.lackSafeVolunteer)?then("icon-success","icon-fail")}"></span></div><div class="chk-text">${rc.lackSafeVolunteer}</div></div>
          </#if>
          <#if rc.noAdjustmentSelected??>
          <div class="chk-item"><div class="chk-icon"><span class="${isOk("已勾选",rc.noAdjustmentSelected)?then("icon-success","icon-fail")}"></span></div><div class="chk-text">${rc.noAdjustmentSelected}</div></div>
          </#if>
          <#if rc.majorFocused??>
          <div class="chk-item"><div class="chk-icon"><span class="${isOk("聚焦",rc.majorFocused)?then("icon-success","icon-fail")}"></span></div><div class="chk-text">${rc.majorFocused}</div></div>
          </#if>
          <#if rc.tooConcentratedRegion??>
          <div class="chk-item"><div class="chk-icon"><span class="${isOk("分散",rc.tooConcentratedRegion)?then("icon-success","icon-fail")}"></span></div><div class="chk-text">${rc.tooConcentratedRegion}</div></div>
          </#if>
        </div>
      </div>
    </div>
    </#if>

    <!-- Card 3: score rank -->
    <#if ai.scoreRankAnalysis??>
    <#assign sr = ai.scoreRankAnalysis>
    <div class="card">
      <div class="card-hd">成绩位次解读</div>
      <div class="card-bd">
        <p>考生本省高考总分为 <span class="hl">${student.totalScore!"-"}</span> 分，全省排位为 <span class="hl">${student.rank!"-"}</span> 名。</p>
        <p>${sr.levelEvaluation!""}</p>
      </div>
    </div>
    </#if>

    <!-- Card 4: batch info -->
    <#if ai.batchInfo?? && batchRule??>
    <#assign bi = ai.batchInfo>
    <div class="card">
      <div class="card-hd">填报批次解读</div>
      <div class="card-bd">
        <p>${batch!""}实行${batchRule.admissionRule!""}。${bi.suggestion!""}</p>
      </div>
    </div>
    </#if>

  <#else>
    <!-- Rationality group fallback (collapsed into single card, D15) -->
    <div class="fallback-card">
      <div class="fallback-text">${(ai.fallback.rationality)!"志愿合理性分析暂不可用。"}</div>
      <div class="sub-t">以下是您填报的志愿数据摘要，供人工参考：</div>
      <table class="fallback-table">
        <tr><th>序号</th><th>院校</th><th>专业组</th><th>类型</th><th>调剂</th></tr>
        <#if aspirations??><#list aspirations as a><tr>
          <td>${a_index + 1}</td><td>${a.universityName!"-"}</td><td>${a.universityCode!"-"}</td><td>${a.cwbType!"-"}</td><td>${a.isAdjust?then("是","否")}</td>
        </tr></#list></#if>
      </table>
    </div>
  </#if>
</#if>

<#-- ============ CARDS 5-9: 就业市场 (L3, Agent2) ============ -->
<#assign hasEmployment = (ai?? && ai.meta?? && ai.meta.employment == "OK")>

<#if !ai?? || ai.meta.employment != "SKIPPED">
  <#if hasEmployment>
    <!-- Card 5: major employment analysis -->
    <#if ai.majorEmploymentAnalysis??>
    <div class="card">
      <div class="card-hd">专业与就业解读</div>
      <div class="card-bd">
        <#list (ai.majorEmploymentAnalysis!"")?split("\n") as para>
          <#if para?trim?length gt 0><p>${para?trim?replace("[*][*]([^*]+)[*][*]", "$1", "r")}</p></#if>
        </#list>
      </div>
    </div>
    </#if>

    <!-- Card 6: salary trend (XChart PNG) -->
    <#if ai.chart_salary_png??>
    <div class="card">
      <div class="card-hd">薪酬趋势</div>
      <div class="card-bd">
        <img src="data:image/png;base64,${ai.chart_salary_png}" style="width:100%;display:block" alt="薪酬趋势图"/>
        <#if salaryTrendList?? && (salaryTrendList?size gt 0) && salaryTrendList[0].dataSource??><p class="sub-t">*数据来源:${salaryTrendList[0].dataSource!"-"}</p></#if>
      </div>
    </div>
    </#if>

    <!-- Card 7: employment trend (XChart PNG) -->
    <#if ai.chart_employment_png??>
    <div class="card">
      <div class="card-hd">就业趋势</div>
      <div class="card-bd">
        <img src="data:image/png;base64,${ai.chart_employment_png}" style="width:100%;display:block" alt="就业趋势图"/>
        <#if ai.employmentTrend?? && ai.employmentTrend.overallTrend??><p class="sub-t">*${ai.employmentTrend.overallTrend}</p></#if>
      </div>
    </div>
    </#if>

    <!-- Card 8: industry distribution -->
    <#if industryDistributionList?? && (industryDistributionList?size gt 0)>
    <div class="card">
      <div class="card-hd">就业行业分布</div>
      <div class="card-bd">
        <#list industryDistributionList as ind>
          <div class="ind-row"><span class="ind-name">${ind.industryName!""}</span><span class="ind-bar"><div class="prog-track"><div class="prog-fill" style="width:${ind.proportion!"0"}%"></div></div></span><span class="ind-pct">${ind.proportion!"0"}%</span></div>
        </#list>
      </div>
    </div>
    </#if>

    <!-- Card 9: suitable positions -->
    <#if suitablePositions?? && (suitablePositions?size gt 0)>
    <div class="card">
      <div class="card-hd">适合职位</div>
      <div class="card-bd">
        <#list suitablePositions?chunk(2) as pair>
          <div class="pos-grid">
            <#list pair as pos>
              <div class="pos-cell"><div class="pos-name">${pos.positionName!""}</div><div class="pos-tag">${pos.feature!""}</div></div>
            </#list>
          </div>
        </#list>
      </div>
    </div>
    </#if>

  <#else>
    <!-- Employment group fallback (collapsed, D15) -->
    <div class="fallback-card">
      <div class="fallback-text">${(ai.fallback.employment)!"就业市场分析暂不可用。以下为您选择的专业方向基本信息，供人工参考。"}</div>
    </div>
  </#if>
</#if>

<#-- ============ CARDS 10-12: 推荐总结 (L2, Agent3) ============ -->
<#assign hasRecommend = (ai?? && ai.meta?? && ai.meta.recommend == "OK")>

<#if !ai?? || ai.meta.recommend != "SKIPPED">
  <#if hasRecommend>
    <!-- Card 10: admission trend (XChart PNG) -->
    <#if ai.chart_admission_png??>
    <div class="card">
      <div class="card-hd">录取趋势解读</div>
      <div class="card-bd">
        <img src="data:image/png;base64,${ai.chart_admission_png}" style="width:100%;display:block" alt="录取趋势图"/>
        <#if admissionTrendList?? && (admissionTrendList?size gt 0)>
        <#if ai.admissionTrendList??>
          <#list ai.admissionTrendList as ata>
            <p class="sub-t">${ata.universityName!""}：${ata.analysis!""}</p>
          </#list>
        </#if>
      </div>
    </div>
    </#if>
    </#if>

    <!-- Card 11: recommended volunteer -->
    <#if ai.recommendedVolunteer??>
    <#assign rv = ai.recommendedVolunteer>
    <div class="card rec-card">
      <div class="card-hd" style="position:relative">最有机会投档志愿<div class="rec-badge">核心推荐</div></div>
      <div class="card-bd">
        <div class="rec-box">
          <div class="rec-title">${rv.universityName!"-"}</div>
          <div class="rec-major">专业：${rv.majorName!"-"}</div>
        </div>
        <div class="rec-why">
          结合历年数据与今年招生计划增量，该志愿录取概率高达 <span class="prob-hl"><#assign ar = rv.admissionRate!"0"?number><#if ar lt 1>${(ar*100)?round}<#else>${ar}</#if>%</span>。${rv.comment!""}
        </div>
      </div>
    </div>
    </#if>

    <!-- Card 12: conclusion -->
    <#if ai.conclusionAdvice??>
    <#assign ca = ai.conclusionAdvice>
    <div class="card">
      <div class="card-hd">总结</div>
      <div class="card-bd">
        <p>${ca.overallSummary!""}</p>
        <#if ca.suggestions??>
          <#if ca.suggestions?is_sequence>
            <#list ca.suggestions as s>
              <#if s?trim?length gt 0><div class="sug-item"><span class="sug-dot">•</span>${s?trim}</div></#if>
            </#list>
          <#else>
            <#list (ca.suggestions!"")?split(";","r") as s>
              <#if s?trim?length gt 0><div class="sug-item"><span class="sug-dot">•</span>${s?trim}</div></#if>
            </#list>
          </#if>
        </#if>
      </div>
    </div>
    </#if>

  <#else>
    <!-- Recommend group fallback (collapsed, D15) -->
    <div class="fallback-card">
      <div class="fallback-text">${(ai.fallback.recommend)!"录取趋势与总结暂不可用。以下为您填报的志愿列表汇总，供人工参考。"}</div>
      <table class="fallback-table">
        <tr><th>序号</th><th>院校</th><th>专业组</th><th>类型</th></tr>
        <#if aspirations??><#list aspirations as a><tr>
          <td>${a_index + 1}</td><td>${a.universityName!"-"}</td><td>${a.universityCode!"-"}</td><td>${a.cwbType!"-"}</td>
        </tr></#list></#if>
      </table>
    </div>
  </#if>
</#if>

<#-- ============ FOOTER ============ -->
<div class="spc"></div>
<div class="ft">
  <p>本报告由点点升学系统生成 | 数据来源：学校录入系统</p>
  <p class="note">报告中AI分析内容仅供参考，实际志愿填报请以官方发布为准</p>
</div>

</div></body></html>',
  data_source_config = '{"sources":[{"type":"SQL_LOCAL","resultKey":"student","sql":"SELECT * FROM v_report_student WHERE student_id=#{studentId} LIMIT 1"},{"type":"SQL_LOCAL","resultKey":"aspirations","sql":"SELECT university_name AS universityName, university_code AS universityCode, cwb_type AS cwbType, cwb_sort AS cwbSort, is_adjust AS isAdjust, GROUP_CONCAT(major_name ORDER BY major_code) AS majors, MAX(tags) AS tags FROM v_report_aspiration WHERE student_id=#{studentId} GROUP BY university_name, university_code, cwb_type, cwb_sort, is_adjust ORDER BY cwb_sort"},{"type":"SQL_LOCAL","resultKey":"salaryTrendList","sql":"SELECT * FROM v_report_salary_trend WHERE studentId=#{studentId}"},{"type":"SQL_LOCAL","resultKey":"employmentByMajor","sql":"SELECT * FROM v_report_employment_metric WHERE studentId=#{studentId}"},{"type":"SQL_LOCAL","resultKey":"admissionTrendList","sql":"SELECT * FROM v_report_admission_trend WHERE studentId=#{studentId}"},{"type":"SQL_LOCAL","resultKey":"industryDistributionList","sql":"SELECT * FROM v_report_industry_distribution"},{"type":"SQL_LOCAL","resultKey":"suitablePositions","sql":"SELECT * FROM v_report_suitable_position"},{"type":"SQL_LOCAL","resultKey":"totalCandidates","sql":"SELECT * FROM v_report_total_candidates WHERE province=#{province} AND subjectType=#{subjectType} LIMIT 1"},{"type":"SQL_LOCAL","resultKey":"batchRule","sql":"SELECT * FROM v_report_batch_rule WHERE province=#{province} AND batch=#{batch} LIMIT 1"},{"type":"SQL_LOCAL","resultKey":"requiredSubjects","sql":"SELECT * FROM v_report_required_subject"}]}',
  version = '2.0'
WHERE template_code = 'zhiyuan_E1';

-- V13.2: 重写 t_template_section — 5 组, 对齐 3 Agent + 等级分层
DELETE FROM t_template_section WHERE template_id = (SELECT id FROM t_report_template WHERE template_code = 'zhiyuan_E1');

INSERT INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'hero', '报告页头与考生信息', 'static_text', 1, 1, 0, 0
FROM t_report_template t WHERE t.template_code = 'zhiyuan_E1';

INSERT INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'rationality', '志愿合理性诊断(卡1-4)', 'ai_zy_rationality', 1, 2, 1, 0.35
FROM t_report_template t WHERE t.template_code = 'zhiyuan_E1';

INSERT INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'employment', '就业市场分析(卡5-9)', 'ai_zy_employment', 3, 3, 1, 0.30
FROM t_report_template t WHERE t.template_code = 'zhiyuan_E1';

INSERT INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'recommend', '录取趋势与总结(卡10-12)', 'ai_zy_recommend', 2, 4, 1, 0.35
FROM t_report_template t WHERE t.template_code = 'zhiyuan_E1';

INSERT INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'footer', '报告页脚', 'static_footer', 1, 5, 0, 0
FROM t_report_template t WHERE t.template_code = 'zhiyuan_E1';
