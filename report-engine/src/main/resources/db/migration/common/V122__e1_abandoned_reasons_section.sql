-- ============================================================
-- V122: zhiyuan_E1 模板 v2.6 → v2.7 — 新增"放弃院校说明"区块（V0 第三刀·渲染侧）
-- 背景: zy_recommend（V120 起）强制输出 abandonedReasons（专家取舍理由），E1 报告需把
--       "专家怎么做减法"渲染成可见区块，破除"静默剔除"黑箱。
-- 本版本: 在第 11 节"总结与核心建议"之前插入第 10.5 节"放弃院校说明（专家取舍）"，
--         FreeMarker 条件渲染 ai.abandonedReasons（缺省时整节隐藏，不影响旧数据）。
-- 幂等: REPLACE + LIKE 守卫 + NOT LIKE 幂等守卫
-- 回滚: V122_rollback.sql
-- ============================================================

-- 1) 插入 10.5 节（锚点: 唯一的"11. 总结与核心建议"HTML注释；其后版本收口）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<!-- 11. 总结与核心建议 -->',
'<!-- 10.5 放弃院校说明（专家取舍） -->
<#if ai.abandonedReasons?? && (ai.abandonedReasons?size gt 0)>
<div class="sec">
  <table class="sec-title-table"><tr>
    <td style="width:26px;"><div class="sec-icon" style="background:#8b5cf6;">弃</div></td>
    <td class="sec-name">放弃院校说明（专家取舍）</td>
    <td style="text-align:right;"><span class="sec-badge">逆向找茬</span></td>
  </tr></table>
  <#list ai.abandonedReasons as ar>
  <div class="check-item">
    <table class="check-table"><tr>
      <td style="width:20px;"><div class="concl-num" style="background:#8b5cf6;">${ar_index + 1}</div></td>
      <td class="check-head">放弃：${ar.universityName!"-"}</td>
    </tr></table>
    <div class="check-body">${ar.reason!""}</div>
  </div>
  </#list>
</div>
</#if>

<!-- 11. 总结与核心建议 -->'),
  version = '2.7'
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%<!-- 11. 总结与核心建议 -->%'
  AND html_content NOT LIKE '%放弃院校说明（专家取舍）%';

-- 2) 版本号统一收口（防 REPLACE 守卫未命中时版本漏 bump）
UPDATE t_report_template
SET version = '2.7'
WHERE template_code = 'zhiyuan_E1'
  AND version = '2.6';
