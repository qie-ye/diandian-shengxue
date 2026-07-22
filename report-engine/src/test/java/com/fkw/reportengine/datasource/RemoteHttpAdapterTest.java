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
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RemoteHttpAdapter 降级")
class RemoteHttpAdapterTest {

    @Mock
    private DataAssetClient dataAssetClient;

    private RemoteHttpAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new RemoteHttpAdapter(dataAssetClient);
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
}
