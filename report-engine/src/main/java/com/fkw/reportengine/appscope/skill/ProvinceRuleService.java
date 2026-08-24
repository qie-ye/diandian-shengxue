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
        // 数据服务 strategy_guide.provincialNote 原文（含省份志愿数/专业数规则的官方说明）
        Object note = rule.get("note");

        if (batch == null && gkMode == null && aspirationNum == null
                && admissionMode == null && majorNum == null
                && (note == null || note.toString().isBlank())) return "";

        StringBuilder sb = new StringBuilder();
        sb.append("\n## ").append(province).append("省高考招生规则（填报配额硬约束，必须严格遵守）\n");
        if (gkMode != null) {
            sb.append("- 高考模式: ").append(gkMode).append("\n");
        }
        if (aspirationType != null) {
            sb.append("- 招生类型: ").append(aspirationType).append("\n");
        }
        if (batch != null) {
            sb.append("- 本批次: ").append(batch).append("\n");
        }
        if (admissionMode != null) {
            sb.append("- 投档方式: ").append(admissionMode).append("\n");
        }
        // 志愿填报配额：这是该省规定的"志愿数"和"每志愿专业数"上限，是分辨二者关系的唯一依据
        sb.append("- ⚠️ 志愿填报配额（本批次规则，必须按此分辨志愿与专业）:\n");
        if (aspirationNum != null) {
            sb.append("  · 该省本批次共允许填报 ").append(aspirationNum).append(" 个志愿（一个志愿=一个院校专业组/一所院校，不是专业）\n");
        }
        if (majorNum != null) {
            sb.append("  · 每个志愿最多可填报 ").append(majorNum).append(" 个专业（专业是志愿内部的子项，不能等同志愿）\n");
        }
        if (aspirationNum == null && majorNum == null) {
            if (note != null && !note.toString().isBlank()) {
                sb.append("  · 官方省份规则原文（数据服务 strategy_guide）：").append(note).append("\n");
                sb.append("  · 请依据上述原文判定该省志愿总数与每志愿可报专业数；原文未明示数量时按通用常识并以考生实际志愿表为准\n");
            } else {
                sb.append("  · 具体志愿/专业配额数据暂未收录，请按通用填报常识并以考生实际志愿表为准分析\n");
            }
        } else if (note != null && !note.toString().isBlank()) {
            sb.append("  · 官方省份规则原文（数据服务 strategy_guide）：").append(note).append("\n");
        }
        if (isTrue(isAdjust)) sb.append("- 是否可调剂: 是（考生可勾选服从专业调剂）\n");
        else if (isAdjust != null) sb.append("- 是否可调剂: 否/未规定\n");
        sb.append("\n【关键定义】在该省规则下：\"志愿\"指院校专业组或院校（数量上限见上），\"专业\"是志愿内选择的具体学科。");
        sb.append("统计志愿数量时一律按志愿（院校/院校专业组）计数，绝对禁止把专业数量当作志愿数量。");
        sb.append("分析志愿表是否合理、是否填满、梯度是否科学，均以本批次允许的志愿总数与每志愿专业数为基准。\n");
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
