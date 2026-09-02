-- V127: shengxue_G1 2.1 段位图选场逻辑 —— 小程序传入多份成绩时只取"高一阶段 开学模拟考"
-- 依据: 用户新增修改意见 —— "小程序如果传入多份成绩我们只取 高一阶段的开学模拟考这个类型的成绩"。
-- 现状: 线上模板 2.1 直接把 scores 全部场次的科目扁平化进 segList（多份成绩会重复出科目、段位错乱）。
-- 实现: 在构建 segList 前先选场 ——
--   ① 优先取 grade 含"高一"或 examName 含"高一"，且 examType 或 examName 含"开学"的那一场（覆盖"开学模拟考/开学摸底考"两种措辞）；
--   ② 找不到时兜底取第一份有成绩的场次（保持单场语义，避免重复科目）；
--   ③ 后续 hasAnyTier/radar 逻辑不变，仍以所选场的 tier 为准。
-- 作用范围: 仅 shengxue_G1（2.1 段位结构图）。
-- 红线: 该过滤按数据值（grade/examType/examName）筛选，非 templateCode/agentCode/module 分支，属数据筛选；如需更严格配置驱动可后续把目标考试类型登记进配置表。
-- 幂等: 精确 REPLACE + 存在性守卫（%targetExam%）。
-- 回滚: V127_rollback.sql（从 report_template_backup_v127 恢复模板全文 + 版本号）。

-- 0) 备份模板全文（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v127 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V127 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v127 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v127 b WHERE b.template_code = t_report_template.template_code);

-- 1) 2.1 segList 构建前先选场（只取高一+开学；兜底第一份有成绩）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#assign segList=[]><#list scores as exam><#list exam.scores![] as it><#if it?? && it.subjectName??><#assign segList=segList + [it]></#if></#list></#list>',
'<#assign targetExam=scores[0]><#assign pickedTarget=false><#list scores as exam><#if exam?? && !pickedTarget><#assign nm=(exam.examName!"")?string><#assign ty=(exam.examType!"")?string><#assign g=(exam.grade!"")?string><#if (g?contains("高一") || nm?contains("高一")) && (ty?contains("开学") || nm?contains("开学"))><#assign targetExam=exam><#assign pickedTarget=true></#if></#if></#list><#if !pickedTarget><#list scores as exam><#if exam?? && exam.scores?? && exam.scores?is_sequence && (exam.scores?size gt 0)><#assign targetExam=exam><#assign pickedTarget=true><#break></#if></#list></#if><#assign segList=[]><#list targetExam.scores![] as it><#if it?? && it.subjectName??><#assign segList=segList + [it]></#if></#list>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<#assign segList=[]><#list scores as exam><#list exam.scores![] as it>%'
  AND html_content NOT LIKE '%targetExam%';

-- 2) 版本号 +1（2.23 → 2.24）
UPDATE t_report_template
SET version = '2.24'
WHERE template_code = 'shengxue_G1';
