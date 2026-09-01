-- V122 回滚：zhiyuan_E1 模板 v2.7 → v2.6（移除"放弃院校说明"区块）
-- 说明: 撤销 10.5 节插入；版本号回落 v2.6

-- 1) 移除 10.5 节（恢复为裸 11 节注释）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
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

<!-- 11. 总结与核心建议 -->',
'<!-- 11. 总结与核心建议 -->'),
  version = '2.6'
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%放弃院校说明（专家取舍）%';

-- 2) 版本号统一收口
UPDATE t_report_template
SET version = '2.6'
WHERE template_code = 'zhiyuan_E1'
  AND version = '2.7';
