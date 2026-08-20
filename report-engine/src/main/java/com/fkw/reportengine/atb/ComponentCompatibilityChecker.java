package com.fkw.reportengine.atb;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 组件变更兼容性检查器（Schema 规范 §10.2）— 组件 publish 门禁的核心。
 *
 * <table>
 *   <tr><th>变更类型</th><th>判定</th></tr>
 *   <tr><td>新增可选属性 / 新增非必填绑定</td><td>兼容（PASS）</td></tr>
 *   <tr><td>收紧（可选→必填）/ 类型收窄 / 枚举删值</td><td>破坏性（FAIL 拒发）</td></tr>
 *   <tr><td>删除属性 / dataSchema required 增加</td><td>破坏性（FAIL 拒发）</td></tr>
 *   <tr><td>仅改 template/描述/图标</td><td>兼容（PASS，出 WARN 提示视觉影响半径）</td></tr>
 * </table>
 */
public class ComponentCompatibilityChecker {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 检查结果：通过与否 + 明细（FAIL 项 = 破坏性变更） */
    public record Result(boolean compatible, List<Issue> issues, boolean visualChange) {
        public record Issue(String type, String message) {}
    }

    /**
     * 对比新旧组件 payload。
     *
     * @param oldPayload 当前发布版 payload
     * @param newPayload 待发布 payload
     */
    public Result check(String oldPayload, String newPayload) {
        List<Result.Issue> issues = new ArrayList<>();
        try {
            JsonNode oldDef = MAPPER.readTree(oldPayload);
            JsonNode newDef = MAPPER.readTree(newPayload);
            checkPropsSchema(oldDef.path("propsSchema"), newDef.path("propsSchema"), issues);
            checkDataSchema(oldDef.path("dataSchema"), newDef.path("dataSchema"), issues);
        } catch (Exception e) {
            issues.add(new Result.Issue("PAYLOAD_INVALID", "payload 解析失败: " + e.getMessage()));
        }
        boolean visualChange = isVisualOnlyChange(oldPayload, newPayload);
        return new Result(issues.isEmpty(), issues, visualChange);
    }

    // ========== propsSchema 兼容性 ==========

    private void checkPropsSchema(JsonNode oldSchema, JsonNode newSchema, List<Result.Issue> issues) {
        if (oldSchema.isMissingNode() || oldSchema.isNull()) {
            return; // 旧无契约 → 新有契约视为新增，兼容
        }
        if (newSchema.isMissingNode() || newSchema.isNull()) {
            issues.add(new Result.Issue("PROPS_REMOVED", "删除了 propsSchema（契约整体移除为破坏性变更）"));
            return;
        }
        JsonNode oldProps = oldSchema.path("properties");
        JsonNode newProps = newSchema.path("properties");
        Set<String> oldKeys = fieldNames(oldProps);
        Set<String> newKeys = fieldNames(newProps);

        // 1. 删除属性 = 破坏性
        for (String k : oldKeys) {
            if (!newKeys.contains(k)) {
                issues.add(new Result.Issue("PROP_REMOVED", "删除了属性: " + k));
            }
        }
        // 2. 保留属性：类型收窄 / 必填收紧 / 枚举删值
        for (String k : oldKeys) {
            if (!newKeys.contains(k)) {
                continue;
            }
            JsonNode o = oldProps.path(k);
            JsonNode n = newProps.path(k);
            // 类型收窄：旧 string/number → 新具体类型为兼容；旧任意 → 新有类型约束为收窄
            if (o.has("type") && !n.has("type")) {
                issues.add(new Result.Issue("PROP_TYPE_NARROWED", "属性 " + k + " 移除了类型约束（放宽），可能破坏依赖旧契约的模板"));
            }
            if (o.has("type") && n.has("type") && !o.path("type").asText().equals(n.path("type").asText())) {
                issues.add(new Result.Issue("PROP_TYPE_NARROWED", "属性 " + k + " 类型变更: " + o.path("type").asText()
                        + " → " + n.path("type").asText()));
            }
            // 枚举删值
            Set<String> oldEnum = enumValues(o.path("enum"));
            Set<String> newEnum = enumValues(n.path("enum"));
            if (!oldEnum.isEmpty() && !newEnum.isEmpty()) {
                for (String v : oldEnum) {
                    if (!newEnum.contains(v)) {
                        issues.add(new Result.Issue("ENUM_VALUE_REMOVED", "属性 " + k + " 枚举删值: " + v));
                    }
                }
            }
        }
        // 3. 必填收紧：旧非必填 → 新必填 = 破坏性（optional→required）
        Set<String> oldRequired = requiredSet(oldSchema);
        Set<String> newRequired = requiredSet(newSchema);
        for (String k : newRequired) {
            if (!oldRequired.contains(k) && oldKeys.contains(k)) {
                issues.add(new Result.Issue("PROP_REQUIRED_TIGHTENED", "属性 " + k + " 由可选收紧为必填"));
            }
        }
    }

