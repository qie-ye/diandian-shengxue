package com.fkw.reportengine.controller;

import com.fkw.common.ApiResponse;
import com.fkw.reportengine.audit.AgentExecutionStatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Agent 执行质量统计接口（TASK-P3 看板增强）。
 */
@RestController
@RequestMapping("/api/admin/stats")
@RequiredArgsConstructor
@Tag(name = "执行统计", description = "Agent 执行质量聚合（看板）")
public class AgentStatsController {

    private final AgentExecutionStatsService statsService;

    @Operation(summary = "Agent 执行统计", description = "近 N 小时：量/OK率/降级率/失败率/耗时/token")
    @GetMapping("/agent")
    public ApiResponse<List<AgentExecutionStatsService.AgentStat>> agentStats(
            @RequestParam(defaultValue = "24") int hours) {
        return ApiResponse.success(statsService.agentStats(hours));
    }

    @Operation(summary = "最近执行日志", description = "近 N 小时执行明细（异常行跳 /logs?object=execution:taskId），数据库分页 + 真实 total")
    @GetMapping("/executions")
    public ApiResponse<Map<String, Object>> executions(
            @RequestParam(defaultValue = "24") int hours,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        AgentExecutionStatsService.ExecutionLogPage p = statsService.recentExecutions(hours, page, size);
        return ApiResponse.success(Map.of("content", p.content(), "total", p.total()));
    }
}
