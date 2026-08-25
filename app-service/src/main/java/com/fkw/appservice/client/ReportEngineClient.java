package com.fkw.appservice.client;

import com.fkw.common.ApiResponse;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class ReportEngineClient {

    private static final Duration READ_TIMEOUT = Duration.ofSeconds(30);

    private static final MediaType JSON_UTF8 = new MediaType(MediaType.APPLICATION_JSON, StandardCharsets.UTF_8);

    private final WebClient webClient;

    public ReportEngineClient(WebClient.Builder builder,
            @Value("${fkw.services.report-engine.url:http://localhost:8082}") String baseUrl,
            @Value("${fkw.internal.token:your-internal-token}") String internalToken) {
        // 增大内存缓冲上限：默认 256KB 无法承载 PDF 报告（>256KB 会抛 Exceeded limit on max bytes to buffer）
        builder.codecs(configurer -> configurer.defaultCodecs().maxInMemorySize(64 * 1024 * 1024));
        this.webClient = builder
                .baseUrl(baseUrl)
                .filter((request, next) -> {
                    String traceId = MDC.get("traceId");
                    if (traceId != null) {
                        request = ClientRequest.from(request)
                            .header("X-Trace-Id", traceId).build();
                    }
                    request = ClientRequest.from(request)
                        .header("X-Internal-Token", internalToken).build();
                    return next.exchange(request);
                })
                .build();
    }

    public Mono<ApiResponse<Map>> submitGenerate(GenerateRequest req) {
        return webClient.post()
                .uri("/api/report/generate")
                .contentType(JSON_UTF8)
                .bodyValue(new java.util.HashMap<String, Object>() {{
                        put("templateCode", req.getTemplateCode());
                        put("studentId", req.getStudentId());
                        put("userId", req.getUserId());
                        put("gkInfoId", req.getGkInfoId());
                        put("level", req.getLevel() != null ? req.getLevel() : 1);
                        put("province", req.getProvince());
                        put("subjectType", req.getSubjectType());
                        put("batch", req.getBatch());
                        put("schoolName", req.getSchoolName());
                        put("subjectCombination", req.getSubjectCombination());
                        put("reportTitle", req.getReportTitle());
                        put("student", req.getStudent());
                        put("sxpg", req.getSxpg());
                        put("scores", req.getScores());
                        put("xkpt", req.getXkpt());
                        put("interest", req.getInterest());
                        put("dysx", req.getDysx());
                        put("profile", req.getProfile());
                        put("xqzd", req.getXqzd());
                    }})
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ApiResponse<Map>>() {})
                .timeout(READ_TIMEOUT)
                .doOnError(e -> log.error("[ReportEngine] 提交失败: code={}, error={}",
                        req.getTemplateCode(), e.getMessage()));
    }

    public Mono<ApiResponse<Map>> queryStatus(String taskId) {
        return webClient.get()
                .uri("/api/report/status/{taskId}", taskId)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ApiResponse<Map>>() {})
                .timeout(READ_TIMEOUT)
                .doOnError(e -> log.error("[ReportEngine] 状态查询失败: taskId={}, error={}",
                        taskId, e.getMessage()));
    }

    public Mono<ApiResponse<Map>> queryProgress(String taskId) {
        return webClient.get()
                .uri("/api/report/task/{taskId}/progress", taskId)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ApiResponse<Map>>() {})
                .timeout(READ_TIMEOUT)
                .doOnError(e -> log.error("[ReportEngine] 进度查询失败: taskId={}", taskId, e.getMessage()));
    }

    public Mono<ApiResponse<String>> getPdfUrl(String fileId) {
        return webClient.get()
                .uri("/api/report/pdf/{fileId}", fileId)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ApiResponse<String>>() {})
                .timeout(READ_TIMEOUT)
                .doOnError(e -> log.error("[ReportEngine] PDF下载失败: fileId={}, error={}",
                        fileId, e.getMessage()));
    }

    /** 获取 HTML 页面 (供小程序 web-view 加载) */
    public Mono<String> getHtml(String taskId) {
        return webClient.get()
            .uri("/api/report/html/{taskId}", taskId)
            .retrieve()
            .bodyToMono(String.class)
            .timeout(READ_TIMEOUT)
            .doOnError(e -> log.error("[ReportEngine] HTML获取失败: taskId={}, error={}", taskId, e.getMessage()));
    }

    /** 下载 PDF 字节流 (代理给小程序) */
    public Mono<byte[]> downloadPdf(String taskId) {
        return webClient.get()
            .uri("/api/report/download/{taskId}", taskId)
            .exchangeToMono(response -> {
                if (response.statusCode().is2xxSuccessful()) {
                    return response.bodyToMono(byte[].class);
                } else {
                    return response.bodyToMono(String.class)
                        .flatMap(body -> Mono.error(new RuntimeException(
                            "PDF download failed: " + body)));
                }
            })
            .timeout(Duration.ofSeconds(30))
            .doOnError(e -> log.error("[ReportEngine] PDF下载失败: taskId={}, error={}",
                taskId, e.getMessage()));
    }

    public Mono<ApiResponse<Void>> submitRating(String taskId, int rating) {
        return webClient.post()
                .uri("/api/report/rating")
                .bodyValue(Map.of("taskId", taskId, "rating", rating))
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ApiResponse<Void>>() {})
                .timeout(READ_TIMEOUT)
                .doOnError(e -> log.error("[ReportEngine] 评分提交失败: taskId={}", taskId, e.getMessage()));
    }

    public Mono<ApiResponse<Map>> getPricing(String typeCode) {
        return webClient.get()
                .uri("/api/report/pricing/{typeCode}", typeCode)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ApiResponse<Map>>() {})
                .timeout(READ_TIMEOUT)
                .doOnError(e -> log.error("[ReportEngine] 定价查询失败: typeCode={}", typeCode, e.getMessage()));
    }

    public Mono<ApiResponse<List>> listReports(Long studentId, String moduleCode) {
        return webClient.get()
                .uri(uriBuilder -> {
                    var b = uriBuilder.path("/api/report/list")
                        .queryParam("studentId", studentId);
                    if (moduleCode != null) b.queryParam("moduleCode", moduleCode);
                    return b.build();
                })
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ApiResponse<List>>() {})
                .timeout(READ_TIMEOUT)
                .doOnError(e -> log.error("[ReportEngine] 报告列表查询失败: studentId={}", studentId, e.getMessage()));
    }

    /** 读取指定报告生成时刻的志愿表快照 */
    public Mono<ApiResponse<Map>> getAspirations(String taskId) {
        return webClient.get()
                .uri("/api/report/{taskId}/aspirations", taskId)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ApiResponse<Map>>() {})
                .timeout(READ_TIMEOUT)
                .doOnError(e -> log.error("[ReportEngine] 志愿表快照查询失败: taskId={}", taskId, e.getMessage()));
    }

    public Mono<ApiResponse<List>> generateBatch(BatchGenerateRequest req) {
        return webClient.post()
                .uri("/api/report/generate-batch")
                .contentType(JSON_UTF8)
                .bodyValue(new java.util.HashMap<String, Object>() {{
                        put("templateCode", req.getTemplateCode());
                        put("studentIds", req.getStudentIds());
                        put("userId", req.getUserId());
                        put("level", req.getLevel() != null ? req.getLevel() : 1);
                        put("province", req.getProvince());
                        put("subjectType", req.getSubjectType());
                        put("batch", req.getBatch());
                        put("schoolName", req.getSchoolName());
                        put("subjectCombination", req.getSubjectCombination());
                        put("gkInfoId", req.getGkInfoId());
                    }})
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ApiResponse<List>>() {})
                .timeout(READ_TIMEOUT)
                .doOnError(e -> log.error("[ReportEngine] 批量生成失败: code={}", req.getTemplateCode(), e.getMessage()));
    }

    @Data
    public static class GenerateRequest {
        private String templateCode;
        private Long studentId;
        private Long userId;
        private Long gkInfoId;
        private Integer level;
        private String province;
        private String subjectType;
        private String batch;
        private String schoolName;
        private String subjectCombination;
        private String reportTitle;
        /** 学生档案快照（前端传入） */
        private Map<String, Object> student;
        /** 升学评估定位结果快照（前端传入，可选） */
        private Map<String, Object> sxpg;
        /** 成绩快照列表（前端传入，可选） */
        private List<Map<String, Object>> scores;
        /** 选科沙盘预测结果快照（前端传入，可选） */
        private Map<String, Object> xkpt;
        /** 兴趣/职业/测评快照（前端传入，可选） */
        private Map<String, Object> interest;
        /** 多元升学预测结果快照（前端传入，可选） */
        private Map<String, Object> dysx;
        /** 多元升学个人画像快照（前端传入，可选） */
        private Map<String, Object> profile;
        /** 学情诊断预测结果快照（前端传入，可选） */
        private Map<String, Object> xqzd;
    }

    @Data
    public static class BatchGenerateRequest {
        private String templateCode;
        private List<Long> studentIds;
        private Long userId;
        private Integer level;
        private String province;
        private String subjectType;
        private String batch;
        private String schoolName;
        private String subjectCombination;
        private Long gkInfoId;
    }
}
