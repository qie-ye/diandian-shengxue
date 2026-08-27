-- V84: shengxue_G1 2.5「新高考怎么考、怎么招」改为 省份考生模式与投档规则（数据驱动）+ 折叠交互
-- 背景: ① 全库无 collapse 展开 JS/「点击展开」提示，折叠详情恒为 max-height:0，永远无法展开；
--       ② 并发的 V69 已用 scoreRank.provinceRule 数据驱动 2.5（header=模式与投档规则 + 详情表），
--          但其生效依赖其自身守卫命中；本迁移做两分支兜底，保证 2.5 一定是
--          「省份考生模式与投档规则 + 点击展开」形态：
--          A. 若 V69 已生效（header 为 ${gkMode}模式与投档规则）→ 补省份前缀 + 点击展开提示；
--          B. 若仍为 V57 静态广东卡（如 V69 未部署/未生效的环境）→ 整块替换为省份数据驱动版本。
--       ③ 折叠展开 JS（D1COLLAPSE）+ CSS（.collapse-hint / chevron 旋转）。
-- 数据: scoreRank.provinceRule（gkMode/admissionMode/aspirationNum/majorNum/isAdjust，由 V67/V69 数据源接入，
--       缺省显示"暂无"，不报错）。
-- 幂等: 精确 REPLACE + 守卫（NOT LIKE '%collapse-hint%' 已在一次则跳过；D1COLLAPSE 同理）。
-- 回滚: V84_rollback.sql（从 report_template_backup_v84 恢复全文 + 版本号）。

-- 0) 备份当前全文（幂等，仅首执行时备份）
CREATE TABLE IF NOT EXISTS report_template_backup_v84 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V84 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v84 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v84 b WHERE b.template_code = t_report_template.template_code);

-- 1) CSS：折叠交互样式（锚：@keyframes fadeUp 后 </style> 前）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'@keyframes fadeUp{from{opacity:0;transform:translateY(16px)}to{opacity:1;transform:translateY(0)}}
</style>',
'@keyframes fadeUp{from{opacity:0;transform:translateY(16px)}to{opacity:1;transform:translateY(0)}}
.collapse-header{cursor:pointer;text-align:left;font-family:inherit}
.collapse-hint{font-size:12px;font-weight:500;color:var(--primary);margin-right:6px;flex:none}
.collapse-header svg{transition:transform .35s ease}
.collapse.open .collapse-header svg{transform:rotate(180deg)}
</style>')
WHERE template_code = 'shengxue_G1'
  AND html_content NOT LIKE '%collapse-hint%';

-- 2) 分支 A：V69 已生效的省份模式 header → 补省份前缀 + 点击展开提示
--    守卫不用 collapse-hint（CSS 步骤已引入该字样），用目标串判定幂等
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="collapse-header">${(scoreRank.provinceRule.gkMode)!\"\"}模式与投档规则<svg',
'<div class="collapse-header"><span>${(student.enrollArea)!\"本省\"}考生模式与投档规则：${(scoreRank.provinceRule.gkMode)!\"\"}</span><span class="collapse-hint">点击展开</span><svg')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%模式与投档规则<svg%'
  AND html_content NOT LIKE '%考生模式与投档规则：%';

-- 3) 分支 B：仍为 V57 静态广东卡（V69 守卫 bug 未生效时的环境）→ 整块替换为省份数据驱动 + 点击展开
--    守卫用静态卡自身标记（REPLACE 幂等，旧串不存在即 no-op）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="card"><div class="card-header"><div><div class="card-title">新高考怎么考、怎么招？</div><div class="card-sub">高一首次附，可折叠</div></div><span class="tag tag-info">已解锁</span></div>
<div class="collapse"><div class="collapse-header">广东"3+1+2"模式与赋分规则<svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg></div>
<div class="collapse-body"><table class="data-table"><thead><tr><th>规则</th><th>一句话讲清</th></tr></thead><tbody>
<tr><td>广东模式"3+1+2"</td><td>语数外统考 + 物理/历史二选一 + 化学生物政治地理四选二</td></tr>
<tr><td>等级赋分</td><td>四选二科目按排名赋分，不按卷面分</td></tr>
<tr><td>批次与投档</td><td>本科批按"院校专业组"平行志愿投档</td></tr>
</tbody></table></div></div>',
'<div class="card"><div class="card-header"><div><div class="card-title">新高考怎么考、怎么招？</div><div class="card-sub">省份考生模式与投档规则</div></div><span class="tag tag-info">已解锁</span></div>
<div class="collapse"><div class="collapse-header"><span>${(student.enrollArea)!\"本省\"}考生模式与投档规则：${(scoreRank.provinceRule.gkMode)!\"\"}</span><span class="collapse-hint">点击展开</span><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg></div>
<div class="collapse-body"><table class="data-table"><thead><tr><th>规则</th><th>一句话讲清</th></tr></thead><tbody>
<tr><td>高考模式</td><td>${(scoreRank.provinceRule.gkMode)!\"暂无\"}</td></tr>
<tr><td>投档模式</td><td>${(scoreRank.provinceRule.admissionMode)!\"暂无\"}</td></tr>
<tr><td>志愿数量</td><td>最多可填 ${(scoreRank.provinceRule.aspirationNum)!\"暂无\"} 个志愿，每志愿 ${(scoreRank.provinceRule.majorNum)!\"暂无\"} 个专业</td></tr>
<tr><td>调剂建议</td><td>${(scoreRank.provinceRule.isAdjust?? && scoreRank.provinceRule.isAdjust)?string(\"建议服从调剂\",\"不建议服从调剂\")}</td></tr>
</tbody></table></div></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%广东"3+1+2"模式与赋分规则%';

-- 4) JS：D1COLLAPSE 折叠切换（锚：D1NAV 脚本结尾 </script> + </body></html>）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'</script>
</body></html>',
'</script>
<script>/*D1COLLAPSE*/document.querySelectorAll(".collapse .collapse-header").forEach(function(h){h.addEventListener("click",function(){h.closest(".collapse").classList.toggle("open");});});</script>
</body></html>')
WHERE template_code = 'shengxue_G1'
  AND html_content NOT LIKE '%D1COLLAPSE%';

-- 5) 版本号 +1（V76 定版 2.6 → 2.7）
UPDATE t_report_template
SET version = '2.7'
WHERE template_code = 'shengxue_G1';