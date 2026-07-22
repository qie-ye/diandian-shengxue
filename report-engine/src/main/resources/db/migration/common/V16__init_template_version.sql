-- V16: 模板版本历史快照表
CREATE TABLE IF NOT EXISTS t_template_version (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    template_id BIGINT NOT NULL,
    template_code VARCHAR(50) NOT NULL,
    template_name VARCHAR(200) NOT NULL,
    category VARCHAR(50) NOT NULL,
    html_content LONGTEXT NOT NULL,
    css_content TEXT,
    data_source_config JSON,
    version VARCHAR(50) NOT NULL,
    status INT NOT NULL DEFAULT 0,
    snapshot_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_tv_template (template_id),
    INDEX idx_tv_code_version (template_code, version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='模板版本历史快照';
