package com.fkw.reportengine.appscope.tools;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 院校查询工具 — Agent 可主动查 DB 获取院校信息和历史录取数据
 *
 * 解决"数据传过来院校名称但Agent不知道这所学校的情况"的问题。
 * Agent 调用这些工具补充院校信息后再做分析。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UniversityTools {

    private final JdbcTemplate jdbcTemplate;

    @Tool(name = "query_university_info", concurrencySafe = true, readOnly = true,
          description = "查询院校基本信息: 名称/层次(985/211/双一流)/类型/所在地。无数据返回{\"_empty\":true}")
    public Map<String, Object> queryUniversityInfo(
            @ToolParam(name = "universityName", description = "院校名称") String universityName) {
        try {
            List<Map<String, Object>> results = jdbcTemplate.queryForList(
                    "SELECT name, f985, f211, dual_class, type_name, province_name, city_name " +
                    "FROM gk_college_info WHERE deleted=0 AND name LIKE ? LIMIT 1",
                    "%" + universityName + "%");
            if (results.isEmpty()) return ResultCollector.emptyResult("院校信息");
            return results.get(0);
        } catch (Exception e) {
            log.warn("[Tool] query_university_info failed: name={}, error={}", universityName, e.getMessage());
            return ResultCollector.emptyResult("院校信息");
        }
    }

    @Tool(name = "query_university_batch", concurrencySafe = true, readOnly = true,
          description = "查询指定院校在指定省份的批次信息(本科/专科/提前批)。无数据返回空数组[]")
    public List<Map<String, Object>> queryUniversityBatch(
            @ToolParam(name = "universityName", description = "院校名称") String universityName,
            @ToolParam(name = "province", description = "省份") String province) {
        try {
            return jdbcTemplate.queryForList(
                    "SELECT DISTINCT local_batch_name, local_type_name, sg_name, year " +
                    "FROM gk_college_admission " +
                    "WHERE college_name LIKE ? AND local_province_name=? " +
                    "ORDER BY year DESC LIMIT 10",
                    "%" + universityName + "%", province);
        } catch (Exception e) {
            log.warn("[Tool] query_university_batch failed: {}", e.getMessage());
            return ResultCollector.emptyList("批次信息");
        }
    }

    @Tool(name = "query_province_universities", concurrencySafe = true, readOnly = true,
          description = "查询指定省份的重点院校列表(985/211/双一流)。无数据返回空数组[]")
    public List<Map<String, Object>> queryProvinceUniversities(
            @ToolParam(name = "province", description = "省份名称") String province) {
        try {
            return jdbcTemplate.queryForList(
                    "SELECT name, f985, f211, dual_class, type_name " +
                    "FROM gk_college_info WHERE deleted=0 AND province_name=? " +
                    "AND (f985='1' OR f211='1' OR dual_class='38000') LIMIT 20",
                    province);
        } catch (Exception e) {
            log.warn("[Tool] query_province_universities failed: {}", e.getMessage());
            return ResultCollector.emptyList("省内院校");
        }
    }

    @Tool(name = "query_score_rank", concurrencySafe = true, readOnly = true,
          description = "根据分数查省排名。基于一分一段表。无数据返回{\"_empty\":true}")
    public Map<String, Object> queryScoreRank(
            @ToolParam(name = "province", description = "省份") String province,
            @ToolParam(name = "score", description = "分数") int score,
            @ToolParam(name = "year", description = "年份") int year,
            @ToolParam(name = "classification", description = "科目分类: 物理/历史") String classification) {
        try {
            List<Map<String, Object>> results = jdbcTemplate.queryForList(
                    "SELECT score, min_rank, max_rank, same_score_num FROM zsgk_score_rank " +
                    "WHERE enroll_area=? AND score=? AND enroll_year=? AND classification=? AND deleted=0 LIMIT 1",
                    province, score, year, classification);
            if (results.isEmpty()) return ResultCollector.emptyResult("排名数据");
            return results.get(0);
        } catch (Exception e) {
            log.warn("[Tool] query_score_rank failed: {}", e.getMessage());
            return ResultCollector.emptyResult("排名数据");
        }
    }
}
