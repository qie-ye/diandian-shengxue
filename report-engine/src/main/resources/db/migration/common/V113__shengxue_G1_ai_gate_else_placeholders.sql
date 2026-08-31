-- V113: shengxue_G1 AI 门控补 <#else> 降级占位 —— 消除"整章静默消失"（踩坑记录 #3 的预防项）
-- 依据: 用户拍板。背景: ai.reportData 缺失/键名不匹配（如缓存陈旧导致 outputKey 错位）时，
--       解读章节（2.2-2.6）与深度解读章节被 <#if ai.reportData??> 门控**整章静默吞掉**，连降级提示都没有，
--       家长看到的是莫名其妙的空白；核心结论/行动清单两章原本就有 else，行为不一致。
-- 改动: 5 处顶层门控补 <#else> 降级占位（措辞与既有「该板块暂未生成。」口径一致，章节级注明可重新生成）:
--  ① 解读章大门控（2.2-2.6）→「该板块内容本次未能生成，可稍后重新生成查看。」
--  ② 3.1 diagnosis 卡 →「该板块暂未生成。」
--  ③ 3.2 portraits 卡 →「该板块暂未生成。」
--  ④ 3.4 priority 提分卡 + 深度解读章大门控（一个锚点补两处）→ 同上口径
--  ⑤ 4.x actions 卡 →「该板块暂未生成。」
-- 说明: 纯模板迁移；intervalNote 为提分卡内小字，缺省不占位（不可见即无感）。
-- 幂等: 精确 REPLACE + 存在性守卫。
-- 回滚: V113_rollback.sql（从 report_template_backup_v113 恢复模板全文/数据源配置）。

-- 0) 备份模板全文 + 数据源配置（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v113 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  data_source_config JSON NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V113 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v113 (template_code, html_content, data_source_config, version)
SELECT template_code, html_content, data_source_config, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v113 b WHERE b.template_code = t_report_template.template_code);

-- 1) 解读章大门控（2.2-2.6）补 else
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'暂无兴趣测评数据。</div></div>
</#if>
</#if>
</section>',
'暂无兴趣测评数据。</div></div>
</#if>
<#else>
<div class="degraded">该板块内容本次未能生成，可稍后重新生成查看。</div>
</#if>
</section>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%暂无兴趣测评数据。</div></div>%';

-- 2) 3.1 diagnosis 卡补 else
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'六科等级摆在一起，看出什么门道？</div><div class="text-sm">${ai.reportData.diagnosis}</div></div></#if>',
'六科等级摆在一起，看出什么门道？</div><div class="text-sm">${ai.reportData.diagnosis}</div></div>
<#else>
<div class="degraded">该板块暂未生成。</div></#if>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%${ai.reportData.diagnosis}</div></div></#if>%';

-- 3) 3.2 portraits 卡补 else
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'给家长的话</span><br>${(p.parent)!"-"}</div>
</div>
</#list></#if>
<#-- 3.3 区间解读 -->',
'给家长的话</span><br>${(p.parent)!"-"}</div>
</div>
</#list><#else>
<div class="degraded">该板块暂未生成。</div></#if>
<#-- 3.3 区间解读 -->')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%${(p.parent)!"-"}%';

-- 4) 3.4 priority 提分卡 + 深度解读章大门控补 else（一个锚点补两处）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'：${pr.note}</p></#if></#list></div></div>
</#if>
</#if>
</section>',
'：${pr.note}</p></#if></#list></div></div>
<#else>
<div class="degraded">该板块暂未生成。</div>
</#if>
<#else>
<div class="degraded">该板块内容本次未能生成，可稍后重新生成查看。</div>
</#if>
</section>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%gain-note-item%';

-- 5) 4.x actions 卡补 else
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'</div>
</#list></#if>
<#if ai.reportData.habit??>',
'</div>
</#list><#else>
<div class="degraded">该板块暂未生成。</div></#if>
<#if ai.reportData.habit??>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<#if ai.reportData.habit??>%';

-- 版本号 +1（V112 定版 2.20 → 2.21）
UPDATE t_report_template
SET version = '2.21'
WHERE template_code = 'shengxue_G1';