    // ========== dataSchema 兼容性 ==========

    private void checkDataSchema(JsonNode oldSchema, JsonNode newSchema, List<Result.Issue> issues) {
        if (oldSchema.isMissingNode() || oldSchema.isNull()) {
            return; // 旧无数据契约 → 新有 = 新增，兼容
        }
        if (newSchema.isMissingNode() || newSchema.isNull()) {
            issues.add(new Result.Issue("DATA_SCHEMA_REMOVED", "删除了 dataSchema（数据契约整体移除为破坏性变更）"));
            return;
        }
        // 根类型变更 = 破坏性（组件消费的数据结构完全不同）
        String oldType = oldSchema.path("type").asText("null");
        String newType = newSchema.path("type").asText("null");
        if (!oldType.equals(newType)) {
            issues.add(new Result.Issue("DATA_TYPE_CHANGED", "dataSchema 根类型变更: " + oldType + " → " + newType));
        }
        // required 增加 = 破坏性
        Set<String> oldReq = requiredSet(oldSchema);
        Set<String> newReq = requiredSet(newSchema);
        for (String k : newReq) {
            if (!oldReq.contains(k)) {
                issues.add(new Result.Issue("DATA_REQUIRED_ADDED", "dataSchema 新增必填字段: " + k));
            }
        }
        // 属性删除 = 破坏性（组件依赖该字段渲染）
        Set<String> oldProps = fieldNames(oldSchema.path("properties"));
        Set<String> newProps = fieldNames(newSchema.path("properties"));
        for (String k : oldProps) {
            if (!newProps.contains(k)) {
                issues.add(new Result.Issue("DATA_PROP_REMOVED", "dataSchema 删除了字段: " + k));
            }
        }
    }

    // ========== 视觉变更（WARN 提示） ==========

    /** 仅改 template/描述/图标 → 视觉影响提示（不影响兼容判定） */
    private boolean isVisualOnlyChange(String oldPayload, String newPayload) {
        try {
            JsonNode o = MAPPER.readTree(oldPayload);
            JsonNode n = MAPPER.readTree(newPayload);
            return !safeText(o.path("template")).equals(safeText(n.path("template")))
                    || !safeText(o.path("description")).equals(safeText(n.path("description")))
                    || !safeText(o.path("icon")).equals(safeText(n.path("icon")));
        } catch (Exception e) {
            return false;
        }
    }

    private String safeText(JsonNode n) {
        return n.isMissingNode() || n.isNull() ? "" : n.asText();
    }

    private static Set<String> fieldNames(JsonNode props) {
        Set<String> set = new HashSet<>();
        if (props != null && props.isObject()) {
            props.fieldNames().forEachRemaining(set::add);
        }
        return set;
    }

    private static Set<String> requiredSet(JsonNode schema) {
        Set<String> set = new HashSet<>();
        JsonNode r = schema.path("required");
        if (r.isArray()) {
            r.forEach(n -> set.add(n.asText()));
        }
        return set;
    }

    private static Set<String> enumValues(JsonNode enumNode) {
        Set<String> set = new HashSet<>();
        if (enumNode.isArray()) {
            enumNode.forEach(n -> set.add(n.asText()));
        }
        return set;
    }
}
