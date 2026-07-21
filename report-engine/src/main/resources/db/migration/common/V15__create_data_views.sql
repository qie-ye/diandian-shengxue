-- V15: 创建数据服务数据读取视图 (8个, 对应数据服务接口需求 2.3-2.10)

-- 2.3 薪酬趋势
CREATE OR REPLACE VIEW v_report_salary_trend AS
SELECT student_id AS studentId, major_name AS majorName,
       entry_level_salary AS entryLevelSalary, salary_after_2year AS salaryAfter2Year,
       salary_after_5years AS salaryAfter5Years, data_source AS dataSource
FROM gk_salary_trend;

-- 2.4 就业指标
CREATE OR REPLACE VIEW v_report_employment_metric AS
SELECT student_id AS studentId, major_name AS majorName,
       employment_rate AS employmentRate, demand_growth AS demandGrowth
FROM gk_employment_metric;

-- 2.5 院校录取趋势
CREATE OR REPLACE VIEW v_report_admission_trend AS
SELECT student_id AS studentId, university_name AS universityName,
       year, `rank`
FROM gk_admission_trend;

-- 2.6 专业选科要求
CREATE OR REPLACE VIEW v_report_required_subject AS
SELECT major_name AS majorName, required_subjects AS requiredSubjects,
       subject_type AS subjectType
FROM gk_required_subject;

-- 2.7 行业分布
CREATE OR REPLACE VIEW v_report_industry_distribution AS
SELECT industry_name AS industryName, proportion
FROM gk_industry_distribution;

-- 2.8 全省考生总数
CREATE OR REPLACE VIEW v_report_total_candidates AS
SELECT province, subject_type AS subjectType, total_candidates AS totalCandidates, year
FROM gk_total_candidates;

-- 2.9 批次投档规则
CREATE OR REPLACE VIEW v_report_batch_rule AS
SELECT province, batch, admission_rule AS admissionRule,
       volunteer_count AS volunteerCount, adjustment_rule AS adjustmentRule
FROM gk_batch_rule;

-- 2.10 适合职位
CREATE OR REPLACE VIEW v_report_suitable_position AS
SELECT major_name AS majorName, position_name AS positionName,
       feature, industry
FROM gk_suitable_position;
