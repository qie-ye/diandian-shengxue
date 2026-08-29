package com.fkw.reportengine.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.common.ApiResponse;
import com.fkw.reportengine.config.ReportProperties;
import com.fkw.reportengine.datasource.RemoteHttpAdapter;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.test.StepVerifier;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("DataAssetClient E2E 集成")
class DataAssetClientIntegrationTest {

    private static HttpServer mockServer;
    private static int port;
    private static final ObjectMapper om = new ObjectMapper();

    private DataAssetClient client;

    private static CircuitBreakerRegistry cbRegistry;

    @BeforeAll
    static void startMockServer() throws Exception {
        cbRegistry = CircuitBreakerRegistry.ofDefaults();
        port = 19999;
        mockServer = HttpServer.create(new InetSocketAddress(port), 0);
        mockServer.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            byte[] body = exchange.getRequestBody().readAllBytes();
            String bodyStr = new String(body);

            String response;
            try {
                if (path.contains("/health")) {
                    response = om.writeValueAsString(ApiResponse.success("OK"));
                } else if (path.contains("/da/execute-query")) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> req = om.readValue(bodyStr, Map.class);
                    String dataView = (String) req.get("dataView");
                    response = mockDataViewResponse(dataView);
                } else if (path.contains("/da/recommend/chong-wen-bao")) {
                    response = mockChongWenBao();
                } else if (path.contains("/da/scores")) {
                    response = mockScores();
                } else if (path.contains("/da/province-line")) {
                    response = mockProvinceLine();
                } else if (path.contains("/da/universities")) {
                    response = mockUniversity();
                } else {
                    response = "{}";
                }
            } catch (Exception e) {
                response = "{\"code\":500,\"message\":\"mock error\"}";
            }

