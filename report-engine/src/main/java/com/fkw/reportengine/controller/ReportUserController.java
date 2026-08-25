package com.fkw.reportengine.controller;

import com.fkw.common.ApiException;
import com.fkw.common.ApiResponse;
import com.fkw.common.HexUtils;
import com.fkw.reportengine.service.ReportGenerationService;
import com.fkw.reportengine.service.TemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 报告用户端接口
 *
 * 路径前缀: /api/report/* 和 /app-api/report/* (兼容无app-service直连模式)
 * 功能: 提交生成、查询状态、获取PDF、用户评分
 */
@Slf4j
@RestController
@RequestMapping({"/api/report", "/app-api/report"})
@RequiredArgsConstructor
@Tag(name = "报告生成", description = "用户端提交生成、查询状态、下载PDF")
public class ReportUserController {

    private final ReportGenerationService reportGenerationService;
    private final TemplateService templateService;

    /**
     * 提交报告生成任务
     * POST /api/report/generate
     * 
     * 幂等性: 同一templateCode+studentId+level 5秒内重复提交返回同一个taskId
     */
    @Operation(summary = "提交生成任务", description = "提交报告生成请求，5秒内幂等去重")
    @PostMapping("/generate")
    public ApiResponse<GenerateResult> generate(@Valid @RequestBody GenerateRequest request) {
        log.info("[ReportUserController] 提交生成请求: templateCode={}, studentId={}, level={}",
            request.getTemplateCode(), request.getStudentId(), request.getLevel());
        byte[] p = request.getProvince() != null ? request.getProvince().getBytes(StandardCharsets.UTF_8) : new byte[0];
        log.info("[ReportUserController] province诊断: value={}, hex={}",
            request.getProvince(), bytesToHex(p));
        
        String taskId = reportGenerationService.submitGenerate(request);
        return ApiResponse.success(new GenerateResult(taskId));
    }

    /**
     * 查询生成任务状态
     * GET /api/report/status/{taskId}
     */
    @Operation(summary = "查询任务状态", description = "根据taskId查询报告生成进度（进度时间平滑、visibleStatus按真实状态判定）")
    @GetMapping("/status/{taskId}")
    public ApiResponse<TaskStatus> queryStatus(@Parameter(description = "任务ID") @PathVariable String taskId) {
        return ApiResponse.success(reportGenerationService.queryStatus(taskId));
    }

    /**
     * 查询生成进度（精简版）
     * GET /api/report/task/{taskId}/progress
     */
    @Operation(summary = "查询生成进度", description = "返回任务状态+百分比+可见时刻，供前端轮询")
    @GetMapping("/task/{taskId}/progress")
    public ApiResponse<TaskProgress> getProgress(@Parameter(description = "任务ID") @PathVariable String taskId) {
        TaskStatus status = reportGenerationService.queryStatus(taskId);
        TaskProgress progress = new TaskProgress(
            status.getTaskId(), status.getStatus(), status.getProgressPercent());
        progress.setVisibleTime(status.getVisibleTimeDisplay() != null
            ? status.getVisibleTimeDisplay() : status.getVisibleTimeOriginal());
        progress.setVisibleStatus(status.getVisibleStatus());
        return ApiResponse.success(progress);
    }

    /**
     * 获取PDF下载URL
     * GET /api/report/pdf/{fileId}
     */
    @Operation(summary = "获取PDF下载URL", description = "获取报告的MinIO预签名下载链接(24h缓存)")
    @GetMapping("/pdf/{fileId}")
    public ApiResponse<String> getPdfUrl(@Parameter(description = "文件ID(objectKey)") @PathVariable String fileId) {
        String url = reportGenerationService.getPdfUrl(fileId);
        return ApiResponse.success(url);
    }

