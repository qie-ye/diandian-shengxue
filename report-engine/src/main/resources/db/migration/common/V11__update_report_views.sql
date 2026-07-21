-- V11: 重建报告视图 — 补 camelCase 别名(修复 snake_case→模板 camelCase 断裂) + 志愿表补 is_adjust

-- V11.1: 学生档案视图 — 列别名对齐 FreeMarker ${student.xxx} 模板契约
CREATE OR REPLACE VIEW v_report_student AS
SELECT 
    ui.id AS studentId,
    ui.id AS student_id,
    ui.student_name AS name,
    ui.student_sex AS gender,
    ui.student_phone AS phone,
    ui.enroll_area AS province,
    ui.primary_subject AS primarySubject,
    ui.secondary_subject AS secondarySubject,
    CONCAT(IFNULL(ui.primary_subject,''), IFNULL(ui.secondary_subject,'')) AS subjectCombination,
    ui.school_name AS schoolName,
    ui.score,
    ui.total_score AS totalScore,
    ui.regional_rank AS `rank`,
    ui.grade,
    ui.enroll_year AS enrollYear,
    ui.aspiration_category AS aspirationCategory,
    ui.create_time AS createdAt,
    ui.update_time AS updatedAt
FROM gk_user_info ui;

-- V11.2: 志愿列表视图 — 补 is_adjust 字段 (rationalityCheck.noAdjustmentSelected 的数据依据)
CREATE OR REPLACE VIEW v_report_aspiration AS
SELECT
    ma.user_id AS studentId,
    ma.user_id AS student_id,
    ma.gk_info_id AS gkInfoId,
    ma.college_name AS universityName,
    ma.enrollment_code AS universityCode,
    ma.cwb_type AS cwbType,
    ma.cwb_sort AS cwbSort,
    ma.is_adjust AS isAdjust,
    ma.province,
    ma.tags,
    mam.major_name AS majorName,
    mam.major_code AS majorCode,
    ma.create_time AS createdAt
FROM gk_my_aspiration ma
LEFT JOIN gk_my_aspiration_major mam ON ma.id = mam.aspiration_id;
