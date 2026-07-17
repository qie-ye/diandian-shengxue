package com.fkw.appservice.client;

import com.fkw.common.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Map;

@Slf4j
@Component
public class ReportEngineClient {

    private static final Duration READ_TIMEOUT = Duration.ofSeconds(30);

    private final WebClient webClient;

    public ReportEngineClient(WebClient.Builder builder,
            @Value("${fkw.services.report-engine.url:http://localhost:8082}") String baseUrl,
            @Value("${diandian.internal.token:your-internal-token}") String internalToken) {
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

    public Mono<ApiResponse<Map>> submitGenerate(String templateCode, Long studentId,
            Long userId, Integer level, String province, String subjectType) {
        return webClient.post()
                .uri("/api/report/generate")
                .bodyValue(Map.of(
                        "templateCode", templateCode,
                        "studentId", studentId,
                        "userId", userId,
                        "level", level,
                        "province", province,
                        "subjectType", subjectType))
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ApiResponse<Map>>() {})
                .timeout(READ_TIMEOUT)
                .doOnError(e -> log.error("报告生成提交失败: templateCode={}, error={}",
                        templateCode, e.getMessage()));
    }

    public Mono<ApiResponse<Map>> queryStatus(String taskId) {
        return webClient.get()
                .uri("/api/report/status/{taskId}", taskId)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ApiResponse<Map>>() {})
                .timeout(READ_TIMEOUT)
                .doOnError(e -> log.error("报告状态查询失败: taskId={}, error={}",
                        taskId, e.getMessage()));
    }

    public Mono<ApiResponse<String>> getPdfUrl(String fileId) {
        return webClient.get()
                .uri("/api/report/pdf/{fileId}", fileId)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ApiResponse<String>>() {})
                .timeout(READ_TIMEOUT)
                .doOnError(e -> log.error("PDF下载链接获取失败: fileId={}, error={}",
                        fileId, e.getMessage()));
    }

    public Mono<ApiResponse<Void>> submitRating(String taskId, int rating) {
        return webClient.post()
                .uri("/api/report/rating")
                .bodyValue(Map.of("taskId", taskId, "rating", rating))
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ApiResponse<Void>>() {})
                .timeout(READ_TIMEOUT)
                .doOnError(e -> log.error("用户评分提交失败: taskId={}, error={}",
                        taskId, e.getMessage()));
    }
}