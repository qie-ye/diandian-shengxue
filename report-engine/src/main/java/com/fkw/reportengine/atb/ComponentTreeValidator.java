package com.fkw.reportengine.atb;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Component Tree 校验器（Schema 规范 §八 / §十二）。
 *
 * <p>级别：
 * <ul>
 *   <li><b>硬（拒绝保存）</b>：JSON 可解析 / 根=page / componentCode 存在且已发布 / id 唯一 /
 *       深度≤32 / 节点≤500 / container 与 allowedChildren / agentCode 存在 / 同 agentCode 节点编排参数一致；</li>
 *   <li><b>软（标红可存，发布拒发）</b>：propsSchema / styleSchema / dataSource 路径 / static 值类型；</li>
 *   <li><b>WARN</b>：context 绑定未核验 / output_schema 未声明。</li>
 * </ul>
 */
@Component
public class ComponentTreeValidator {

    /** 节点数上限 */
    static final int MAX_NODES = 500;
    /** 树深度上限（page 为第 0 层） */
    static final int MAX_DEPTH = 32;
    /** 组件编码格式 */
    private static final Pattern CODE_PATTERN = Pattern.compile("^[a-z][a-z0-9_]*$");
    /** 节点 id 格式（nanoid12，字母数字） */
    private static final Pattern NODE_ID_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{8,16}$");

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ComponentDefinitionReader reader;
    private final ComponentSchemaValidator schemaValidator = new ComponentSchemaValidator();

    public ComponentTreeValidator(ComponentDefinitionReader reader) {
        this.reader = reader;
    }

