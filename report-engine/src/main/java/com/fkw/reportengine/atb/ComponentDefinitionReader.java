package com.fkw.reportengine.atb;

import java.util.Map;

/**
 * ATB 组件定义查询接口 — 校验器/派生器对 t_atb_component_definition 的最小依赖。
 *
 * <p>生产实现查 DB（B203 接入）；单测用内存实现。按接口编程保证校验器可脱离 Spring/DB 独立测试。
 */
public interface ComponentDefinitionReader {

    /**
     * 按编码取已发布组件的 payload。
     *
     * @return componentCode → payload JSON 字符串；不存在或未发布返回 null
     */
    String findPublishedPayload(String componentCode);

    /**
     * 组件是否存在（任意状态）。
     *
     * @return payload（任意状态）；不存在返回 null
     */
    String findAnyPayload(String componentCode);

    /** agent 契约查询：agentCode → output_schema JSON（null = 未声明，合法态） */
    Map<String, String> agentOutputSchemas();

    /** agent 是否存在于 t_agent_prompt（任意状态均算存在——存在性即可用性，对齐 AgentRegistry 语义） */
    boolean agentExists(String agentCode);
}
