package com.fkw.reportengine.appscope.skill;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 省份招生规则服务 — 从 gk_aspiration_rule / zsgk_batch 表动态加载
 *
 * 数据来源: 数据库已有表，由运营/data-asset团队维护
 * 当前先实现广东，验证可行后扩展到全国
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProvinceRuleService {

    private final JdbcTemplate jdbcTemplate;

    /**
     * 获取指定省份的招生规则（注入 Agent sysPrompt）
     */
    public String buildProvinceRulePrompt(String province) {
        if (province == null) return "";

        StringBuilder sb = new StringBuilder();
        sb.append(buildAspirationRules(province));
        sb.append(buildScoreLines(province));
        sb.append(buildKeyUniversities(province));
        return sb.toString();
    }

    private String buildAspirationRules(String province) {
        List<Map<String, Object>> rules = queryAspirationRules(province);
        if (rules.isEmpty()) return "";

        StringBuilder sb = new StringBuilder();
        sb.append("\n## ").append(province).append("省招生规则\n");
        Map<String, Object> first = rules.get(0);
        sb.append("- 高考模式: ").append(first.get("gk_mode")).append("\n");
        sb.append("- 填报方式:\n");
        for (Map<String, Object> r : rules) {
            sb.append("  · ").append(r.get("batch"))
              .append(": ").append(r.get("aspiration_num")).append("个志愿, ")
              .append(r.get("aspiration_mode")).append(", 每志愿").append(r.get("major_num")).append("专业");
            if (isTrue(r.get("is_adjust"))) sb.append(", 可调剂");
            sb.append("\n");
        }
        return sb.toString();
    }

    private String buildScoreLines(String province) {
        List<Map<String, Object>> batches = queryBatches(province);
        if (batches.isEmpty()) return "";

        StringBuilder sb = new StringBuilder();
        sb.append("- 近年省控线:\n");
        var byYear = batches.stream()
                .collect(Collectors.groupingBy(b -> (Integer) b.get("enroll_year")));
        for (var entry : byYear.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            sb.append("  · ").append(entry.getKey()).append("年: ");
            entry.getValue().forEach(b ->
                sb.append(b.get("classification")).append("类")
                  .append(b.get("batch")).append(" ")
                  .append(b.get("entering_score")).append("分; "));
            sb.append("\n");
        }
        return sb.toString();
    }

    /**
     * 省内重点院校信息（985/211/双一流）
     */
    private String buildKeyUniversities(String province) {
        List<Map<String, Object>> colleges = queryKeyColleges(province);
        if (colleges.isEmpty()) return "";

        StringBuilder sb = new StringBuilder();
        sb.append("- 省内重点院校:\n");
        for (Map<String, Object> c : colleges) {
            sb.append("  · ").append(c.get("name"));
            String tags = buildCollegeTags(c);
            if (!tags.isEmpty()) sb.append(" (").append(tags).append(")");
            sb.append(", ").append(c.get("type_name"));
            sb.append("\n");
        }
        return sb.toString();
    }

    private String buildCollegeTags(Map<String, Object> c) {
        List<String> tags = new ArrayList<>();
        if ("1".equals(String.valueOf(c.get("f985")))) tags.add("985");
        if ("1".equals(String.valueOf(c.get("f211")))) tags.add("211");
        if ("38000".equals(String.valueOf(c.get("dual_class")))) tags.add("双一流");
        return String.join("/", tags);
    }

    private List<Map<String, Object>> queryKeyColleges(String province) {
        try {
            return jdbcTemplate.queryForList(
                    "SELECT name, f985, f211, dual_class, type_name FROM gk_college_info " +
                    "WHERE deleted=0 AND province_name=? AND (f985='1' OR f211='1' OR dual_class='38000') " +
                    "LIMIT 15", province);
        } catch (Exception e) {
            log.warn("[ProvinceRule] query colleges failed: {}", e.getMessage());
            return List.of();
        }
    }

    private List<Map<String, Object>> queryAspirationRules(String province) {
        try {
            return jdbcTemplate.queryForList(
                    "SELECT * FROM gk_aspiration_rule WHERE enroll_area = ? AND deleted = 0",
                    province);
        } catch (Exception e) {
            log.warn("[ProvinceRule] query rules failed: {}", e.getMessage());
            return List.of();
        }
    }

    private List<Map<String, Object>> queryBatches(String province) {
        try {
            return jdbcTemplate.queryForList(
                    "SELECT * FROM zsgk_batch WHERE enroll_area = ? ORDER BY enroll_year DESC, batch",
                    province);
        } catch (Exception e) {
            log.warn("[ProvinceRule] query batches failed: {}", e.getMessage());
            return List.of();
        }
    }

    private boolean isTrue(Object v) {
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.intValue() == 1;
        if (v instanceof String s) return "1".equals(s) || "true".equalsIgnoreCase(s);
        return false;
    }
}
