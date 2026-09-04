package com.fkw.reportengine.appscope.core;

import com.fkw.reportengine.appscope.tools.DataQueryTools;
import com.fkw.reportengine.appscope.tools.KnowledgeFileTool;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.formatter.DeepSeekFormatter;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Slf4j
@Configuration
@ConditionalOnProperty(name = "agentscope.enabled", havingValue = "true", matchIfMissing = false)
public class AgentScopeConfig {

    @Value("${agentscope.enabled:true}")
    boolean enabled;
    @Value("${agentscope.max-iters:10}")
    int maxIters;
    @Value("${agentscope.max-context-tokens:16000}")
    int maxContextTokens;
    @Value("${agentscope.deepseek.api-key:}")
    private String deepseekApiKey;
    /** 志愿分析 AI 阶段的并发模型调用上限：防止短时间多份报告并发生成时把 DeepSeek 打满，导致 AI 卡顿/超时"卡住生成"。 */
    @Value("${agentscope.max-concurrency:6}")
    int maxConcurrency;

    @PostConstruct
    public void init() {
        if (deepseekApiKey != null && !deepseekApiKey.isEmpty()) {
            System.setProperty("OPENAI_API_KEY", deepseekApiKey);
            System.setProperty("OPENAI_BASE_URL", "https://api.deepseek.com");
            log.info("[AgentScope] DeepSeek API key configured");
        }
    }

    public boolean isEnabled() { return enabled; }
    public int getMaxIters() { return maxIters; }
    public int getMaxContextTokens() { return maxContextTokens; }
    public String getDeepseekApiKey() { return deepseekApiKey; }
    public int getMaxConcurrency() { return maxConcurrency; }

    @Bean
    public OpenAIChatModel deepseekModel() {
        if (deepseekApiKey == null || deepseekApiKey.isEmpty()) {
            log.warn("[AgentScope] DeepSeek API key not configured, model unavailable");
            return null;
        }
        return OpenAIChatModel.builder()
                .apiKey(deepseekApiKey)
                .baseUrl("https://api.deepseek.com/v1")
                .modelName("deepseek-chat")
                .stream(false)
                .nativeStructuredOutput(true)
                .formatter(new DeepSeekFormatter())
                .build();
    }

    @Bean
    public Toolkit reportToolkit(DataQueryTools dataQueryTools, KnowledgeFileTool knowledgeFileTool) {
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(dataQueryTools);
        toolkit.registerTool(knowledgeFileTool);
        log.info("[AgentScope] Toolkit registered with DataQueryTools + KnowledgeFileTool");
        return toolkit;
    }

    /**
     * 文件知识库专用 Toolkit（仅注册 {@link KnowledgeFileTool}）。
     *
     * <p>挂到新链路配置驱动 agent（GenericPromptAgent → AgentScopeModelGateway）的 ReActAgent，
     * 只开放知识文件寻道能力，不引入 DataQueryTools（避免改变该链路既有的纯提示词→文本行为）。
     */
    @Bean
    public Toolkit knowledgeToolkit(KnowledgeFileTool knowledgeFileTool) {
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(knowledgeFileTool);
        log.info("[AgentScope] knowledgeToolkit registered with KnowledgeFileTool");
        return toolkit;
    }

    // ObjectMapper bean removed: Spring Boot 4.1 auto-configures Jackson 3.x;
    // declaring a Jackson 2.x ObjectMapper here conflicts with it.
    // Use new ObjectMapper() directly where needed (Jackson 2.x API remains available).
}