            exchange.getResponseHeaders().set("X-Api-Version", "1.0");
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.getBytes().length);
            exchange.getResponseBody().write(response.getBytes());
            exchange.getResponseBody().close();
        });
        mockServer.start();
    }

    private static String mockDataViewResponse(String dataView) throws Exception {
        Object data = switch (dataView) {
            case "student_profile" -> {
                Map<String, Object> student = new java.util.HashMap<>();
                student.put("studentId", 12345L);
                student.put("name", "张同学");
                student.put("gender", "男");
                student.put("province", "广东");
                student.put("primarySubject", "物理");
                student.put("secondarySubject", "化学");
                student.put("subjectCombination", "物理+化学");
                student.put("schoolName", "广州一中");
                student.put("totalScore", 612);
                student.put("rank", 5000);
                student.put("grade", 12);
                student.put("enrollYear", 2026);
                student.put("aspirationCategory", "普通类");
                yield student;
            }
            case "aspiration_list" -> Map.of("data", List.of(
                Map.of("universityName", "中山大学", "universityCode", "10558",
                    "cwbType", "冲刺", "cwbSort", 1, "isAdjust", true, "majors", "计算机,电子信息")));
            case "salary_trend" -> Map.of("data", List.of(
                Map.of("studentId", 12345L, "majorName", "计算机科学",
                    "entryLevelSalary", "12000元/月", "salaryAfter2Year", "18000元/月",
                    "salaryAfter5Years", "25000元/月", "dataSource", "BOSS直聘2026")));
            case "employment_metric" -> Map.of("data", List.of(
                Map.of("studentId", 12345L, "majorName", "计算机科学",
                    "employmentRate", "95", "demandGrowth", "15")));
            case "admission_trend" -> Map.of("data", List.of(
                Map.of("studentId", 12345L, "universityName", "中山大学", "year", 2024, "rank", 4800),
                Map.of("studentId", 12345L, "universityName", "中山大学", "year", 2023, "rank", 5000)));
            case "chong_wen_bao" -> Map.of("data", mockChongWenBaoData());
            default -> Map.of("note", "mock dataView: " + dataView);
        };
        return om.writeValueAsString(ApiResponse.success(data));
    }

    private static String mockChongWenBao() throws Exception {
        return om.writeValueAsString(ApiResponse.success(mockChongWenBaoData()));
    }

    private static List<Map<String, Object>> mockChongWenBaoData() {
        return List.of(
            Map.of("name", "中山大学", "location", "广州", "tier", "冲刺",
                "level", "985/211/双一流", "probability", "40", "reason", "近年录取位次4800-5200"),
            Map.of("name", "华南理工大学", "location", "广州", "tier", "稳妥",
                "level", "985/211/双一流", "probability", "70", "reason", "近年录取位次6000-7000"),
            Map.of("name", "暨南大学", "location", "广州", "tier", "保底",
                "level", "211/双一流", "probability", "95", "reason", "近年录取位次8000-10000"));
    }

    private static String mockScores() throws Exception {
        return om.writeValueAsString(ApiResponse.success(List.of(
            Map.of("universityId", 10558, "universityName", "中山大学",
                "year", 2025, "minScore", 648, "minRank", 4800, "batch", "本科批"))));
    }

    private static String mockProvinceLine() throws Exception {
        return om.writeValueAsString(ApiResponse.success(
            Map.of("province", "广东", "year", 2026, "batch", "本科批",
                "physicsLine", 428, "historyLine", 432)));
    }

    private static String mockUniversity() throws Exception {
        return om.writeValueAsString(ApiResponse.success(
            Map.of("id", 10558, "name", "中山大学", "provinceName", "广东",
                "f985", 1, "f211", 1, "dualClass", "双一流", "typeName", "综合类")));
    }

    @AfterAll
    static void stopMockServer() {
        if (mockServer != null) mockServer.stop(0);
    }

    @BeforeEach
    void setUp() {
        client = new DataAssetClient(
            WebClient.builder(),
            "http://localhost:" + port,
            5000,
            "1.0",
            cbRegistry
        );
    }

    // ========== Health Check ==========

    @Test
    @DisplayName("健康检查返回 true")
    void shouldReturnTrueOnHealthCheck() {
        Boolean result = client.healthCheck().block();
        assertTrue(result);
    }

    // ========== executeRemoteQuery ==========

    @Test
    @DisplayName("查询学生档案返回正确数据")
    void shouldReturnStudentProfile() {
        Map<String, Object> result = client.executeRemoteQuery(
            "student_profile", Map.of("studentId", 12345L)).block();

        assertNotNull(result);
        assertEquals("张同学", result.get("name"));
        assertEquals(612, result.get("totalScore"));
        assertEquals("广东", result.get("province"));
    }

    @Test
    @DisplayName("查询志愿列表返回数据")
    void shouldReturnAspirationList() {
        Map<String, Object> result = client.executeRemoteQuery(
            "aspiration_list", Map.of("studentId", 12345L)).block();

        assertNotNull(result);
    }

    // ========== 冲稳保 ==========

    @Test
    @DisplayName("冲稳保推荐返回3档")
    void shouldReturnChongWenBaoInThreeTiers() {
        List<Map<String, Object>> result = client.getChongWenBao(
            5000, "广东", "物理", 10).block();

        assertNotNull(result, "不应返回null");
        assertEquals(3, result.size(), "应有3档推荐");
        assertEquals("中山大学", result.get(0).get("name"));
    }

    // ========== 版本校验 ==========

    @Test
    @DisplayName("API版本校验通过")
    void shouldPassApiVersionCheck() {
        assertEquals("1.0", client.getExpectedApiVersion());
        Map<String, Object> result = client.executeRemoteQuery(
            "student_profile", Map.of()).block();
        assertNotNull(result);
    }

    // ========== RemoteHttpAdapter 集成 ==========

    @Test
    @DisplayName("RemoteHttpAdapter 通过 DataAssetClient 获取数据")
    void shouldFetchDataViaRemoteAdapter() {
        RemoteHttpAdapter adapter = new RemoteHttpAdapter(client,
                new com.fkw.reportengine.datasource.ProvinceControlStaticFallback(WebClient.builder()));

        Map<String, Object> config = Map.of("dataView", "student_profile", "resultKey", "student");
        Map<String, Object> result = adapter.fetch(config, Map.of("studentId", 12345L)).block();

        assertNotNull(result);
        assertTrue(result.containsKey("student"));
        @SuppressWarnings("unchecked")
        Map<String, Object> student = (Map<String, Object>) result.get("student");
        assertNotNull(student);
        assertEquals("张同学", student.get("name"));
        assertEquals(612, student.get("totalScore"));
    }

    @Test
    @DisplayName("RemoteHttpAdapter 降级处理不存在的 dataView")
    void shouldDegradeOnUnknownDataView() {
        RemoteHttpAdapter adapter = new RemoteHttpAdapter(client,
                new com.fkw.reportengine.datasource.ProvinceControlStaticFallback(WebClient.builder()));

        StepVerifier.create(adapter.fetch(
            Map.of("dataView", "unknown_view", "resultKey", "data"),
            Map.of()))
            .assertNext(result -> {
                assertNotNull(result);
                assertTrue(result.containsKey("data"));
                @SuppressWarnings("unchecked")
                Map<String, Object> inner = (Map<String, Object>) result.get("data");
                assertNotNull(inner);
                assertEquals("mock dataView: unknown_view", inner.get("note"));
            })
            .verifyComplete();
    }

    @Test
    @DisplayName("实际数据服务: gradient_assessment")
    void shouldCallRealDataAssetGradientAssessment() {
        WebClient realClient = WebClient.builder()
            .baseUrl("http://8.130.162.12:8084")
            .build();
        DataAssetClient realDataAssetClient = new DataAssetClient(
            WebClient.builder(), "http://8.130.162.12:8084", 10000, "1.0", cbRegistry);

        Map<String, Object> result = realDataAssetClient.executeRemoteQuery(
            "gradient_assessment", Map.of("gkInfoId", 1L)).block();

        assertNotNull(result, "data-asset查询应返回非null");
        assertFalse(result.isEmpty(), "data-asset查询不应返回空Map");
        assertNotNull(result.get("rushRatio"), "应有rushRatio字段");
        assertNotNull(result.get("slipRisk"), "应有slipRisk字段");
        System.out.println("=== Real data-asset gradient_assessment: " + result);
    }
}
