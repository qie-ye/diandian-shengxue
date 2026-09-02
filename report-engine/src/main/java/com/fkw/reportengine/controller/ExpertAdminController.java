package com.fkw.reportengine.controller;

import com.fkw.common.ApiResponse;
import com.fkw.reportengine.audit.AdminOperationLogService;
import com.fkw.reportengine.appscope.agent.ExpertPackageService;
import com.fkw.reportengine.service.AdminPermissionService;
import com.fkw.reportengine.service.ExpertPackageAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 知识库管理后台接口 — /api/admin/expert/**（复用 AdminAuthFilter 鉴权）。
 *
 * <p>专家知识底座（V1.1 步骤②）配套：管理 5 个角色专家包（AG-01~05）的
 * 列表 / 详情 / 三要素校验 / 保存（DB upsert + 版本递增 + 热重载）/ 重置为内置模板，
 * 以及「专家包注入开关」（A/B 对比：关闭则只走 DB 提示词、不注入专家包前缀）。
 *
 * <p>权限点：expert.save（写操作，未配置规则默认 admin）。
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/expert")
@Tag(name = "知识库管理", description = "专家知识底座·专家包(AG-01~05)管理")
public class ExpertAdminController {

    private final ExpertPackageAdminService expertAdminService;
    private final AdminPermissionService permissionService;
    private final AdminOperationLogService operationLogService;
    private final ExpertPackageService expertPackageService;

    public ExpertAdminController(ExpertPackageAdminService expertAdminService,
                                 AdminPermissionService permissionService,
                                 AdminOperationLogService operationLogService,
                                 ExpertPackageService expertPackageService) {
        this.expertAdminService = expertAdminService;
        this.permissionService = permissionService;
        this.operationLogService = operationLogService;
        this.expertPackageService = expertPackageService;
    }

    // ============================================================
    //  查询
    // ============================================================

    @Operation(summary = "专家包列表", description = "5 个角色（AG-01~05）概览：来源/版本/原则案例数/三要素缺口")
    @GetMapping("/list")
    public ApiResponse<List<Map<String, Object>>> list() {
        return ApiResponse.success(expertAdminService.list());
    }

    @Operation(summary = "专家包详情", description = "生效内容 + 内置模板 + 校验报告")
    @GetMapping("/{role}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable String role) {
        return ApiResponse.success(expertAdminService.detail(role));
    }

    @Operation(summary = "三要素校验", description = "不落库；前端保存前提示")
    @PostMapping("/validate")
    public ApiResponse<Map<String, Object>> validate(@RequestBody ValidateRequest req) {
        return ApiResponse.success(expertAdminService.validate(req.getRole(), req.getContent()));
    }

    // ============================================================
    //  专家包注入开关（A/B 对比：关=只走 DB 提示词，不注入专家包前缀）
    // ============================================================

    @Operation(summary = "查询专家包注入开关", description = "返回 {enabled}；Redis 缺失默认 true（开启）")
    @GetMapping("/config/inject-enabled")
    public ApiResponse<Map<String, Object>> getInjectEnabled() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("enabled", expertPackageService.isInjectEnabled());
        return ApiResponse.success(m);
    }

    @Operation(summary = "切换专家包注入开关", description = "关闭后新生成不再注入专家包前缀（已缓存30s内可能仍注入），用于 A/B 对比")
    @PostMapping("/config/inject-enabled")
    public ApiResponse<Map<String, Object>> setInjectEnabled(@RequestBody InjectSwitchRequest req) {
        permissionService.require("expert.save");
        boolean enabled = expertPackageService.setInjectEnabled(req.isEnabled());
        operationLogService.log("expert.save", "expert.switch", "inject-enabled", "enabled=" + enabled);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("enabled", enabled);
        return ApiResponse.success(m);
    }

    @Data
    public static class InjectSwitchRequest {
        private boolean enabled;
    }

    // ============================================================
    //  写操作（权限点 expert.save）
    // ============================================================

    @Operation(summary = "保存专家包", description = "DB upsert + 版本递增 + 热重载（无需重启即生效）")
    @PostMapping("/{role}")
    public ApiResponse<Map<String, Object>> save(@PathVariable String role, @RequestBody SaveRequest req) {
        permissionService.require("expert.save");
        var result = expertAdminService.save(role, req.getContent());
        operationLogService.log("expert.save", "expert.save", role,
                "version=" + result.get("version") + ", warnings="
                        + ((List<?>) result.getOrDefault("warnings", List.of())).size());
        return ApiResponse.success(result);
    }

    @Operation(summary = "重置为内置模板", description = "DB content 置 NULL，运行时回退内置模板")
    @PostMapping("/{role}/reset")
    public ApiResponse<Map<String, Object>> reset(@PathVariable String role) {
        permissionService.require("expert.save");
        var result = expertAdminService.reset(role);
        operationLogService.log("expert.save", "expert.reset", role, "version=" + result.get("version"));
        return ApiResponse.success(result);
    }

    // ============================================================
    //  DTO
    // ============================================================

    @Data
    public static class SaveRequest {
        private String content;
    }

    @Data
    public static class ValidateRequest {
        private String role;
        private String content;
    }
}
