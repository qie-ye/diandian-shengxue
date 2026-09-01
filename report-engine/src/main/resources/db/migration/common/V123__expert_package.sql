-- ============================================================
-- V123: 专家知识底座 · 专家包管理表（V1.1 步骤②知识库管理配套）
-- 背景: 专家包内容原为 classpath 内置模板（resources/expert/*.md，业务团队填写后随包部署）。
--       为支持管理端"知识库管理"在线编辑，新增 t_expert_package 表作为专家包的可写来源：
--       content 非空 → 运行时使用 DB 内容；NULL → 回退内置模板（内置为种子）。
-- 本表: 5 行（AG-01~05），content 初始 NULL（未编辑，回退内置模板）。
-- 幂等: CREATE IF NOT EXISTS + INSERT IGNORE
-- 回滚: V123_rollback.sql
-- ============================================================

CREATE TABLE IF NOT EXISTS t_expert_package (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    role VARCHAR(16) NOT NULL COMMENT '角色: AG-01~AG-05',
    role_name VARCHAR(64) NOT NULL COMMENT '角色名',
    content LONGTEXT NULL COMMENT '专家包内容（NULL=未编辑，运行时回退内置模板 resources/expert/*.md）',
    version VARCHAR(32) NOT NULL DEFAULT 'v1.0' COMMENT '业务版本号（v{大}.{小}）',
    updated_by VARCHAR(50) COMMENT '最近更新人',
    updated_at DATETIME COMMENT '最近更新时间',
    UNIQUE KEY uk_expert_role (role)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='专家知识底座·专家包(角色AG-01~05)';

INSERT IGNORE INTO t_expert_package (role, role_name, content, version, updated_by, updated_at) VALUES
('AG-01', '升学规划顾问', NULL, 'v1.0', 'system', NOW()),
('AG-02', '班主任',       NULL, 'v1.0', 'system', NOW()),
('AG-03', '政策解读员',   NULL, 'v1.0', 'system', NOW()),
('AG-04', '结论撰写员',   NULL, 'v1.0', 'system', NOW()),
('AG-05', '叙事作者',     NULL, 'v1.0', 'system', NOW());
