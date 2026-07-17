-- V1: 初始化报告模板表
CREATE TABLE IF NOT EXISTS t_report_template (
    id                  BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    template_code       VARCHAR(50) NOT NULL UNIQUE COMMENT '模板代码，如shengxue_A1',
    template_name       VARCHAR(200) NOT NULL COMMENT '模板中文名',
    category            VARCHAR(50) NOT NULL COMMENT '分类: VOLUNTEER/EVALUATION/DIAGNOSIS/SUBJECT/MULTI',
    html_content        LONGTEXT NOT NULL COMMENT 'FreeMarker HTML模板源码',
    css_content         TEXT COMMENT '独立CSS样式',
    variables_contract  JSON COMMENT '变量契约(Schema)',
    preview_data        JSON COMMENT '预览用的模拟数据',
    data_source_config  JSON COMMENT '数据源配置: SQL/REMOTE/BUILTIN',
    ai_schema           JSON COMMENT 'AI输出JSON Schema',
    fact_check_config   JSON COMMENT '事实校验配置',
    fallback_config     JSON COMMENT '降级兜底文案',
    correction_model    VARCHAR(50) DEFAULT 'qwen-turbo' COMMENT '修正模型',
    version             VARCHAR(20) NOT NULL COMMENT '版本号',
    status              TINYINT DEFAULT 0 COMMENT '0草稿/1灰度/2已发布/3已下线/4已归档',
    version_gray_percent INT DEFAULT 0 COMMENT '模板版本灰度比例(0-100)',
    agent_gray_percent  INT DEFAULT 0 COMMENT 'Agent模式灰度比例(0-100)',
    theme_id            BIGINT COMMENT '关联t_report_theme',
    published_versions  JSON COMMENT '历史发布记录',
    created_by          BIGINT COMMENT '创建人',
    created_at          DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_by          BIGINT COMMENT '更新人',
    updated_at          DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    published_at        DATETIME COMMENT '最近发布时间',
    INDEX idx_category_status (category, status),
    INDEX idx_code (template_code),
    INDEX idx_version (version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报告模板表';

-- V1: 初始化模板章节表
CREATE TABLE IF NOT EXISTS t_template_section (
    id                  BIGINT PRIMARY KEY AUTO_INCREMENT,
    template_id         BIGINT NOT NULL COMMENT '关联t_report_template.id',
    section_code        VARCHAR(50) NOT NULL COMMENT '节代码，如overview',
    section_name        VARCHAR(100) NOT NULL COMMENT '节名称，如综述',
    type_code           VARCHAR(50) NOT NULL COMMENT '关联t_section_type.type_code',
    min_level           INT DEFAULT 1 COMMENT '最低可见等级: 1基础/2标准/3专业/4VIP',
    render_order        INT DEFAULT 0 COMMENT '渲染顺序',
    ai_generated        TINYINT DEFAULT 0 COMMENT '是否AI生成内容: 0否/1是',
    ai_weight           DECIMAL(3,2) DEFAULT 0.00 COMMENT 'AI内容权重',
    custom_config       JSON COMMENT '运营可微调参数',
    created_at          DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at          DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_template (template_id),
    INDEX idx_type (type_code),
    UNIQUE KEY uk_template_section (template_id, section_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='模板章节表';

-- V1: 初始化Section类型预定义库
CREATE TABLE IF NOT EXISTS t_section_type (
    type_code           VARCHAR(50) PRIMARY KEY COMMENT '类型代码: ai_advice/ai_analysis/data_table/static_header等',
    type_name           VARCHAR(100) NOT NULL COMMENT '中文名',
    category            VARCHAR(20) NOT NULL COMMENT '类别: AI/DATA/STATIC',
    default_prompt      TEXT COMMENT '默认System Prompt',
    output_schema       JSON COMMENT 'AI输出JSON Schema',
    validation_rules    JSON COMMENT '默认校验规则',
    fallback_text       TEXT COMMENT '兜底文案',
    model_config        JSON COMMENT '{model, temperature, max_tokens}',
    default_html        TEXT COMMENT '默认HTML片段',
    required_variables  JSON COMMENT '必需变量列表',
    created_at          DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at          DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Section类型预定义库';
