-- V59: xueqing_D1 段位结构图 —— 成绩表与段位条分离渲染
-- 背景: 前端 scores 契约已立（subjectName/score/classRank/schoolRank + 8084 就绪后 full/rate/rankPct/tier/level），
--       但 8084 分段未就绪期间 tier 为空。原模板把「成绩表」与「段位」耦合渲染：
--       subCnt=0 时整块降级「暂无科目成绩数据」，且无 tier 时无从展示段位列。
-- 修复: ① 成绩表只要有 subjectName/score 即渲染（不再因无 tier 整块降级）；
--       ② 段位列仅在存在任一 tier 数据时展示（subHasTier），无则隐藏该列；
--       ③ 仍仅当完全无成绩项时才显示「暂无科目成绩数据」。
-- 幂等: 基于 V57 已固化的 2.4 模板做三处 REPLACE（subCnt 计算行/表头行/数据行），重复执行不破坏。
-- 注意: FreeMarker 空串判断用 ?has_content（避免 SQL 字符串内单引号转义破坏模板）。
-- 回滚: V59_rollback.sql（从备份表恢复 2.4 全文）

CREATE TABLE IF NOT EXISTS report_template_backup_v59 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V59 模板升级前备份 (xueqing_D1)';

INSERT IGNORE INTO report_template_backup_v59 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'xueqing_D1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v59 b WHERE b.template_code = t_report_template.template_code);

UPDATE t_report_template
SET html_content = REPLACE(
      REPLACE(
        REPLACE(html_content,
          -- 片段A: subCnt 计算行 → 追加 subHasTier 判定
          '<#assign subCnt=0><#list scores as exam><#assign subCnt=subCnt + (exam.scores![])?size></#list>',
          '<#assign subCnt=0><#assign subHasTier=false><#list scores as exam><#assign subCnt=subCnt + (exam.scores![])?size><#list exam.scores![] as it><#if it?? && it.tier?? && it.tier?has_content><#assign subHasTier=true></#if></#list></#list>'),
        -- 片段B: 表头行 → 有 tier 才加「段位」列
        '<table class="data-table"><thead><tr><th>科目</th><th>得分</th></tr></thead><tbody>',
        '<table class="data-table"><thead><tr><th>科目</th><th>得分</th><#if subHasTier><th>段位</th></#if></tr></thead><tbody>'),
      -- 片段C: 数据行 → 有 tier 才渲染段位徽章，无则占位 '-'
      '<#list scores as exam><#list exam.scores![] as it><#if it?? && it.subjectName??><tr><td>${it.subjectName}</td><td>${it.score}</td></tr></#if></#list></#list>',
      '<#list scores as exam><#list exam.scores![] as it><#if it?? && it.subjectName??><tr><td>${it.subjectName}</td><td>${it.score}</td><#if subHasTier><td><#if it.tier?? && it.tier?has_content><span class="tier tier-${it.tier?lower_case}">${it.tier}</span><#else>-</#if></td></#if></tr></#if></#list></#list>'),
    version = '2.5'
WHERE template_code = 'xueqing_D1';