package com.fkw.reportengine.appscope.core;

import com.fkw.reportengine.render.ReportLevel;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.formatter.DeepSeekFormatter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 模型 Provider 工厂
 *
 * 职责:
 * - 按配置创建 DeepSeek / Qwen 模型实例
 * - 统一 GenerateOptions（temperature, maxTokens 按 level 控制）
 * - 后续可扩展多 Provider 切换
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "agentscope.enabled", havingValue = "true", matchIfMissing = false)
@RequiredArgsConstructor
public class ProviderFactory {

    private final AgentScopeConfig config;

    private static final String DEEPSEEK_BASE_URL = "https://api.deepseek.com";
    private static final String DEEPSEEK_MODEL = "deepseek-v4-pro";

    public OpenAIChatModel createDeepSeekModel(ReportLevel level) {
        String apiKey = config.getDeepseekApiKey();
        if (apiKey == null || apiKey.isEmpty()) {
            log.warn("[ProviderFactory] DeepSeek API key not configured");
            return null;
        }

        int maxTokens = resolveMaxTokens(level);

        var options = GenerateOptions.builder()
            .maxTokens(maxTokens)
            .temperature(0.7)
            .additionalBodyParam("thinking", Map.of("type", "disabled"))
            .build();

        return OpenAIChatModel.builder()
            .apiKey(apiKey)
            .modelName(DEEPSEEK_MODEL)
            .baseUrl(DEEPSEEK_BASE_URL)
            .stream(false)
            .formatter(new DeepSeekFormatter())
            .generateOptions(options)
            .build();
    }

    public GenerateOptions buildGenerateOptions(ReportLevel level) {
        return GenerateOptions.builder()
            .maxTokens(resolveMaxTokens(level))
            .temperature(0.7)
            .additionalBodyParam("thinking", Map.of("type", "disabled"))
            .build();
    }

    private static int resolveMaxTokens(ReportLevel level) {
        if (level == null) level = ReportLevel.BASIC;
        return switch (level) {
            case BASIC -> 512;
            case STANDARD -> 1024;
            case PROFESSIONAL -> 2048;
            case VIP -> 4096;
        };
    }
}
