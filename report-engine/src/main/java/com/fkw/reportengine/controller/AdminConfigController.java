package com.fkw.reportengine.controller;

import com.fkw.common.ApiResponse;
import com.fkw.reportengine.config.GenTimeConfig;
import com.fkw.reportengine.config.GenerationTimeConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

/**
 * 运营配置管理接口
 *
 * <p>路径前缀 /api/admin/config（已被现有 AdminAuthFilter 鉴权保护，无需自建鉴权）。
 * <p>生成时间仪式感：GET 查当前生效配置；PUT 更新（写 Redis + 审计落库，即时生效）；
 * DELETE 重置为 yml 默认。
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/config")
@RequiredArgsConstructor
@Tag(name = "运营配置", description = "报告生成仪式感参数动态配置")
public class AdminConfigController {

    private final GenerationTimeConfigService generationTimeConfigService;
    private final com.fkw.reportengine.service.AdminPermissionService permissionService;
    private final com.fkw.reportengine.audit.AdminOperationLogService operationLogService;

    @Operation(summary = "查询生成时间配置", description = "返回当前生效配置（Redis 优先，缺失返回 yml 默认）")
    @GetMapping("/generation-time")
    public ApiResponse<GenTimeConfig> get() {
        return ApiResponse.success(generationTimeConfigService.getConfig());
    }

    @Operation(summary = "更新生成时间配置", description = "写 Redis 即时生效，并写审计日志（复用 t_template_change_log）")
    @PutMapping("/generation-time")
    public ApiResponse<GenTimeConfig> update(@Valid @RequestBody GenTimeConfig config) {
        permissionService.require("config.gentime");
        var result = generationTimeConfigService.updateConfig(config);
        operationLogService.log("config.gentime", "config.gentime.update", "generation-time",
                "defaultMinutes=" + config.getDefaultMinutes());
        return ApiResponse.success(result);
    }

    @Operation(summary = "重置生成时间配置", description = "删除 Redis 覆盖项，恢复 yml 默认")
    @DeleteMapping("/generation-time")
    public ApiResponse<GenTimeConfig> reset() {
        permissionService.require("config.gentime");
        var result = generationTimeConfigService.resetConfig();
        operationLogService.log("config.gentime", "config.gentime.reset", "generation-time", null);
        return ApiResponse.success(result);
    }
}
