package com.fkw.reportengine.appscope.agent;

import com.fkw.reportengine.appscope.core.RuntimeContextFactory;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * AgentScope 模型网关 — 复用现有 ReActAgent 基础设施（AgentScope 2.0）。
 *
 * <p>每次调用构建独立 ReActAgent（sysPrompt 为系统指令），用户数据只进 user 消息（规则 6）。
 * 45s 超时 + 1 次重试，失败抛异常由编排器按 fallback 降级。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "agentscope.enabled", havingValue = "true", matchIfMissing = false)
public class AgentScopeModelGateway implements ModelGateway {

    private static final Duration TIMEOUT = Duration.ofSeconds(45);

    private final OpenAIChatModel model;

    public AgentScopeModelGateway(OpenAIChatModel model) {
        this.model = model;
    }

    @Override
    public String call(String systemPrompt, String userContent, ReportContext ctx) {
        if (model == null) {
            throw new IllegalStateException("AgentScope 模型未配置（agentscope.enabled 或 api-key 缺失）");
        }
        ReActAgent agent = ReActAgent.builder()
                .name("sxpg-" + safeName(ctx.getTemplateCode()))
                .sysPrompt(systemPrompt)
                .model(model)
                .maxIters(3)
                .maxRetries(1)
                .build();

        String sessionId = "sxpg_" + ctx.getStudentId() + "_" + System.currentTimeMillis();
        Msg result = agent.call(List.of(new UserMessage(userContent)),
                        RuntimeContextFactory.create(String.valueOf(ctx.getUserId()), sessionId))
                .timeout(TIMEOUT)
                .onErrorResume(e -> {
                    log.warn("[AgentScopeModelGateway] Agent 调用超时/失败: {}, error={}",
                            sessionId, e.getMessage());
                    return null;
                })
                .block();

        if (result != null && result.getTextContent() != null && !result.getTextContent().isBlank()) {
            return result.getTextContent();
        }
        throw new IllegalStateException("Agent 返回空结果: sessionId=" + sessionId);
    }

    private String safeName(String code) {
        if (code == null) return "report";
        return code.replaceAll("[^a-zA-Z0-9_-]", "_");
    }
}
