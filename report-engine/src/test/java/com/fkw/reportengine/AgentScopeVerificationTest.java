package com.fkw.reportengine;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.formatter.DeepSeekFormatter;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * Phase 0.1 — AgentScope 2.0 真实API调用验证
 *
 * 验证: ReActAgent + DeepSeek API 可构建并可正常调用
 */
class AgentScopeVerificationTest {

    // API Key 从环境变量或项目根 .env 读取（不硬编码密钥）；未配置时测试跳过
    private static final String API_KEY = loadApiKey();
    private static final String BASE_URL = "https://api.deepseek.com";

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

    @Test
    void testReActAgentWithDeepSeek() {
        org.junit.jupiter.api.Assumptions.assumeTrue(API_KEY != null,
                "未配置 DEEPSEEK_API_KEY（环境变量或项目根 .env），跳过真实 API 调用");
        OpenAIChatModel model = OpenAIChatModel.builder()
                .apiKey(API_KEY)
                .baseUrl(BASE_URL + "/v1")
                .modelName("deepseek-chat")
                .stream(false)
                .formatter(new DeepSeekFormatter())
                .build();

        ReActAgent agent = ReActAgent.builder()
                .name("verify-agent")
                .sysPrompt("你是一个简洁的回答助手。只回复必要的内容，不要多余的话。")
                .model(model)
                .maxIters(1)
                .build();

        RuntimeContext ctx = RuntimeContext.builder()
                .sessionId("verify-" + System.currentTimeMillis())
                .build();

        Msg result = agent.call(
                List.of(new UserMessage("回复一个字：好")),
                ctx
        ).block();

        System.out.println("=== AgentScope 2.0 Verification ===");
        System.out.println("Model: deepseek-chat via OpenAI-compatible endpoint");
        System.out.println("Text: " + result.getTextContent());
        System.out.println("Reason: " + result.getGenerateReason());
        assert result.getTextContent() != null && !result.getTextContent().isEmpty()
                : "Agent call returned empty response";
        System.out.println("=== PASS: AgentScope 2.0 + DeepSeek 可用 ===");
    }
}
