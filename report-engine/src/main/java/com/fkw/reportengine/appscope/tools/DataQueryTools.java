package com.fkw.reportengine.appscope.tools;

import com.fkw.reportengine.client.DataAssetClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 数据查询工具集 — AgentScope @Tool 注册到 Toolkit
 *
 * 设计说明:
 * - @Tool 方法返回同步值（AgentScope Toolkit 反射调用，内部管理线程调度）
 * - .block() 在 AgentScope 的 tool executor 线程中执行，不阻塞 Netty 主线程
 * - shortcut: AgentScope 2.0.0 GA 的 Toolkit.registerTool 不支持 Mono 返回值,
 *            升级方案: AgentScope 支持异步Tool返回值后改为 Mono 返回
 *
 * 空数据规范 (AGENTS.md A1):
 * - Map返回: ResultCollector.emptyResult(type) → {"_empty": true, "note": "..."}
 * - List返回: ResultCollector.emptyList(type) → []
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataQueryTools {

    private final DataAssetClient dataAssetClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Tool(name = "query_student_profile", concurrencySafe = true, readOnly = true,
          description = "查询考生基本信息: 姓名/学校/省份/选科/总分/排名。上下文已有数据时不要调用，直接使用。")
    public Map<String, Object> queryStudentProfile(
            @ToolParam(name = "studentId", description = "学生ID") Long studentId) {
        return failFastOrEmpty("学生信息");
    }

    @Tool(name = "query_score_history", concurrencySafe = true, readOnly = true,
          description = "查询考生历次考试成绩记录。上下文已有数据时不要调用。")
    public List<Map<String, Object>> queryScoreHistory(
            @ToolParam(name = "studentId", description = "学生ID") Long studentId,
            @ToolParam(name = "limit", description = "最近几次考试, 默认5") int limit) {
        return ResultCollector.emptyList("成绩记录（上下文已有，勿重复查询）");
    }

    @Tool(name = "query_aspiration_list", concurrencySafe = true, readOnly = true,
          description = "查询考生志愿表。上下文已有数据时不要调用。")
    public List<Map<String, Object>> queryAspirationList(
            @ToolParam(name = "studentId", description = "学生ID") Long studentId) {
        return ResultCollector.emptyList("志愿表（上下文已有，勿重复查询）");
    }

    @Tool(name = "query_admission_data", concurrencySafe = true, readOnly = true,
          description = "查询高校录取数据(院校/专业/批次/分数/位次)。仅当上下文缺少院校详情时调用。")
    public Map<String, Object> queryAdmissionData(
            @ToolParam(name = "universityName", description = "院校名称") String universityName,
            @ToolParam(name = "province", description = "省份代码, 如HN") String province,
            @ToolParam(name = "year", description = "年份") int year) {
        return failFastOrEmpty("录取数据");
    }

    @Tool(name = "query_chong_wen_bao", concurrencySafe = true, readOnly = true,
          description = "冲稳保推荐。上下文已有推荐列表时不要调用。")
    public List<Map<String, Object>> queryChongWenBao(
            @ToolParam(name = "rank", description = "考生省排名") int rank,
            @ToolParam(name = "province", description = "省份代码") String province,
            @ToolParam(name = "subjectType", description = "科目类型: 物理/历史") String subjectType,
            @ToolParam(name = "limit", description = "每档推荐数量, 默认5") int limit) {
        return ResultCollector.emptyList("推荐院校（上下文已有，勿重复查询）");
    }

    private Map<String, Object> failFastOrEmpty(String dataType) {
        return ResultCollector.emptyResult(dataType + "（data-asset未接入，请使用上下文数据）");
    }
}
