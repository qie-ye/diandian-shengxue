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

    private static final String API_KEY = "sk-REPLACED";
    private static final String BASE_URL = "https://api.deepseek.com";

    @Test
    void testReActAgentWithDeepSeek() {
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
