package com.fkw.reportengine.render;

import lombok.Getter;

/**
 * 报告付费级别枚举
 *
 * 四级体系（文档§5.4）:
 *   BASIC(1)        → data_table + static_header/footer (AI=0%)
 *   STANDARD(2)     → + ai_analysis (AI~25%)
 *   PROFESSIONAL(3) → + ai_advice (AI~35%)
 *   VIP(4)          → 全部 + ai_policy (AI~45%)
 */
@Getter
public enum ReportLevel {

    BASIC(1, "基础版", "数据表格+页头页脚", 0),
    STANDARD(2, "标准版", "+AI数据分析", 800),
    PROFESSIONAL(3, "专业版", "+AI升学建议", 1600),
    VIP(4, "VIP版", "全部AI功能+政策解读", 3200);

    private final int level;
    private final String name;
    private final String description;
    /** AI内容最大字数 */
    private final int aiMaxChars;

    ReportLevel(int level, String name, String description, int aiMaxChars) {
        this.level = level;
        this.name = name;
        this.description = description;
        this.aiMaxChars = aiMaxChars;
    }

    public static ReportLevel fromLevel(int level) {
        for (ReportLevel l : values()) {
            if (l.level == level) return l;
        }
        return BASIC;
    }

    public static ReportLevel fromName(String name) {
        for (ReportLevel l : values()) {
            if (l.name().equalsIgnoreCase(name)) return l;
        }
        return BASIC;
    }
}