    /**
     * 校验模板树。
     *
     * @param contentTree Component Tree JSON 字符串（page 根 + 组件实例树）
     */
    public AtbValidation validate(String contentTree) {
        List<AtbValidation.Issue> issues = new ArrayList<>();
        JsonNode root;
        try {
            root = MAPPER.readTree(contentTree);
        } catch (Exception e) {
            return AtbValidation.of(new AtbValidation.Issue(AtbValidation.Level.HARD, null, null,
                    "content", "TREE_JSON_INVALID", "模板树 JSON 解析失败: " + e.getMessage()));
        }
        if (root == null || !root.isObject() || !"page".equals(root.path("type").asText())) {
            issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, null, null,
                    "content", "TREE_ROOT_INVALID", "根节点必须且唯一 type=page"));
            return new AtbValidation(issues);
        }
        Ctx ctx = new Ctx();
        ctx.count++; // page 自身计入节点数
        JsonNode children = root.path("children");
        if (children.isArray()) {
            for (JsonNode child : children) {
                walk(child, 1, issues, ctx);
            }
        }
        if (ctx.count > MAX_NODES) {
            issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, null, null,
                    "content", "TREE_NODE_LIMIT", "节点数超过上限 " + MAX_NODES + "（当前 " + ctx.count + "）"));
        }
        return new AtbValidation(issues);
    }

    /** 校验上下文：节点 id 查重 + 节点计数 + 同 agentCode 编排参数指纹（跨节点互查） */
    private static final class Ctx {
        final Set<String> seenIds = new HashSet<>();
        final Map<String, String> agentFingerprints = new HashMap<>();
        int count = 0;
    }

    private void walk(JsonNode node, int depth, List<AtbValidation.Issue> issues, Ctx ctx) {
        if (node == null || node.isNull()) {
            return;
        }
        ctx.count++;
        if (ctx.count > MAX_NODES) {
            return; // 超限已在主流程报告，避免长树慢遍历
        }
        if (depth > MAX_DEPTH) {
            issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, null, null,
                    "content", "TREE_DEPTH_LIMIT", "树深度超过上限 " + MAX_DEPTH));
            return;
        }
        if (!node.isObject()) {
            issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, null, null,
                    "content", "TREE_NODE_INVALID", "子节点必须是对象"));
            return;
        }
        String nodeId = node.path("id").asText(null);
        String code = node.path("componentCode").asText(null);

        // --- id 唯一性（硬） ---
        if (nodeId == null || nodeId.isBlank() || !NODE_ID_PATTERN.matcher(nodeId).matches()) {
            issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, nodeId, code,
                    "id", "TREE_NODE_ID_INVALID", "节点 id 非法（需 8-16 位字母数字，nanoid12 规范）"));
        } else if (!ctx.seenIds.add(nodeId)) {
            issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, nodeId, code,
                    "id", "TREE_NODE_ID_DUP", "节点 id 重复: " + nodeId));
        }

        // --- componentCode 存在且已发布（硬） ---
        if (code == null || !CODE_PATTERN.matcher(code).matches()) {
            issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, nodeId, code,
                    "componentCode", "TREE_COMPONENT_CODE_INVALID", "componentCode 缺失或格式非法"));
            return;
        }
        String published = reader.findPublishedPayload(code);
        if (published == null) {
            String any = reader.findAnyPayload(code);
            issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, nodeId, code,
                    "componentCode", any != null ? "TREE_COMPONENT_UNPUBLISHED" : "TREE_COMPONENT_NOT_FOUND",
                    any != null ? "组件未发布（status≠1）" : "组件不存在"));
            return;
        }

        JsonNode def;
        try {
            def = MAPPER.readTree(published);
        } catch (Exception e) {
            issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, nodeId, code,
                    "componentCode", "TREE_COMPONENT_PAYLOAD_INVALID", "组件 payload 解析失败"));
            return;
        }

        boolean container = def.path("container").asBoolean(false);
        JsonNode allowed = def.path("allowedChildren");

        // --- container 与 children（硬） ---
        JsonNode children = node.path("children");
        if (!children.isMissingNode() && !children.isNull() && !children.isArray()) {
            issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, nodeId, code,
                    "children", "TREE_CHILDREN_INVALID", "children 必须为数组"));
        } else if (children.isArray() && !children.isEmpty() && !container) {
            issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, nodeId, code,
                    "children", "TREE_NOT_CONTAINER", "非容器组件不允许有 children"));
        }

        // --- props / style / dataSource（软） ---
        validateProps(node, def, nodeId, code, issues);
        validateStyle(node, def, nodeId, code, issues);
        validateDataSource(node, def, nodeId, code, issues, ctx);

        // --- 递归子节点 ---
        if (children.isArray()) {
            for (JsonNode child : children) {
                if (child != null && !child.isNull()) {
                    checkAllowed(child, allowed, nodeId, code, issues);
                    walk(child, depth + 1, issues, ctx);
                }
            }
        }
    }

    /** allowedChildren 白名单检查（硬） */
    private void checkAllowed(JsonNode child, JsonNode allowed, String parentId, String parentCode,
                              List<AtbValidation.Issue> issues) {
        if (allowed == null || !allowed.isArray()) {
            return; // 未声明白名单 = 不限制（宽容处理，种子组件均声明）
        }
        String childCode = child.path("componentCode").asText("");
        boolean pass = false;
        for (JsonNode a : allowed) {
            String rule = a.asText();
            if ("*".equals(rule) || rule.equals(childCode)) {
                pass = true;
                break;
            }
            // category 通配：allowedChildren 元素为 category 名（如 "basic"）时按 category 放行
            if (rule.equals(childCategory(childCode))) {
                pass = true;
                break;
            }
        }
        if (!pass) {
            issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, child.path("id").asText(null),
                    childCode, "children", "TREE_CHILD_NOT_ALLOWED",
                    "子组件 " + childCode + " 不在 " + parentCode + " 的 allowedChildren 白名单"));
        }
    }

    private String childCategory(String code) {
        String payload = reader.findPublishedPayload(code);
        if (payload == null) {
            return null;
        }
        try {
            return MAPPER.readTree(payload).path("category").asText(null);
        } catch (Exception e) {
            return null;
        }
    }

    /** props 软校验：required / 类型 / 枚举（对照组件 propsSchema） */
    private void validateProps(JsonNode node, JsonNode def, String nodeId, String code,
                               List<AtbValidation.Issue> issues) {
        JsonNode schema = def.path("propsSchema");
        JsonNode props = node.path("props");
        validateAgainstSchema(props, schema, nodeId, code, "props", issues);
    }

    /** style 软校验：只允许 styleSchema 声明过的槽位（Schema 规范 §七） */
    private void validateStyle(JsonNode node, JsonNode def, String nodeId, String code,
                               List<AtbValidation.Issue> issues) {
        JsonNode styleSchemaProps = def.path("styleSchema").path("properties");
        JsonNode style = node.path("style");
        if (style == null || !style.isObject()) {
            return;
        }
        java.util.Iterator<String> fields = style.fieldNames();
        while (fields.hasNext()) {
            String slot = fields.next();
            if (!styleSchemaProps.has(slot)) {
                issues.add(new AtbValidation.Issue(AtbValidation.Level.SOFT, nodeId, code,
                        "style." + slot, "STYLE_SLOT_UNDECLARED",
                        "样式槽位未在组件 styleSchema 声明: " + slot));
            } else {
                // 枚举值校验
                JsonNode enumNode = styleSchemaProps.path(slot).path("enum");
                if (enumNode.isArray() && !enumNode.isEmpty()) {
                    String v = style.path(slot).asText();
                    boolean hit = false;
                    for (JsonNode e : enumNode) {
                        if (e.asText().equals(v)) {
                            hit = true;
                            break;
                        }
                    }
                    if (!hit) {
                        issues.add(new AtbValidation.Issue(AtbValidation.Level.SOFT, nodeId, code,
                                "style." + slot, "STYLE_ENUM_INVALID",
                                "样式槽位值不在枚举内: " + v));
                    }
                }
            }
        }
    }

    /** dataSource 校验（Schema 规范 §6.3 绑定校验表） */
    private void validateDataSource(JsonNode node, JsonNode def, String nodeId, String code,
                                    List<AtbValidation.Issue> issues, Ctx ctx) {
        JsonNode ds = node.path("dataSource");
        if (ds == null || ds.isMissingNode() || ds.isNull()) {
            return; // 无绑定 = 纯静态组件，合法
        }
        if (!ds.isObject()) {
            issues.add(new AtbValidation.Issue(AtbValidation.Level.SOFT, nodeId, code,
                    "dataSource", "BIND_TYPE_INVALID", "dataSource 必须为对象"));
            return;
        }
        String type = ds.path("type").asText("");
        switch (type) {
            case "static" -> {
                if (!ds.has("value")) {
                    issues.add(new AtbValidation.Issue(AtbValidation.Level.SOFT, nodeId, code,
                            "dataSource.value", "BIND_STATIC_MISSING_VALUE", "static 绑定缺少 value"));
                }
            }
            case "context" -> {
                String path = ds.path("path").asText("");
                if (path.isBlank()) {
                    issues.add(new AtbValidation.Issue(AtbValidation.Level.SOFT, nodeId, code,
                            "dataSource.path", "BIND_PATH_EMPTY", "context 绑定缺少 path"));
                } else if (!ComponentPath.isValid(path)) {
                    issues.add(new AtbValidation.Issue(AtbValidation.Level.SOFT, nodeId, code,
                            "dataSource.path", "BIND_PATH_ILLEGAL", "路径语法非法（禁 $ ? *）: " + path));
                } else {
                    // 轨2-3 context 强校验（拍板 Q4）：path 按 context 契约解析，不可解析 = HARD 拒存
                    try {
                        if (!resolveSchemaPath(MAPPER.readTree(ContextContract.SCHEMA), path)) {
                            issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, nodeId, code,
                                    "dataSource.path", "CONTEXT_PATH_UNRESOLVABLE",
                                    "context 路径无法按契约解析: " + path));
                        }
                    } catch (Exception e) {
                        issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, nodeId, code,
                                "dataSource.path", "CONTEXT_SCHEMA_INVALID",
                                "context 契约解析失败: " + path));
                    }
                }
            }
            case "agent" -> {
                String agentCode = ds.path("agentCode").asText("");
                if (agentCode.isBlank()) {
                    issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, nodeId, code,
                            "dataSource.agentCode", "BIND_AGENT_CODE_EMPTY", "agent 绑定缺少 agentCode"));
                    return;
                }
                if (!reader.agentExists(agentCode)) {
                    // 硬错误：防脏引用（§6.3）
                    issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, nodeId, code,
                            "dataSource.agentCode", "BIND_AGENT_NOT_FOUND",
                            "智能体不存在: " + agentCode));
                    return;
                }
                // 同 agentCode 配置一致性（硬）：timeoutSeconds/fallback 冲突
                checkAgentConsistency(agentCode, ds, nodeId, code, issues, ctx);
                String path = ds.path("path").asText("");
                if (!ComponentPath.isValid(path)) {
                    issues.add(new AtbValidation.Issue(AtbValidation.Level.SOFT, nodeId, code,
                            "dataSource.path", "BIND_PATH_ILLEGAL", "路径语法非法（禁 $ ? *）: " + path));
                    return;
                }
                String outputSchema = reader.agentOutputSchemas().get(agentCode);
                if (outputSchema == null) {
                    issues.add(new AtbValidation.Issue(AtbValidation.Level.WARN, nodeId, code,
                            "dataSource.agentCode", "BIND_SCHEMA_UNDECLARED",
                            "智能体未声明 output_schema，跳过路径校验（D01 分批种子后自动升级）"));
                } else {
                    checkPathAgainstSchema(outputSchema, path, nodeId, code, issues);
                }
            }
            case "merge" -> {
                // T5-3 多源绑定：sources[] 每个子源类型合法 + 必填字段（context.path / agent.agentCode / static.value）
                JsonNode sources = ds.path("sources");
                if (!sources.isArray() || sources.isEmpty()) {
                    issues.add(new AtbValidation.Issue(AtbValidation.Level.SOFT, nodeId, code,
                            "dataSource.sources", "BIND_MERGE_SOURCES_EMPTY", "merge 绑定缺少 sources[]"));
                    return;
                }
                int i = 0;
                for (JsonNode sub : sources) {
                    if (sub == null || !sub.isObject()) {
                        issues.add(new AtbValidation.Issue(AtbValidation.Level.SOFT, nodeId, code,
                                "dataSource.sources[" + i + "]", "BIND_MERGE_SUB_INVALID", "merge 子源必须为对象"));
                        i++;
                        continue;
                    }
                    String subType = sub.path("type").asText("");
                    switch (subType) {
                        case "static" -> { if (!sub.has("value")) issues.add(new AtbValidation.Issue(
                                AtbValidation.Level.SOFT, nodeId, code, "dataSource.sources[" + i + "].value",
                                "BIND_MERGE_SUB_MISSING_VALUE", "merge 子源 static 缺少 value")); }
                        case "context" -> { if (sub.path("path").asText("").isBlank()) issues.add(new AtbValidation.Issue(
                                AtbValidation.Level.SOFT, nodeId, code, "dataSource.sources[" + i + "].path",
                                "BIND_MERGE_SUB_MISSING_PATH", "merge 子源 context 缺少 path")); }
                        case "agent" -> { if (sub.path("agentCode").asText("").isBlank()) issues.add(new AtbValidation.Issue(
                                AtbValidation.Level.SOFT, nodeId, code, "dataSource.sources[" + i + "].agentCode",
                                "BIND_MERGE_SUB_MISSING_AGENT", "merge 子源 agent 缺少 agentCode")); }
                        default -> issues.add(new AtbValidation.Issue(AtbValidation.Level.SOFT, nodeId, code,
                                "dataSource.sources[" + i + "].type", "BIND_MERGE_SUB_TYPE_INVALID",
                                "merge 子源类型非法: " + subType + "（static/context/agent）"));
                    }
                    i++;
                }
            }
            default -> issues.add(new AtbValidation.Issue(AtbValidation.Level.SOFT, nodeId, code,
                    "dataSource.type", "BIND_TYPE_INVALID", "绑定类型非法: " + type + "（static/context/agent/merge）"));
        }
    }

    /** 同 agentCode 多节点编排参数一致性（硬，Schema 规范 §6.4）——指纹存 Ctx，单次 validate 内跨节点互查 */
    private void checkAgentConsistency(String agentCode, JsonNode ds, String nodeId, String code,
                                       List<AtbValidation.Issue> issues, Ctx ctx) {
        // 注意：validator 实例不跨请求复用（Spring prototype 或每次 new）；
        // 但同一次 validate() 内多个节点必须互查 → 指纹存 Ctx
        String timeout = ds.has("timeoutSeconds") ? ds.path("timeoutSeconds").asText() : "";
        String fallback = ds.has("fallback") ? ds.path("fallback").asText() : "";
        String fingerprint = "t=" + timeout + ",f=" + fallback;
        String prev = ctx.agentFingerprints.put(agentCode, fingerprint);
        if (prev != null && !prev.equals(fingerprint)) {
            issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, nodeId, code,
                    "dataSource.agentCode", "BIND_AGENT_CONFLICT",
                    "同一 agentCode(" + agentCode + ") 节点编排参数不一致: [" + prev + "] vs [" + fingerprint + "]"));
        }
    }

    /** path 按 output_schema 逐段解析（§6.3：不可解析 = SOFT） */
    private void checkPathAgainstSchema(String outputSchema, String path, String nodeId, String code,
                                        List<AtbValidation.Issue> issues) {
        if (path == null || path.isBlank()) {
            return; // 空路径 = 绑定整包输出，合法
        }
        try {
            if (!resolveSchemaPath(MAPPER.readTree(outputSchema), path)) {
                unresolvablePath(path, nodeId, code, issues);
            }
        } catch (Exception e) {
            unresolvablePath(path, nodeId, code, issues);
        }
    }

    /** 按 JSON Schema 逐段解析 path（支持数组 [n] + properties）；可解析返回 true（agent/context 契约共用） */
    static boolean resolveSchemaPath(JsonNode schemaNode, String path) {
        if (schemaNode == null || path == null || path.isBlank()) {
            return true;
        }
        JsonNode cur = schemaNode;
        int i = 0, n = path.length();
        while (i < n) {
            if (path.charAt(i) == '.') {
                i++;
                continue;
            }
            if (i < n && path.charAt(i) == '[') {
                int close = path.indexOf(']', i);
                if (close < 0 || !cur.path("type").asText("").equals("array")) {
                    return false;
                }
                cur = cur.path("items");
                i = close + 1;
            } else {
                int j = i;
                while (j < n && path.charAt(j) != '.' && path.charAt(j) != '[') j++;
                String key = path.substring(i, j);
                JsonNode props = cur.path("properties");
                if (!props.has(key)) {
                    return false;
                }
                cur = props.path(key);
                i = j;
            }
        }
        return true;
    }

    private void unresolvablePath(String path, String nodeId, String code, List<AtbValidation.Issue> issues) {
        issues.add(new AtbValidation.Issue(AtbValidation.Level.SOFT, nodeId, code,
                "dataSource.path", "BIND_PATH_UNRESOLVABLE",
                "路径无法按 output_schema 解析: " + path));
    }

    /** props 对照 schema 的软校验（required / enum / 类型宽松匹配） */
    private void validateAgainstSchema(JsonNode value, JsonNode schema, String nodeId, String code,
                                       String field, List<AtbValidation.Issue> issues) {
        if (schema == null || !schema.isObject()) {
            return;
        }
        JsonNode properties = schema.path("properties");
        JsonNode required = schema.path("required");
        // required 检查
        if (required.isArray()) {
            for (JsonNode r : required) {
                String rk = r.asText();
                if (value == null || !value.has(rk) || value.path(rk).isNull()) {
                    issues.add(new AtbValidation.Issue(AtbValidation.Level.SOFT, nodeId, code,
                            field + "." + rk, "PROP_REQUIRED_MISSING", "缺少必填属性: " + rk));
                }
            }
        }
        if (value == null || !value.isObject()) {
            return;
        }
        // 逐属性类型/枚举
        java.util.Iterator<String> fields = value.fieldNames();
        while (fields.hasNext()) {
            String k = fields.next();
            JsonNode propSchema = properties.path(k);
            if (propSchema.isMissingNode()) {
                continue; // schema 未声明 = 不校验（宽容；方言白名单已挡未知关键字）
            }
            JsonNode v = value.path(k);
            String expected = propSchema.path("type").asText("");
            boolean typeOk = switch (expected) {
                case "string" -> v.isTextual();
                case "number" -> v.isNumber();
                case "boolean" -> v.isBoolean();
                case "enum" -> true; // enum 值可为任意 JSON 标量（数字/字符串/布尔），由下方枚举命中检查判定
                case "object" -> v.isObject();
                case "array" -> v.isArray();
                default -> true;
            };
            if (!typeOk) {
                issues.add(new AtbValidation.Issue(AtbValidation.Level.SOFT, nodeId, code,
                        field + "." + k, "PROP_TYPE_MISMATCH",
                        "属性类型不符: " + k + " 期望 " + expected));
            }
            JsonNode enumNode = propSchema.path("enum");
            if (enumNode.isArray() && !enumNode.isEmpty() && v.isValueNode()) {
                boolean hit = false;
                for (JsonNode e : enumNode) {
                    if (e.asText().equals(v.asText())) {
                        hit = true;
                        break;
                    }
                }
                if (!hit) {
                    issues.add(new AtbValidation.Issue(AtbValidation.Level.SOFT, nodeId, code,
                            field + "." + k, "PROP_ENUM_INVALID",
                            "属性值不在枚举内: " + k + "=" + v.asText()));
                }
            }
            // maxLength
            int maxLength = propSchema.path("maxLength").asInt(-1);
            if (maxLength > 0 && v.isTextual() && v.asText().length() > maxLength) {
                issues.add(new AtbValidation.Issue(AtbValidation.Level.SOFT, nodeId, code,
                        field + "." + k, "PROP_TOO_LONG",
                        "属性超长: " + k + "（max " + maxLength + "）"));
            }
        }
    }
}
