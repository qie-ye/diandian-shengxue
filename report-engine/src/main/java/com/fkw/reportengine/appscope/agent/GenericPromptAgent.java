package com.fkw.reportengine.appscope.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 通用提示词 Agent — 配置驱动（任务卡 TASK-203）。
 *
 * <p>一个代码类承载 7 个升学 Agent：agentCode + 输出键由调用方（agent_config 编排）决定，
 * 本类只负责「Context 白名单注入 → 渲染 prompt → 调模型 → 返回文本」。
 *
 * <p>注入防护（规则 6）：
 * <ul>
 *   <li>只读取 ReportContext 白名单键：student / sxpg / scores；未注册键不读取、不拼接；</li>
 *   <li>学生数据只进 user 消息（userContent），systemPrompt 为固定系统指令，二者分离，禁止字符串拼接；</li>
 *   <li>上下文缺 sxpg（无定位）时，依赖 sxpg 的 Agent 输出预定义降级文案而非异常。</li>
 * </ul>
 */
@Slf4j
public class GenericPromptAgent implements ReportAgent {

    private final String agentCode;
    private final String systemPrompt;
    private final ModelGateway modelGateway;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 白名单：仅允许注入这些快照键 */
    private static final java.util.Set<String> WHITELIST_KEYS =
            java.util.Set.of("student", "sxpg", "scores", "xkpt", "interest", "dysx", "profile", "xqzd");

    /** 无定位数据时依赖 sxpg 的 Agent 输出该文案 */
    public static final String NO_POSITIONING_TEXT = "请先完成院校定位预测后再生成该板块内容。";

    public GenericPromptAgent(String agentCode, String systemPrompt, ModelGateway modelGateway) {
        this.agentCode = agentCode;
        this.systemPrompt = systemPrompt;
        this.modelGateway = modelGateway;
    }

    @Override
    public String agentCode() {
        return agentCode;
    }

    @Override
    public Mono<AgentResult> execute(ReportContext ctx) {
        // 惰性执行：modelGateway.call() 在订阅时运行（配合编排器 subscribeOn(boundedElastic) 切换线程），
        // 避免同步阻塞调用在 Reactor 并行线程上执行（block() not supported）。
        return Mono.fromCallable(() -> {
            String userContent = buildUserContent(ctx);
            String output = modelGateway.call(systemPrompt, userContent, ctx);
            if (output == null || output.isBlank()) {
                throw new IllegalStateException("Agent 输出为空: " + agentCode);
            }
            return AgentResult.ok(agentCode, output);
        }).onErrorMap(e -> {
            log.warn("[GenericPromptAgent] {} 执行失败: {}", agentCode, e.getMessage());
            return e;
        });
    }

    /**
     * 构建 user 消息内容：只序列化白名单键（student/sxpg/scores）。
     * 未注册键一律不读取（渲染失败而非原样拼接 → 保证注入防护）。
     */
    private String buildUserContent(ReportContext ctx) {
        Map<String, Object> whitelist = new LinkedHashMap<>();
        for (String key : WHITELIST_KEYS) {
            Object val = ctx.get(key);
            // sxpg 缺失（无定位）→ 对该 Agent 注入标记，由 prompt 决定是否输出降级文案
            if (key.equals("sxpg") && (val == null || (val instanceof Map<?, ?> m && m.isEmpty()))) {
                whitelist.put("sxpg", null);
            } else if (val != null) {
                whitelist.put(key, val);
            }
        }
        try {
            return objectMapper.writeValueAsString(whitelist);
        } catch (Exception e) {
            throw new IllegalStateException("白名单序列化失败: " + agentCode, e);
        }
    }

    /**
     * 便捷：构造一个配置驱动的 GenericPromptAgent（agentCode 从提示词目录取）。
     * <p>catalog 按 agentCode 前缀路由（配置数据，非业务分支）：sxpg_ → 升学评估、xkpt_ → 选科沙盘。
     */
    public static GenericPromptAgent of(String agentCode, ModelGateway gateway) {
        String prompt;
        if (agentCode != null && agentCode.startsWith("xkpt_")) {
            prompt = XkptPromptCatalog.promptFor(agentCode);
        } else {
            prompt = SxpgPromptCatalog.promptFor(agentCode);
        }
        return new GenericPromptAgent(agentCode, prompt, gateway);
    }
}
