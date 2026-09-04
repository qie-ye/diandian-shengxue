package com.fkw.reportengine.controller;

import com.fkw.common.ApiException;
import com.fkw.common.ApiResponse;
import com.fkw.common.ErrorCode;
import com.fkw.reportengine.audit.AdminOperationLogService;
import com.fkw.reportengine.appscope.agent.ExpertPackageService;
import com.fkw.reportengine.service.AdminPermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 本地文件知识库 · 管理端接口 — /api/admin/expert/**（复用 AdminAuthFilter 鉴权）。
 *
 * <p>专家知识底座 V2（文件知识库）：知识以 {report.expert.base-dir}/AG-01~AG-05/*.md 本地文件维护。
 * 提供：
 * <ul>
 *   <li>{@code GET  /status}  各角色来源/文件数/文件清单/字符数/是否注入指引 + 根目录 + 注入开关；</li>
 *   <li>{@code POST /reload}  重读全部角色知识文件（无需重启）；</li>
 *   <li>{@code POST /upload}  上传 .md 知识文件到指定角色目录（multipart：role + file）并热加载；</li>
 *   <li>{@code POST /file}    在线编辑/新建 .md 知识文件（JSON：role + fileName + content）并热加载；</li>
 *   <li>{@code GET  /export/{role}}  下载角色知识合并版（.md，文件优先，内置模板兜底）；</li>
 *   <li>{@code GET|POST /config/inject-enabled}  知识库指引注入开关（A/B 对比）。</li>
 * </ul>
 *
 * <p>权限点：expert.save（reload / upload / file / 开关写操作，未配置规则默认 admin）。
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/expert")
@Tag(name = "知识库管理", description = "本地文件知识库·运维（AG-01~05）")
public class ExpertAdminController {

    private final ExpertPackageService expertPackageService;
    private final AdminPermissionService permissionService;
    private final AdminOperationLogService operationLogService;

    public ExpertAdminController(ExpertPackageService expertPackageService,
                                 AdminPermissionService permissionService,
                                 AdminOperationLogService operationLogService) {
        this.expertPackageService = expertPackageService;
        this.permissionService = permissionService;
        this.operationLogService = operationLogService;
    }

    @Operation(summary = "知识库状态", description = "5 个角色（AG-01~05）来源/文件数/文件清单/字符数/可注入性 + 根目录 + 注入开关")
    @GetMapping("/status")
    public ApiResponse<Map<String, Object>> status() {
        return ApiResponse.success(expertPackageService.status());
    }

    @Operation(summary = "热加载知识库", description = "重读全部角色知识文件（无需重启即生效）")
    @PostMapping("/reload")
    public ApiResponse<Map<String, Object>> reload() {
        permissionService.require("expert.save");
        expertPackageService.reloadAll();
        operationLogService.log("expert.save", "expert.reload", "all", "knowledge reloaded");
        return ApiResponse.success(expertPackageService.status());
    }

    @Operation(summary = "上传知识文件", description = "上传 .md 到指定角色目录（multipart：role + file）并热加载")
    @PostMapping("/upload")
    public ApiResponse<Map<String, Object>> upload(@RequestParam("role") String role,
                                                   @RequestParam("file") MultipartFile file) throws IOException {
        permissionService.require("expert.save");
        String savedName = expertPackageService.saveUploadedFile(role, file.getOriginalFilename(), file.getBytes());
        operationLogService.log("expert.save", "expert.upload", role, "file=" + savedName + ", bytes=" + file.getSize());
        return ApiResponse.success(Map.of("saved", savedName, "status", expertPackageService.status()));
    }

    @Operation(summary = "编辑/新建知识文件", description = "在线编辑/新建 .md 内容（覆盖写入）并热加载")
    @PostMapping("/file")
    public ApiResponse<Map<String, Object>> saveFile(@RequestBody SaveFileRequest req) {
        permissionService.require("expert.save");
        String savedName = expertPackageService.saveFile(req.getRole(), req.getFileName(), req.getContent());
        operationLogService.log("expert.save", "expert.file", req.getRole(), "file=" + savedName);
        return ApiResponse.success(Map.of("saved", savedName, "status", expertPackageService.status()));
    }

    @Operation(summary = "读取知识文件", description = "读取指定角色的 .md 文件内容（在线编辑预填）")
    @GetMapping("/file")
    public ApiResponse<Map<String, Object>> readFile(@RequestParam("role") String role,
                                                     @RequestParam("fileName") String fileName) {
        String content = expertPackageService.readFileContent(role, fileName);
        if (content == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "文件不存在或不是 .md: " + fileName);
        }
        return ApiResponse.success(Map.of("content", content));
    }

    @Operation(summary = "导出角色知识", description = "下载角色知识合并版（.md，文件优先，内置模板兜底）")
    @GetMapping("/export/{role}")
    public ResponseEntity<?> export(@PathVariable String role) {
        try {
            String content = expertPackageService.exportRole(role);
            if (content == null) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "角色知识为空（目录无文件且无内置模板）: " + role);
            }
            String fileName = "knowledge_" + role + ".md";
            String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType("text/markdown;charset=UTF-8"))
                    .header("Content-Disposition", "attachment; filename*=UTF-8''" + encoded)
                    .body(content.getBytes(StandardCharsets.UTF_8));
        } catch (ApiException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("code", e.getCode(), "message", e.getMessage()));
        }
    }

    // ============================================================
    //  知识库指引注入开关（A/B 对比：关 = 不注入角色指引，只走 DB 提示词）
    // ============================================================

    @Operation(summary = "查询知识库指引注入开关", description = "返回 {enabled}；Redis 缺失默认 true（开启）")
    @GetMapping("/config/inject-enabled")
    public ApiResponse<Map<String, Object>> getInjectEnabled() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("enabled", expertPackageService.isInjectEnabled());
        return ApiResponse.success(m);
    }

    @Operation(summary = "切换知识库指引注入开关", description = "关闭后新生成不再注入角色知识库指引（已缓存30s内可能仍注入），用于 A/B 对比")
    @PostMapping("/config/inject-enabled")
    public ApiResponse<Map<String, Object>> setInjectEnabled(@RequestBody InjectSwitchRequest req) {
        permissionService.require("expert.save");
        boolean enabled = expertPackageService.setInjectEnabled(req.isEnabled());
        operationLogService.log("expert.save", "expert.switch", "inject-enabled", "enabled=" + enabled);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("enabled", enabled);
        return ApiResponse.success(m);
    }

    // ============================================================
    //  DTO
    // ============================================================

    @Data
    public static class InjectSwitchRequest {
        private boolean enabled;
    }

    @Data
    public static class SaveFileRequest {
        private String role;
        private String fileName;
        private String content;
    }
}
