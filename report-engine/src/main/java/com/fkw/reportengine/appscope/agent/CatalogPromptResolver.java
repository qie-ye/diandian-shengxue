package com.fkw.reportengine.appscope.agent;

/**
 * Catalog 常量提示词兜底解析器 — 按 agentCode 前缀路由到对应 Catalog。
 *
 * <p>V37 后 Catalog 常量冻结为兜底（实施计划拍板 #1/#2）：DB 无发布版或 DB 异常时，
 * PromptResolver 回退本类，保证提示词存储故障不影响报告任务。
 *
 * <p>路由规则（配置数据，非业务分支）：{@code sxpg_} → 升学评估、{@code dysx_} → 多元升学、
 * {@code xkpt_} → 选科沙盘、{@code xqzd_} → 学情诊断；未知前缀回退 SxpgPromptCatalog（返回 null）。
 */
public final class CatalogPromptResolver {

    private CatalogPromptResolver() {}

    /**
     * 取 agentCode 对应提示词（含各 Catalog 自身的全局约束拼接逻辑）。
     * 未知 code 返回 null。
     */
    public static String promptFor(String agentCode) {
        if (agentCode == null) return null;
        if (agentCode.startsWith("sxpg_")) return SxpgPromptCatalog.promptFor(agentCode);
        if (agentCode.startsWith("dysx_")) return DysxPromptCatalog.promptFor(agentCode);
        if (agentCode.startsWith("xkpt_")) return XkptPromptCatalog.promptFor(agentCode);
        if (agentCode.startsWith("xqzd_")) return XqzdPromptCatalog.promptFor(agentCode);
        return null;
    }
}
