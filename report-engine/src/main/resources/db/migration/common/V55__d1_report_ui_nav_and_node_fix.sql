-- V55: xueqing_D1 UI 修复 - 导航高亮跟随 + 数据节点去除多余连字符
-- 背景：
--   1. 顶部导航全部为静态锚点，首个写死 .active，点击/滚动不跟随 → 注入轻量 JS（带 /*D1NAV*/ marker，
--      点击切换 + 滚动按 section 位置高亮，纯原生，无外部依赖）。
--   2. "数据节点" 一栏 `${(student.exam)!"-"} ${(student.grade)!"-"}` 在 exam 为空时渲染出 "- 高一"，
--      改为 exam 为空则不拼接（仅显示年级）。
-- 说明：问题3（强弱科无成绩数据）由数据源 scores 缺失导致，模板已正确 fallback，本迁移不改该处。
-- 幂等：JS 注入以 marker 判断（已有则跳过）；数据节点 REPLACE 无命中也无副作用。
-- 回滚: V55_rollback.sql（从备份表恢复）

CREATE TABLE IF NOT EXISTS report_template_backup_v55 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V55 模板升级前备份 (xueqing_D1)';

INSERT IGNORE INTO report_template_backup_v55 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'xueqing_D1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v55 b WHERE b.template_code = t_report_template.template_code);

-- 问题2: 数据节点 exam 为空时不显示连字符 "-"
UPDATE t_report_template
SET html_content = REPLACE(html_content,
    '${(student.exam)!\"-\"} ${(student.grade)!\"-\"}',
    '<#if student.exam?? && student.exam != \"\">${student.exam} </#if>${(student.grade)!\"-\"}')
WHERE template_code = 'xueqing_D1';

-- 问题1: 导航高亮跟随 JS（带 /*D1NAV*/ marker，幂等；JS 内全用双引号避免 SQL 冲突）
UPDATE t_report_template
SET html_content = REPLACE(html_content, '</body>',
    '<script>/*D1NAV*/(function(){function d1nv(){var L=document.querySelectorAll(\".top-nav .nav-item\");var M={};L.forEach(function(a){M[a.getAttribute(\"href\").slice(1)]=a;});var S=Object.keys(M).map(function(id){return document.getElementById(id);}).filter(Boolean);function set(t){L.forEach(function(a){a.classList.toggle(\"active\",a===t);});}L.forEach(function(a){a.addEventListener(\"click\",function(){set(a);});});function os(){var y=window.scrollY+96,cur=S[0];S.forEach(function(s){if(!(s.offsetTop>y+0))cur=s;});if(cur\u0026\u0026M[cur.id])set(M[cur.id]);}window.addEventListener(\"scroll\",os,{passive:true});os();}d1nv();})();</script>' + '</body>'),
    version = '2.3'
WHERE template_code = 'xueqing_D1'
  AND html_content NOT LIKE '%D1NAV%';