-- V3: 初始化主题皮肤表 + 5套主题种子数据
CREATE TABLE IF NOT EXISTS t_report_theme (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    theme_name      VARCHAR(100) NOT NULL COMMENT '主题名称',
    theme_code      VARCHAR(50) NOT NULL UNIQUE COMMENT '主题编码',
    css_variables   JSON NOT NULL COMMENT 'CSS变量键值对',
    css_overrides   TEXT COMMENT '额外CSS覆盖',
    preview_image   VARCHAR(500) COMMENT '预览图URL',
    is_active       TINYINT DEFAULT 1 COMMENT '0禁用/1启用',
    created_at      DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报告主题皮肤表';

-- 5套主题种子数据
INSERT IGNORE INTO t_report_theme (theme_name, theme_code, css_variables, is_active) VALUES
('清新蓝', 'fresh_blue', '{"primary":"#2563eb","primaryLight":"#3b82f6","accent":"#10b981","background":"#f8fafc","textPrimary":"#1e293b","surface":"#ffffff","border":"#e2e8f0"}', 1),
('深海蓝', 'deep_navy', '{"primary":"#1a1a2e","primaryLight":"#334155","accent":"#c9a96e","background":"#f0f2f5","textPrimary":"#1e293b","surface":"#ffffff","border":"#d1d5db"}', 1),
('金色尊享', 'golden_luxury', '{"primary":"#1a1a2e","accent":"#c9a96e","secondary":"#e8d5a3","background":"#faf5f0","textPrimary":"#2c1810","surface":"#ffffff","border":"#e8d5a3"}', 1),
('学术暖', 'warm_academic', '{"primary":"#6b3a5b","primaryLight":"#8b5e7a","accent":"#e76f51","background":"#fef8f5","textPrimary":"#3d2c2a","surface":"#ffffff","border":"#f0e0d8"}', 1),
('极简白', 'minimal_white', '{"primary":"#1a1a2e","accent":"#64748b","background":"#ffffff","surface":"#f8fafc","textPrimary":"#0f172a","border":"#e2e8f0"}', 1);
