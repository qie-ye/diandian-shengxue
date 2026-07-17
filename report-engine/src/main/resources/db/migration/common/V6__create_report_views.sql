-- V6: 创建报告相关数据库视图

-- V6.1: 学生档案视图
CREATE OR REPLACE VIEW v_report_student AS
SELECT 
    ui.id AS student_id,
    ui.student_name AS name,
    ui.student_sex AS gender,
    ui.student_phone AS phone,
    ui.enroll_area AS province,
    ui.primary_subject,
    ui.secondary_subject,
    ui.score,
    ui.total_score,
    ui.regional_rank AS `rank`,
    ui.grade,
    ui.enroll_year,
    ui.aspiration_category,
    ui.create_time AS created_at,
    ui.update_time AS updated_at
FROM gk_user_info ui;

-- V6.2: 历史成绩视图
CREATE OR REPLACE VIEW v_report_scores AS
SELECT
    us.user_id AS student_id,
    us.exam_id,
    us.exam_type,
    us.exam_name,
    us.exam_date,
    us.academic_year,
    us.class_rank,
    us.school_rank,
    usi.subject_name AS subject,
    usi.score AS subject_score,
    usi.class_rank AS subject_class_rank,
    usi.school_rank AS subject_school_rank
FROM gk_user_scores us
LEFT JOIN gk_user_scores_item usi ON us.id = usi.scores_id;

-- V6.3: 志愿列表视图
CREATE OR REPLACE VIEW v_report_aspiration AS
SELECT
    ma.user_id AS student_id,
    ma.gk_info_id,
    ma.college_name AS university_name,
    ma.enrollment_code AS university_code,
    ma.cwb_type,
    ma.cwb_sort,
    ma.province,
    ma.tags,
    mam.major_name,
    mam.major_code,
    ma.create_time AS created_at
FROM gk_my_aspiration ma
LEFT JOIN gk_my_aspiration_major mam ON ma.id = mam.aspiration_id;
