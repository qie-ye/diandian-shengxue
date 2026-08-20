package com.fkw.reportengine;

import com.fkw.reportengine.appscope.builder.ReportAgentBuilder;
import com.fkw.reportengine.appscope.core.RuntimeContextFactory;
import com.fkw.reportengine.appscope.tools.DataQueryTools;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.formatter.DeepSeekFormatter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 并发测试 — AgentScope 会话隔离 + 并发调用
 */
@DisplayName("Concurrency Tests")
class ConcurrentTest {

    // API Key 从环境变量或项目根 .env 读取（不硬编码密钥）；未配置时测试跳过
    private static final String API_KEY = loadApiKey();
    private static final String BASE_URL = "https://api.deepseek.com";
    private static ReportAgentBuilder builder;

    private static String loadApiKey() {
        String env = System.getenv("DEEPSEEK_API_KEY");
        if (env != null && !env.isBlank() && !env.startsWith("your-")) {
            return env.trim();
        }
        try {
            java.nio.file.Path p = java.nio.file.Path.of(".env");
            if (java.nio.file.Files.exists(p)) {
                for (String line : java.nio.file.Files.readAllLines(p)) {
                    line = line.trim();
                    if (line.startsWith("DEEPSEEK_API_KEY=")) {
                        String v = line.substring("DEEPSEEK_API_KEY=".length()).trim();
                        if (!v.isEmpty()) {
                            return v;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // 忽略读取异常，按未配置处理
        }
        return null;
    }

    @BeforeAll
    static void setUp() {
        org.junit.jupiter.api.Assumptions.assumeTrue(API_KEY != null,
                "未配置 DEEPSEEK_API_KEY（环境变量或项目根 .env），跳过真实 API 调用");
        OpenAIChatModel model = OpenAIChatModel.builder()
                .apiKey(API_KEY).baseUrl(BASE_URL + "/v1")
                .modelName("deepseek-chat").stream(false)
                .formatter(new DeepSeekFormatter()).build();
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(new DataQueryTools(null));
        builder = new ReportAgentBuilder(3, model, toolkit);
    }

    @Test
    @DisplayName("10并发调用 → 每个会话结果独立")
    void testConcurrentSessionIsolation() throws Exception {
        int concurrency = 10;
        ExecutorService executor = Executors.newFixedThreadPool(concurrency);
        CountDownLatch latch = new CountDownLatch(concurrency);
        Map<String, String> sessionResults = new ConcurrentHashMap<>();
        AtomicInteger successCount = new AtomicInteger();

        for (int i = 0; i < concurrency; i++) {
            final int id = i;
            executor.submit(() -> {
                try {
                    ReActAgent agent = builder.buildMainAgent("concurrent-test", Map.of("province", "湖南"));
                    String sessionId = "concurrent-session-" + id;
                    RuntimeContext ctx = RuntimeContextFactory.create("user-" + id, sessionId);

                    Msg result = agent.call(
                            List.of(new UserMessage("简洁回复：session-" + id)),
                            ctx
                    ).block();

                    if (result != null && result.getTextContent() != null) {
                        sessionResults.put(sessionId, result.getTextContent());
                        successCount.incrementAndGet();
                    }
                } catch (Exception e) {
                    System.err.println("Session " + id + " failed: " + e.getMessage());
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(120, TimeUnit.SECONDS);
        executor.shutdown();

        System.out.println("=== Concurrency Test ===");
        System.out.println("Successful sessions: " + successCount.get() + "/" + concurrency);
        sessionResults.forEach((sessionId, content) ->
                System.out.println("  " + sessionId + " → " + content.substring(0, Math.min(60, content.length()))));

        assertTrue(successCount.get() >= concurrency - 2,
                "At least " + (concurrency - 2) + " sessions should succeed");
        assertEquals(concurrency, sessionResults.size(),
                "Each session should produce independent results");
    }

    @Test
    @DisplayName("同一session串行执行 → AgentScope自动排队")
    void testSameSessionSerialization() throws Exception {
        ReActAgent agent = builder.buildMainAgent("serial-test", Map.of("province", "湖南"));
        String sessionId = "serial-session-" + System.currentTimeMillis();

        RuntimeContext ctx = RuntimeContextFactory.create("test-user", sessionId);

        // 第一次调用
        Msg first = agent.call(
                List.of(new UserMessage("记住这个数字: 42")),
                ctx
        ).block();

        assertNotNull(first);

        // 同一session第二次调用 → AgentScope自动排队
        Msg second = agent.call(
                List.of(new UserMessage("上一个回复是什么数字")),
                ctx
        ).block();

        assertNotNull(second);
        System.out.println("=== Serial Session Test ===");
        System.out.println("First: " + first.getTextContent().substring(0, Math.min(80, first.getTextContent().length())));
        System.out.println("Second: " + second.getTextContent().substring(0, Math.min(80, second.getTextContent().length())));
    }
}
