package com.fkw.reportengine.appscope.skill;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 省份招生规则服务 — 从 dataContext 读取数据服务返回的省份规则
 *
 * <p>省份规则数据由 data-asset 数据服务通过 execute-query(dataView=score_rank) 返回，
 * 经模板数据源配置写入 dataContext.student，字段结构见接口文档 4.0 §4.6：
 * <pre>
 *   student.provinceRule:         {batch, gkMode, aspirationType, aspirationNum, admissionMode, majorNum, isAdjust}
 *   student.provinceControlLines: [{year, typeName, batchName, score, rank}]
 *   student.topColleges:          [{name, level, typeName}]
 * </pre>
 * 不再直接调用数据服务 HTTP 接口。
 */
@Slf4j
@Service
public class ProvinceRuleService {

    /**
     * 从 dataContext 中读取省份规则并构建 Agent sysPrompt 片段。
     *
     * @param dataContext 数据上下文（含 student.provinceRule 等省份规则）
     * @return 省份规则 Prompt 片段，数据缺失时返回空串
     */
    public String buildProvinceRulePrompt(Map<String, Object> dataContext) {
        if (dataContext == null || dataContext.isEmpty()) return "";

        Object studentObj = dataContext.get("student");
        if (!(studentObj instanceof Map<?, ?> student) || student.isEmpty()) {
            log.warn("[ProvinceRule] dataContext.student 缺失，无法构建省份规则");
            return "";
        }

        String province = String.valueOf(dataContext.getOrDefault("province", ""));
        if (province.isBlank()) {
            Object p = student.get("province");
            if (p != null) province = p.toString();
        }
        if (province.isBlank()) return "";

        try {
            StringBuilder sb = new StringBuilder();
            sb.append(buildAspirationRules(province, student));
            sb.append(buildScoreLines(student));
            sb.append(buildKeyUniversities(student));
            return sb.toString();
        } catch (Exception e) {
            log.warn("[ProvinceRule] 构建省份规则Prompt失败: province={}, error={}", province, e.getMessage());
            return "";
        }
    }

    /**
     * 填报规则（score_rank.provinceRule）
     */
    private String buildAspirationRules(String province, Map<?, ?> student) {
        Object ruleObj = student.get("provinceRule");
        if (!(ruleObj instanceof Map<?, ?> rule)) return "";

        Object batch = rule.get("batch");
        Object gkMode = rule.get("gkMode");
        Object aspirationType = rule.get("aspirationType");
        Object aspirationNum = rule.get("aspirationNum");
        Object admissionMode = rule.get("admissionMode");
        Object majorNum = rule.get("majorNum");
        Object isAdjust = rule.get("isAdjust");

        if (batch == null && gkMode == null && aspirationNum == null
                && admissionMode == null && majorNum == null) return "";

        StringBuilder sb = new StringBuilder();
        sb.append("\n## ").append(province).append("省招生规则\n");
        if (gkMode != null) {
            sb.append("- 高考模式: ").append(gkMode).append("\n");
        }
        if (aspirationType != null) {
            sb.append("- 招生类型: ").append(aspirationType).append("\n");
        }
        sb.append("- 填报方式: ");
        if (batch != null) sb.append(batch).append(", ");
        if (aspirationNum != null) sb.append(aspirationNum).append("个志愿");
        if (admissionMode != null) sb.append(", ").append(admissionMode);
        if (majorNum != null) sb.append(", 每志愿").append(majorNum).append("专业");
        if (isTrue(isAdjust)) sb.append(", 可调剂");
        sb.append("\n");
        return sb.toString();
    }

    /**
     * 近年省控线（score_rank.provinceControlLines）
     */
    private String buildScoreLines(Map<?, ?> student) {
        Object linesObj = student.get("provinceControlLines");
        if (!(linesObj instanceof List<?> lines) || lines.isEmpty()) return "";

        StringBuilder sb = new StringBuilder();
        sb.append("- 近年省控线:\n");
        for (Object item : lines) {
            if (!(item instanceof Map<?, ?> line)) continue;
            Object year = line.get("year");
            Object typeName = line.get("typeName");
            Object batchName = line.get("batchName");
            Object score = line.get("score");
            Object rank = line.get("rank");
            if (year == null && score == null) continue;

            sb.append("  · ");
            if (year != null) sb.append(year).append("年: ");
            if (typeName != null) sb.append(typeName).append("类");
            if (batchName != null) sb.append(batchName).append(" ");
            if (score != null) sb.append(score).append("分");
            if (rank != null) sb.append(", 位次").append(rank);
            sb.append("\n");
        }
        return sb.toString();
    }

    /**
     * 省内重点院校（score_rank.topColleges）
     */
    private String buildKeyUniversities(Map<?, ?> student) {
        Object collegesObj = student.get("topColleges");
        if (!(collegesObj instanceof List<?> colleges) || colleges.isEmpty()) return "";

        StringBuilder sb = new StringBuilder();
        sb.append("- 省内重点院校:\n");
        for (Object item : colleges) {
            if (!(item instanceof Map<?, ?> u)) continue;
            Object name = u.get("name");
            if (name == null) continue;
            sb.append("  · ").append(name);
            Object level = u.get("level");
            if (level != null && !level.toString().isEmpty()) {
                sb.append(" (").append(level).append(")");
            }
            Object typeName = u.get("typeName");
            if (typeName != null && !typeName.toString().isEmpty()) {
                sb.append(", ").append(typeName);
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    private boolean isTrue(Object v) {
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.intValue() == 1;
        if (v instanceof String s) return "1".equals(s) || "true".equalsIgnoreCase(s);
        return false;
    }
}
