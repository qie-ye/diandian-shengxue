-- V5: 初始化报告等级价格表（全局定价）
CREATE TABLE IF NOT EXISTS t_report_level_price (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    level_code      VARCHAR(20) NOT NULL COMMENT '等级代码: BASIC/STANDARD/PROFESSIONAL/VIP',
    level_name      VARCHAR(50) NOT NULL COMMENT '等级中文名',
    energy_cost     INT NOT NULL COMMENT '能量豆消耗',
    ai_percentage   DECIMAL(3,2) DEFAULT 0.00 COMMENT 'AI内容占比',
    features        JSON COMMENT '等级特性描述',
    created_at      DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_level (level_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报告等级价格表';

-- 插入默认价格
INSERT IGNORE INTO t_report_level_price (level_code, level_name, energy_cost, ai_percentage, features) VALUES
('BASIC', '基础版', 10, 0.00, '["数据表格","页头页脚","无AI"]'),
('STANDARD', '标准版', 30, 0.25, '["数据表格","AI数据分析","页头页脚"]'),
('PROFESSIONAL', '专业版', 60, 0.35, '["数据表格","AI数据分析","AI升学建议","页头页脚"]'),
('VIP', 'VIP版', 100, 0.45, '["全部功能","AI政策解读","优先生成"]');
