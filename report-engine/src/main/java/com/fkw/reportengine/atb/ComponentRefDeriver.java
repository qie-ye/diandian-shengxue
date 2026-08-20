package com.fkw.reportengine.atb;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * ComponentRef 派生器 — 树 → t_atb_component_ref 扁平引用行（数据库设计 §5.5）。
 *
 * <p>纯派生数据：save 重建 version_id IS NULL 行；publish 插入版本行；任何时刻可从 content 重建。
 * <p>行结构：{nodeId, componentCode, agentCode}——template_id / template_version_id 由调用方（Service）补。
 */
public class ComponentRefDeriver {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 一行引用（template_id / template_version_id 由 Service 落库时填充） */
    public record Ref(String nodeId, String componentCode, String agentCode) {}

    /**
     * 从模板树提取全部引用行（深度遍历，保持树顺序）。
     *
     * @param contentTree Component Tree JSON 字符串
     * @return 引用行列表；树非法返回空列表（调用方按硬错误处理，本类不二跳）
     */
    public List<Ref> derive(String contentTree) {
        List<Ref> refs = new ArrayList<>();
        try {
            JsonNode root = MAPPER.readTree(contentTree);
            collect(root, refs);
        } catch (Exception ignored) {
            // 树 JSON 非法：调用方（save 硬校验）已拦截；派生器零输出防御
        }
        return refs;
    }

    private void collect(JsonNode node, List<Ref> refs) {
        if (node == null || !node.isObject()) {
            return;
        }
        // page 根节点无 componentCode，仅作容器
        String code = node.path("componentCode").asText(null);
        if (code != null && !code.isBlank()) {
            String nodeId = node.path("id").asText(null);
            JsonNode ds = node.path("dataSource");
            String agentCode = (ds.isObject() && "agent".equals(ds.path("type").asText()))
                    ? ds.path("agentCode").asText(null) : null;
            refs.add(new Ref(nodeId, code, agentCode));
        }
        JsonNode children = node.path("children");
        if (children.isArray()) {
            for (JsonNode child : children) {
                collect(child, refs);
            }
        }
    }
}