    /**
     * 获取 HTML 内容 (供小程序 web-view 加载)
     * GET /api/report/html/{taskId}
     */
    @GetMapping(value = "/html/{taskId}", produces = {MediaType.TEXT_HTML_VALUE, MediaType.APPLICATION_JSON_VALUE, "text/html;charset=UTF-8"})
    public ResponseEntity<String> getHtml(@PathVariable String taskId) {
        try {
            String html = reportGenerationService.getHtml(taskId);
            return ResponseEntity.ok()
                .contentType(MediaType.valueOf("text/html;charset=UTF-8"))
                .body(html);
        } catch (ApiException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"code\":" + e.getCode() + ",\"message\":\"" + e.getMessage() + "\"}");
        }
    }

    /**
     * 获取 PDF 文件字节 (供 app-service 代理下载给小程序)
     * GET /api/report/download/{taskId}
     */
    @GetMapping("/download/{taskId}")
    public ResponseEntity<?> downloadPdf(@PathVariable String taskId) {
        try {
            byte[] pdfBytes = reportGenerationService.getPdfBytes(taskId);
            return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header("Content-Disposition", "inline; filename=\"report-" + taskId + ".pdf\"")
                .body(pdfBytes);
        } catch (ApiException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("code", e.getCode(), "message", e.getMessage()));
        }
    }

    /**
     * 用户评分
     * POST /api/report/rating
     */
    @Operation(summary = "提交评分", description = "用户对报告进行1-5星评分")
    @PostMapping("/rating")
    public ApiResponse<Void> submitRating(@Valid @RequestBody RatingRequest request) {
        reportGenerationService.submitRating(request.getTaskId(), request.getRating());
        return ApiResponse.success();
    }

    /**
     * 查询定价
     * GET /api/report/pricing/{typeCode}
     */
    @Operation(summary = "查询定价", description = "根据报告类型查询定价和功能列表")
    @GetMapping("/pricing/{typeCode}")
    public ApiResponse<PricingInfo> getPricing(@Parameter(description = "报告类型代码") @PathVariable String typeCode) {
        return ApiResponse.success(reportGenerationService.getPricing(typeCode));
    }

    /**
     * 学生的历史报告列表
     * GET /api/report/list?studentId=&moduleCode=
     */
    @Operation(summary = "历史报告列表", description = "查询学生所有历史报告")
    @GetMapping("/list")
    public ApiResponse<List<ReportSummary>> listReports(
            @Parameter(description = "学生ID") @RequestParam Long studentId,
            @Parameter(description = "模块代码(可选)") @RequestParam(required = false) String moduleCode) {
        return ApiResponse.success(reportGenerationService.listReports(studentId, moduleCode));
    }

    /**
     * 按报告读取其生成时刻的志愿表快照
     * GET /api/report/{taskId}/aspirations
     *
     * <p>历史报告列表“查看对应志愿表”走此接口：不再读实时志愿，而是从该 report 生成时落库的
     * data_context_snapshot 中抽取 aspirations/majorHistory/recommendMajors 返回。
     */
    @Operation(summary = "报告对应志愿表快照", description = "读取指定报告生成时刻的志愿表（aspirations/majorHistory/recommendMajors）")
    @GetMapping("/{taskId}/aspirations")
    public ApiResponse<Map<String, Object>> getAspirations(@Parameter(description = "报告任务ID") @PathVariable String taskId) {
        return ApiResponse.success(reportGenerationService.getAspirations(taskId));
    }

    /**
     * 生成分享海报
     * GET /api/report/share-poster/{reportId}
     */
    @Operation(summary = "生成分享海报", description = "根据报告ID生成分享海报图")
    @GetMapping("/share-poster/{reportId}")
    public ApiResponse<String> sharePoster(@Parameter(description = "报告ID(taskId)") @PathVariable String reportId) {
        return ApiResponse.success(reportGenerationService.getSharePoster(reportId));
    }

    @Operation(summary = "批量生成", description = "批量提交多个学生的报告生成任务")
    @PostMapping("/generate-batch")
    public ApiResponse<List<BatchGenerateResult>> generateBatch(@Valid @RequestBody BatchGenerateRequest request) {
        List<BatchGenerateResult> results = new java.util.ArrayList<>();
        for (Long studentId : request.getStudentIds()) {
            GenerateRequest req = new GenerateRequest();
            req.setTemplateCode(request.getTemplateCode());
            req.setStudentId(studentId);
            req.setUserId(request.getUserId());
            req.setLevel(request.getLevel() != null ? request.getLevel() : 1);
            req.setProvince(request.getProvince());
            req.setSubjectType(request.getSubjectType());
            req.setBatch(request.getBatch());
            req.setSchoolName(request.getSchoolName());
            req.setSubjectCombination(request.getSubjectCombination());
            req.setGkInfoId(request.getGkInfoId());
            try {
                String taskId = reportGenerationService.submitGenerate(req);
                results.add(new BatchGenerateResult(studentId, taskId, null));
            } catch (Exception e) {
                log.warn("[ReportUserController] 批量生成失败: studentId={}, error={}",
                    studentId, e.getMessage());
                results.add(new BatchGenerateResult(studentId, null, e.getMessage()));
            }
        }
        return ApiResponse.success(results);
    }

    // ========== 请求/响应DTO ==========

    @Data
    public static class GenerateRequest {
        @NotNull
        private String templateCode;
        @NotNull
        private Long studentId;
        @NotNull
        private Long userId;
        /** BASIC=1, STANDARD=2, PROFESSIONAL=3, VIP=4 */
        @Min(1)
        private Integer level = 1;
        private String province;
        private String subjectType;
        /** 批次: 本科批/专科批/提前批 */
        private String batch;
        /** 考生信息ID，与 studentId(userId) 不同，数据服务必需 */
        private Long gkInfoId;
        /** 成绩权重测评结果主键（gk_score_weight_result.biz_id，如 609），供数据服务 score_weight_result 反查各科成绩/满分/段位 */
        private Long bizId;
        /** 高中学校名称 */
        private String schoolName;
        /** 选科组合，如"物理+化学+生物" */
        private String subjectCombination;
        /** 报告名称（生成时固化，前端生成时传入） */
        private String reportTitle;
        /** 学生档案快照（前端传入，含 highSchoolName/schoolCode/选科/排名/总分） */
        private Map<String, Object> student;
        /** 升学评估定位结果快照（前端传入，无定位可不传） */
        private Map<String, Object> sxpg;
        /** 成绩快照列表（前端传入，含 examName/totalScore/scores[]各科） */
        private List<Map<String, Object>> scores;
        /** 选科沙盘预测结果快照（前端传入，含 recommendedCombination/majorCoverage 等，无预测可不传） */
        private Map<String, Object> xkpt;
        /** 兴趣/职业/测评快照（前端传入，来自 gk_user_detail conditionData + 测一测表单，无可不传） */
        private Map<String, Object> interest;
        /** 多元升学预测结果快照（前端传入，含 recommendedPathway/matchDegree 等，无预测可不传） */
        private Map<String, Object> dysx;
        /** 多元升学个人画像快照（前端传入，来自 gk_user_detail conditionData，无可不传） */
        private Map<String, Object> profile;
        /** 学情诊断预测结果快照（前端传入，含 advantagedSubjects/beatPeerPercent/assessedAt 等，未做诊断可不传） */
        private Map<String, Object> xqzd;
    }

    @Data
    public static class GenerateResult {
        private String taskId;
        private String message = "报告生成任务已提交";

        public GenerateResult(String taskId) {
            this.taskId = taskId;
        }
    }

    @Data
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    public static class TaskStatus {
        private String taskId;
        /** PENDING/GENERATING/SUCCESS/SUCCESS_HTML_ONLY/FAILED */
        private String status;
        private String pdfUrl;
        private String errorMsg;
        private Integer progressPercent;
        private Integer rating;
        /** 提交时刻(epoch ms)，前端进度曲线起点 */
        private Long createTime;
        /** 参考可见时刻(epoch ms)，finalize 延迟只认它，永不延长；null=仪式感未开启(完即见) */
        private Long visibleTimeOriginal;
        /** 展示用可见时刻(epoch ms)，查询时可按需动态延长 */
        private Long visibleTimeDisplay;
        /** 可见性：SUCCESS/SUCCESS_HTML_ONLY='yes'，其余'no'（FAILED 也是 'no'，失败态以 status==FAILED 为权威标注） */
        private String visibleStatus;
        /** 运营审核：null=未启用；PENDING=待审核；APPROVED=运营放行；AUTO_RELEASED=超时自动放行 */
        private String reviewStatus;
        /** 运营审核截止时刻(epoch ms)，超时未放行则自动展示 */
        private Long reviewUntil;
        /** 审核等待秒数（submit 时刻捕获，finalize 计算截止用） */
        private Long reviewSeconds;
        /** 开发预览: 生成的HTML源码 */
        private String htmlPreview;
    }

    @Data
    public static class TaskProgress {
        private String taskId;
        private String status;
        private Integer percent;
        /** 展示用可见时刻(epoch ms) */
        private Long visibleTime;
        /** 可见性：SUCCESS='yes'，其余'no' */
        private String visibleStatus;

        public TaskProgress(String taskId, String status, Integer percent) {
            this.taskId = taskId;
            this.status = status;
            this.percent = percent != null ? percent : 0;
        }
    }

    @Data
    public static class RatingRequest {
        @NotNull
        private String taskId;
        @Min(1)
        private Integer rating;
    }

    @Data
    public static class PricingInfo {
        private String typeCode;
        private String typeName;
        private int energyCost;
        private String aiPercentage;
        private List<String> features;
    }

    @Data
    public static class ReportSummary {
        private String taskId;
        private String templateCode;
        private String status;
        private String pdfUrl;
        /** 创建时间(epoch ms)，前端进度曲线起点 */
        private Long createTime;
        /** 参考可见时刻(epoch ms)，submit 时固化，避免运营改配置后篡改历史卡片 */
        private Long visibleTime;
        /** 可见性：SUCCESS/SUCCESS_HTML_ONLY='yes'，其余'no'（FAILED 也是 'no'，失败态以 status==FAILED 为权威标注） */
        private String visibleStatus;
        private String createdAt;
        /** 报告名称（生成时固化，持久化在 t_report_generation_log.report_title） */
        private String reportTitle;
        /** 运营审核状态：null=未启用；PENDING=待审核；APPROVED=放行；AUTO_RELEASED=超时自动放行 */
        private String reviewStatus;
    }

    @Data
    public static class BatchGenerateRequest {
        @NotNull
        private String templateCode;
        @NotNull
        @Size(min = 1, max = 100)
        private List<Long> studentIds;
        @NotNull
        private Long userId;
        @Min(1)
        private Integer level = 1;
        private String province;
        private String subjectType;
        private String batch;
        private String schoolName;
        private String subjectCombination;
        private Long gkInfoId;
    }

    @Data
    @AllArgsConstructor
    public static class BatchGenerateResult {
        private Long studentId;
        private String taskId;
        private String error;
    }

    private static String bytesToHex(byte[] bytes) {
        return HexUtils.bytesToHex(bytes);
    }
}
