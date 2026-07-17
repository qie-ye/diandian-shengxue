package com.fkw.reportengine.variable;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 变量契约模型
 *
 * 描述模板中一个变量的完整契约：
 * - name: 变量名 (如 student.name, scores[0].examType)
 * - type: 推断类型 (String/Integer/List/Map/Object)
 * - source: 数据来源标记 (BUILTIN/SQL_LOCAL/REMOTE/AI/UNKNOWN)
 * - required: true=无默认值(required) / false=有!默认值(nullable)
 * - nullable: 是否有 !"" 或 !"-" 等兜底
 * - defaultValue: 默认值字符串 (如 "-", "0", "")
 * - description: 变量描述 (如 "学生姓名"、"总分")
 * - declaredIn: 声明位置 (如 "模板正文"、"<#list scores as s>"、"页头组件")
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VariableContract {

    /** 变量名 (如 student, student.name, scores) */
    private String name;

    /** 变量全路径 (如 student.name, scores[0].examType) */
    private String fullPath;

    /** 推断类型: String/Integer/Double/List/Map/Object/Boolean */
    private String type;

    /** 数据来源: BUILTIN/SQL_LOCAL/REMOTE/AI/LOOP_VAR/UNKNOWN */
    private String source;

    /** 是否必填 (无!默认值为true) */
    private boolean required;

    /** 是否可空 (有!默认值为true) */
    private boolean nullable;

    /** 默认值 (如 "-", "0", "") */
    private String defaultValue;

    /** 变量描述 */
    private String description;

    /** 声明位置: body/list/condition/macro */
    private String declaredIn;

    /** 所在行号 (近似) */
    private int lineNumber;

    /** 是否循环变量 (如 <#list scores as s> 中的 s) */
    private boolean loopVariable;

    /** 父变量名 (如 student.name 的父变量是 student) */
    private String parentVariable;

    /**
     * 获取用于校验的根变量名
     * student.name → student
     * scores[0].examType → scores
     */
    public String getRootVariable() {
        if (name == null) return null;
        int dotIdx = name.indexOf('.');
        int bracketIdx = name.indexOf('[');
        int endIdx = dotIdx > 0 ? dotIdx : (bracketIdx > 0 ? bracketIdx : name.length());
        return name.substring(0, endIdx);
    }

    /**
     * 获取属性路径 (不含根变量)
     * student.name → name
     * scores[0].examType → [0].examType
     */
    public String getPropertyPath() {
        if (name == null) return null;
        int dotIdx = name.indexOf('.');
        int bracketIdx = name.indexOf('[');
        int endIdx = dotIdx > 0 ? dotIdx : (bracketIdx > 0 ? bracketIdx : -1);
        if (endIdx < 0) return "";
        return name.substring(endIdx);
    }
}
