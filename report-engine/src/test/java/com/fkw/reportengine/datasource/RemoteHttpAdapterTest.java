package com.fkw.reportengine.datasource;

import com.fkw.reportengine.client.DataAssetClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RemoteHttpAdapter 降级")
class RemoteHttpAdapterTest {

    @Mock
    private DataAssetClient dataAssetClient;

    @Mock
    private ProvinceControlStaticFallback provinceControlFallback;

    private RemoteHttpAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new RemoteHttpAdapter(dataAssetClient, provinceControlFallback);
    }

    @Test
    @DisplayName("dataView为空 → 返回空Map")
    void shouldReturnEmptyMapWhenDataViewIsNull() {
        Map<String, Object> config = Map.of("dataView", "", "resultKey", "data");
        Map<String, Object> params = Map.of();

        StepVerifier.create(adapter.fetch(config, params))
                .assertNext(result -> {
                    assertNotNull(result);
                    assertTrue(result.containsKey("data"));
                    assertEquals(Collections.emptyMap(), result.get("data"));
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("dataView为null → 返回空Map")
    void shouldReturnEmptyMapWhenDataViewIsMissing() {
        Map<String, Object> config = Map.of("resultKey", "test");
        Map<String, Object> params = Map.of();

        StepVerifier.create(adapter.fetch(config, params))
                .assertNext(result -> {
                    assertNotNull(result);
                    assertEquals(Collections.emptyMap(), result.get("test"));
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("data-asset返回空Map → 降级为emptyMap")
    void shouldReturnEmptyWhenResultIsNull() {
        when(dataAssetClient.executeRemoteQuery(anyString(), anyMap()))
                .thenReturn(Mono.just(Collections.emptyMap()));

        Map<String, Object> config = Map.of("dataView", "student_profile", "resultKey", "student");
        Map<String, Object> params = Map.of("studentId", 12345L);

        StepVerifier.create(adapter.fetch(config, params))
                .assertNext(result -> {
                    assertNotNull(result);
                    assertTrue(result.containsKey("student"));
                    assertEquals(Collections.emptyMap(), result.get("student"));
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("data-asset抛出异常 → 降级返回emptyMap")
    void shouldDegradeWhenRemoteThrowsException() {
        when(dataAssetClient.executeRemoteQuery(anyString(), anyMap()))
                .thenReturn(Mono.error(new RuntimeException("data-asset 500")));

        Map<String, Object> config = Map.of("dataView", "chong_wen_bao", "resultKey", "recommendations");
        Map<String, Object> params = Map.of("rank", 5000);

        StepVerifier.create(adapter.fetch(config, params))
                .assertNext(result -> {
                    assertNotNull(result);
                    assertTrue(result.containsKey("recommendations"));
                    assertEquals(Collections.emptyMap(), result.get("recommendations"));
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("正常返回数据 → 包裹在resultKey下，不泄露顶层字段")
    void shouldWrapResultUnderResultKey() {
        Map<String, Object> remoteData = Map.of(
                "rushRatio", "冲刺档占29%",
                "slipRisk", "滑档风险较低",
                "suggestions", "配置合理");

        when(dataAssetClient.executeRemoteQuery(eq("gradient_assessment"), anyMap()))
                .thenReturn(Mono.just(remoteData));

        Map<String, Object> config = Map.of("dataView", "gradient_assessment", "resultKey", "gradientAssessment");
        Map<String, Object> params = Map.of("gkInfoId", 1L);

        StepVerifier.create(adapter.fetch(config, params))
                .assertNext(result -> {
                    assertNotNull(result);
                    // 只应有一个顶层键: gradientAssessment
                    assertEquals(1, result.size());
                    assertTrue(result.containsKey("gradientAssessment"));
                    // gradientAssessment 的值是完整的 API 返回数据
                    @SuppressWarnings("unchecked")
                    Map<String, Object> inner = (Map<String, Object>) result.get("gradientAssessment");
                    assertNotNull(inner);
                    assertEquals("冲刺档占29%", inner.get("rushRatio"));
                    assertEquals("滑档风险较低", inner.get("slipRisk"));
                    // 不泄露顶层字段
                    assertFalse(result.containsKey("rushRatio"));
                    assertFalse(result.containsKey("slipRisk"));
                    assertFalse(result.containsKey("suggestions"));
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("resultKey未指定 → 默认用'data'")
    void shouldDefaultResultKeyToData() {
        Map<String, Object> remoteData = Map.of("value", 42);

        when(dataAssetClient.executeRemoteQuery(eq("some_view"), anyMap()))
                .thenReturn(Mono.just(remoteData));

        Map<String, Object> config = Map.of("dataView", "some_view");
        Map<String, Object> params = Map.of();

        StepVerifier.create(adapter.fetch(config, params))
                .assertNext(result -> {
                    assertEquals(1, result.size());
                    assertTrue(result.containsKey("data"));
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("REMOTE类型字符串正确")
    void shouldReturnRemType() {
        assertEquals("REMOTE", adapter.getType());
    }

    @Test
    @DisplayName("REMOTE优先级=80")
    void shouldHavePriority80() {
        assertEquals(80, adapter.getPriority());
    }

    // ===== province_control 静态源兜底（必改②） =====

    @Test
    @DisplayName("province_control 8084失败 → 静态源兜底结果包裹在resultKey下")
    void shouldFallbackToStaticSourceOnError() {
        when(dataAssetClient.executeRemoteQuery(eq("province_control"), anyMap()))
                .thenReturn(Mono.error(new RuntimeException("data-asset 500")));
        Map<String, Object> fb = Map.of("items", List.of(
                Map.of("batch", "14", "batchName", "本科批", "typeName", "物理类",
                        "year", "2026", "score", "452", "rank", "230000", "scoreSection", "230000", "diff", "-7")));
        when(provinceControlFallback.fetch("河北")).thenReturn(Mono.just(fb));

        Map<String, Object> config = Map.of("dataView", "province_control", "resultKey", "provinceControl");
        Map<String, Object> params = Map.of("province", "河北");

        StepVerifier.create(adapter.fetch(config, params))
                .assertNext(result -> {
                    assertEquals(1, result.size());
                    Map<?, ?> inner = (Map<?, ?>) result.get("provinceControl");
                    assertEquals(fb, inner);
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("province_control 8084成功但items为空 → 静态源兜底")
    void shouldFallbackWhenItemsEmpty() {
        when(dataAssetClient.executeRemoteQuery(eq("province_control"), anyMap()))
                .thenReturn(Mono.just(Map.of("items", Collections.emptyList())));
        when(provinceControlFallback.fetch("广东"))
                .thenReturn(Mono.just(Map.of("items", List.of(Map.of("batch", "14", "batchName", "本科批", "year", "2026")))));

        Map<String, Object> config = Map.of("dataView", "province_control", "resultKey", "provinceControl");
        Map<String, Object> params = Map.of("province", "广东");

        StepVerifier.create(adapter.fetch(config, params))
                .assertNext(result -> {
                    Map<?, ?> inner = (Map<?, ?>) result.get("provinceControl");
                    assertFalse(((List<?>) inner.get("items")).isEmpty());
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("province_control 8084有数据 → 仍拉静态源拼接: 数字以8084为准, 借科类, 补缺失年份")
    void shouldMergeStaticSourceWhenItemsPresent() {
        Map<String, Object> remote = Map.of("items", List.of(
                Map.of("batch", "14", "batchName", "本科批", "year", "2025",
                        "score", "459", "rank", "224230", "scoreSection", "224230", "diff", "11"),
                Map.of("batch", "14", "batchName", "本科批", "year", "2024",
                        "score", "448", "rank", "207066", "scoreSection", "207066", "diff", "9")));
        when(dataAssetClient.executeRemoteQuery(eq("province_control"), anyMap()))
                .thenReturn(Mono.just(remote));
        when(provinceControlFallback.fetch("河北")).thenReturn(Mono.just(Map.of("items", List.of(
                Map.of("batch", "14", "batchName", "本科批", "typeName", "物理类",
                        "year", "2026", "score", "443", "rank", "237416", "scoreSection", "237416", "diff", "-16"),
                Map.of("batch", "14", "batchName", "本科批", "typeName", "物理类",
                        "year", "2025", "score", "459", "rank", "224230", "scoreSection", "224230", "diff", "11"),
                Map.of("batch", "14", "batchName", "本科批", "typeName", "历史类",
                        "year", "2025", "score", "477", "rank", "64897", "scoreSection", "64897", "diff", "28")))));

        Map<String, Object> config = Map.of("dataView", "province_control", "resultKey", "provinceControl");
        Map<String, Object> params = Map.of("province", "河北");

        StepVerifier.create(adapter.fetch(config, params))
                .assertNext(result -> {
                    Map<?, ?> inner = (Map<?, ?>) result.get("provinceControl");
                    List<?> items = (List<?>) inner.get("items");
                    // 2026(静态补) + 2025(8084, 借物理类科类) + 2024(8084, 无匹配科类); 静态源的2025历史类行被8084组覆盖丢弃
                    assertEquals(3, items.size());
                    Map<?, ?> r2026 = (Map<?, ?>) items.get(0);
                    assertEquals("2026", r2026.get("year"));
                    assertEquals("443", r2026.get("score"));
                    assertEquals("物理类", r2026.get("typeName"));
                    Map<?, ?> r2025 = (Map<?, ?>) items.get(1);
                    assertEquals("2025", r2025.get("year"));
                    assertEquals("459", r2025.get("score"));
                    assertEquals("物理类", r2025.get("typeName"));
                    Map<?, ?> r2024 = (Map<?, ?>) items.get(2);
                    assertEquals("2024", r2024.get("year"));
                    assertEquals("448", r2024.get("score"));
                    assertNull(r2024.get("typeName"));
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("province_control 拼接后过滤: 最新三年 × 本科线/专科线/特控线, 排除艺术/体育")
    void shouldTrimToLatestThreeYearsAndCoreBatches() {
        when(dataAssetClient.executeRemoteQuery(eq("province_control"), anyMap()))
                .thenReturn(Mono.error(new RuntimeException("data-asset down")));
        when(provinceControlFallback.fetch("广东")).thenReturn(Mono.just(Map.of("items", List.of(
                Map.of("batch", "14", "batchName", "本科批", "typeName", "物理类", "year", "2026", "score", "443"),
                Map.of("batch", "1538", "batchName", "特殊类型招生控制线", "typeName", "物理类", "year", "2026", "score", "510"),
                Map.of("batch", "10", "batchName", "专科批", "typeName", "物理类", "year", "2026", "score", "200"),
                Map.of("batch", "128", "batchName", "艺术类（本科）", "typeName", "物理类", "year", "2026", "score", "344"),
                Map.of("batch", "126", "batchName", "体育类（本科）", "typeName", "物理类", "year", "2026", "score", "311"),
                Map.of("batch", "14", "batchName", "本科批", "typeName", "物理类", "year", "2014", "score", "573")))));

        Map<String, Object> config = Map.of("dataView", "province_control", "resultKey", "provinceControl");
        Map<String, Object> params = Map.of("province", "广东");

        StepVerifier.create(adapter.fetch(config, params))
                .assertNext(result -> {
                    List<?> items = (List<?>) ((Map<?, ?>) result.get("provinceControl")).get("items");
                    assertEquals(3, items.size());
                    for (Object o : items) {
                        Map<?, ?> r = (Map<?, ?>) o;
                        assertEquals("2026", r.get("year"));
                        String bn = String.valueOf(r.get("batchName"));
                        assertTrue(bn.equals("本科批") || bn.equals("专科批") || bn.contains("特殊类型"), "batchName=" + bn);
                    }
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("其他dataView失败 → 仍降级空Map，不走静态源")
    void shouldNotFallbackForOtherDataViews() {
        when(dataAssetClient.executeRemoteQuery(eq("score_rank"), anyMap()))
                .thenReturn(Mono.error(new RuntimeException("boom")));

        Map<String, Object> config = Map.of("dataView", "score_rank", "resultKey", "scoreRank");
        Map<String, Object> params = Map.of("province", "河北");

        StepVerifier.create(adapter.fetch(config, params))
                .assertNext(result -> assertEquals(Collections.emptyMap(), result.get("scoreRank")))
                .verifyComplete();
        verify(provinceControlFallback, never()).fetch(anyString());
    }

    @Test
    @DisplayName("province_control 双源都空 → items为空数组，模板可判缺")
    void shouldReturnEmptyItemsWhenBothEmpty() {
        when(dataAssetClient.executeRemoteQuery(eq("province_control"), anyMap()))
                .thenReturn(Mono.error(new RuntimeException("boom")));
        when(provinceControlFallback.fetch("河北"))
                .thenReturn(Mono.just(Map.of("items", Collections.emptyList())));

        Map<String, Object> config = Map.of("dataView", "province_control", "resultKey", "provinceControl");
        Map<String, Object> params = Map.of("province", "河北");

        StepVerifier.create(adapter.fetch(config, params))
                .assertNext(result -> {
                    Map<?, ?> inner = (Map<?, ?>) result.get("provinceControl");
                    assertTrue(((List<?>) inner.get("items")).isEmpty());
                })
                .verifyComplete();
    }
}
