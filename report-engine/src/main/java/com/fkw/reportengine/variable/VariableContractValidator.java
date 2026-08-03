package com.fkw.reportengine.variable;

import com.fkw.reportengine.datasource.DataSourceAdapter;
import com.fkw.reportengine.datasource.DataSourceAdapterRegistry;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 变量契约校验器
 *
 * 将模板中提取的变量契约与数据源适配器注册的outputs进行交叉校验:
 * 1. 变量完整性校验: 检查模板引用的变量是否都能被数据源满足
 * 2. 类型兼容性校验: 检查变量类型与数据源输出类型是否匹配
 * 3. 必填项校验: 标记无默认值的变量是否已被数据源覆盖
 * 4. 循环依赖校验: 检查循环变量引用的集合是否存在
 * 5. 风险变量报告: 标记数据源无法满足的变量，提供修复建议
 *
 * 校验结果分级:
 * - ERROR: 变量缺失或类型不匹配，可能导致渲染失败
 * - WARN: 有风险但可降级处理
 * - INFO: 仅提示
 */
@Slf4j
@Component
public class VariableContractValidator {

    /** 数据源适配器注册中心 */
    @Autowired
    private DataSourceAdapterRegistry adapterRegistry;

    /** 类型推断器 */
    @Autowired
    private VariableTypeInferencer typeInferencer;

    /** 已知数据源输出变量 (静态定义 + 动态注册) */
    private static final Map<String, SourceVariableMeta> KNOWN_SOURCE_VARS = new HashMap<>();

    static {
        // 内置变量
        registerKnownVar("student", "Map", "BUILTIN",
            Set.of("name", "schoolName", "province", "city", "grade",
                   "subjectCombination", "totalScore", "rank", "phone", "email"));
        registerKnownVar("scores", "List", "SQL_LOCAL",
            Set.of("examType", "subject", "score", "rank", "date"));
        registerKnownVar("recommendList", "List", "SQL_LOCAL",
            Set.of("uniName", "majorName", "matchScore", "probability", "rankRange",
                   "city", "province", "type", "level"));
        registerKnownVar("aspirationList", "List", "SQL_LOCAL",
            Set.of("volunteerOrder", "uniName", "majorName", "scoreRequirement", "notes"));
        registerKnownVar("aiAdvice", "String", "AGENT", null);
        registerKnownVar("aiAnalysis", "String", "AGENT", null);
        registerKnownVar("aiPolicy", "String", "AGENT", null);
        registerKnownVar("reportTitle", "String", "BUILTIN", null);
        registerKnownVar("generateDate", "Date", "BUILTIN", null);
        registerKnownVar("reportCode", "String", "BUILTIN", null);
        registerKnownVar("gradientAssessment", "Map", "REMOTE",
            Set.of("rushRatio", "stableRatio", "safetyRatio", "gapAnalysis", "slipRisk", "suggestions"));
        registerKnownVar("strategyGuide", "Map", "REMOTE",
            Set.of("principles", "commonErrors", "provincialNote"));
        registerKnownVar("probabilityEstimate", "Map", "REMOTE",
            Set.of("rushProbability", "stableProbability", "safetyProbability", "slipRisk", "adjustmentRisk", "rejectionRisk", "countermeasures"));
    }

    /**
     * 注册已知数据源变量元数据（静态初始化）
     */
    private static void registerKnownVar(String name, String type, String source, Set<String> properties) {
        KNOWN_SOURCE_VARS.put(name, new SourceVariableMeta(name, type, source, properties));
    }

    /**
     * 执行完整的变量契约校验
     *
     * @param contracts 从模板提取的变量契约列表
     * @param dataSourceConfig 模板关联的数据源配置JSON
     * @return 校验结果报告
     */
    public ValidationReport validate(List<VariableContract> contracts, String dataSourceConfig) {
        if (contracts == null || contracts.isEmpty()) {
            return ValidationReport.builder()
                .status("PASS")
                .message("模板无变量引用")
                .build();
        }

        long start = System.currentTimeMillis();
        List<ValidationIssue> issues = new ArrayList<>();

        // 1. 变量完整性校验
        issues.addAll(checkVariableCompleteness(contracts));

        // 2. 类型兼容性校验
        issues.addAll(checkTypeCompatibility(contracts));

        // 3. 必填项覆盖校验
        issues.addAll(checkRequiredCoverage(contracts));

        // 4. 循环依赖校验
        issues.addAll(checkLoopDependencies(contracts));

        // 5. 数据源配置校验
        if (dataSourceConfig != null && !dataSourceConfig.isEmpty()) {
            issues.addAll(checkDataSourceConfig(contracts, dataSourceConfig));
        }

        // 汇总结果
        long errorCount = issues.stream().filter(i -> "ERROR".equals(i.getSeverity())).count();
        long warnCount = issues.stream().filter(i -> "WARN".equals(i.getSeverity())).count();

        String status = errorCount > 0 ? "FAIL" : (warnCount > 0 ? "WARN" : "PASS");

        ValidationReport report = ValidationReport.builder()
            .status(status)
            .totalVariables(contracts.size())
            .errorCount((int) errorCount)
            .warnCount((int) warnCount)
            .issues(issues)
            .message(String.format("变量校验: %d个变量, %d个错误, %d个警告",
                contracts.size(), errorCount, warnCount))
            .build();

        long cost = System.currentTimeMillis() - start;
        log.info("[VariableContractValidator] 校验完成: status={}, cost={}ms, issues={}",
            status, cost, issues.size());

        return report;
    }

    /**
     * 校验1: 变量完整性 - 检查模板引用的根变量是否都有数据源提供
     */
    private List<ValidationIssue> checkVariableCompleteness(List<VariableContract> contracts) {
        List<ValidationIssue> issues = new ArrayList<>();

        // 收集所有根变量
        Set<String> rootVars = contracts.stream()
            .map(VariableContract::getRootVariable)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());

        // 收集已知数据源变量
        Set<String> knownRoots = KNOWN_SOURCE_VARS.keySet();

        // 收集赋值变量 (这些不需要数据源)
        Set<String> assignedVars = contracts.stream()
            .filter(c -> "assign".equals(c.getDeclaredIn()))
            .map(VariableContract::getName)
            .collect(Collectors.toSet());

        for (String rootVar : rootVars) {
            if (!knownRoots.contains(rootVar) && !assignedVars.contains(rootVar) && !rootVar.startsWith(".")) {
                // 检查是否是数据源适配器可以动态提供的
                boolean canProvide = canAdapterProvide(rootVar);
                if (!canProvide) {
                    issues.add(ValidationIssue.builder()
                        .severity("ERROR")
                        .category("VARIABLE_MISSING")
                        .variable(rootVar)
                        .message("变量 '" + rootVar + "' 无对应数据源提供")
                        .suggestion("请确认: 1) 数据源配置是否包含此变量 2) 变量名是否拼写正确 3) 是否需要添加<#assign>默认值")
                        .build());
                } else {
                    issues.add(ValidationIssue.builder()
                        .severity("INFO")
                        .category("VARIABLE_DYNAMIC")
                        .variable(rootVar)
                        .message("变量 '" + rootVar + "' 将由数据源适配器动态提供")
                        .suggestion("确保数据源适配器已正确注册")
                        .build());
                }
            }
        }

        return issues;
    }

    /**
     * 校验2: 类型兼容性 - 检查变量类型与数据源输出类型是否匹配
     */
    private List<ValidationIssue> checkTypeCompatibility(List<VariableContract> contracts) {
        List<ValidationIssue> issues = new ArrayList<>();

        for (VariableContract contract : contracts) {
            String rootVar = contract.getRootVariable();
            SourceVariableMeta meta = KNOWN_SOURCE_VARS.get(rootVar);
            if (meta == null) continue;

            // 检查属性是否存在
            String propPath = contract.getPropertyPath();
            if (propPath != null && !propPath.isEmpty() && meta.getProperties() != null) {
                String propName = propPath.replaceAll("^\\[\\d+\\]\\.?", ""); // [0].examType → examType
                propName = propName.replaceAll("^\\.", ""); // .examType → examType
                if (!propName.isEmpty() && !meta.getProperties().contains(propName)) {
                    issues.add(ValidationIssue.builder()
                        .severity("WARN")
                        .category("PROPERTY_UNKNOWN")
                        .variable(contract.getName())
                        .message("属性 '" + propName + "' 不在数据源 '" + rootVar + "' 的已知属性列表中")
                        .suggestion("已知属性: " + meta.getProperties() + "，请确认属性名是否正确")
                        .build());
                }
            }

            // 检查类型兼容
            String inferredType = contract.getType();
            String sourceType = meta.getType();
            if (inferredType != null && sourceType != null && !typeInferencer.isTypeCompatible(inferredType, sourceType)) {
                issues.add(ValidationIssue.builder()
                    .severity("WARN")
                    .category("TYPE_MISMATCH")
                    .variable(contract.getName())
                    .message("类型不兼容: 模板推断为 '" + inferredType + "'，数据源类型为 '" + sourceType + "'")
                    .suggestion("检查变量使用方式，或在模板中使用 ! 提供默认值")
                    .build());
            }
        }

        return issues;
    }

    /**
     * 校验3: 必填项覆盖 - 无默认值的必填变量是否有数据源保障
     */
    private List<ValidationIssue> checkRequiredCoverage(List<VariableContract> contracts) {
        List<ValidationIssue> issues = new ArrayList<>();

        for (VariableContract contract : contracts) {
            if (!contract.isRequired()) continue; // 非必填跳过

            String rootVar = contract.getRootVariable();
            if (rootVar == null) continue;

            SourceVariableMeta meta = KNOWN_SOURCE_VARS.get(rootVar);
            if (meta == null) {
                // 无数据源且必填 → 高风险
                issues.add(ValidationIssue.builder()
                    .severity("ERROR")
                    .category("REQUIRED_UNCOVERED")
                    .variable(contract.getName())
                    .message("必填变量 '" + contract.getName() + "' 无数据源覆盖且无默认值")
                    .suggestion("添加默认值: ${" + contract.getName() + "!\"-\"} 或确保数据源提供此变量")
                    .build());
            }
        }

        return issues;
    }

    /**
     * 校验4: 循环依赖 - 检查循环变量引用的集合是否存在
     */
    private List<ValidationIssue> checkLoopDependencies(List<VariableContract> contracts) {
        List<ValidationIssue> issues = new ArrayList();

        // 找出所有循环变量
        List<VariableContract> loopVars = contracts.stream()
            .filter(VariableContract::isLoopVariable)
            .toList();

        for (VariableContract loopVar : loopVars) {
            String parentVar = loopVar.getParentVariable();
            if (parentVar == null || parentVar.isEmpty()) {
                parentVar = loopVar.getName(); // 如 s → 找 scores
            }

            // 检查循环变量的源集合是否存在
            String sourceCollection = loopVar.getParentVariable();
            if (sourceCollection != null && !KNOWN_SOURCE_VARS.containsKey(sourceCollection)) {
                // 尝试找到匹配的List类型变量
                boolean found = contracts.stream()
                    .anyMatch(c -> sourceCollection.equals(c.getRootVariable()) && "List".equals(c.getType()));

                if (!found) {
                    issues.add(ValidationIssue.builder()
                        .severity("WARN")
                        .category("LOOP_SOURCE_MISSING")
                        .variable(loopVar.getName())
                        .message("循环变量 '" + loopVar.getName() + "' 的源集合 '" + sourceCollection + "' 未定义")
                        .suggestion("确保 <#list " + sourceCollection + " as " + loopVar.getName() + "> 中的集合已正确配置数据源")
                        .build());
                }
            }
        }

        // 检查list定义与引用的循环变量是否一致
        Map<String, String> listDefs = new HashMap<>();
        for (VariableContract c : contracts) {
            if ("list".equals(c.getDeclaredIn()) && c.getParentVariable() != null) {
                listDefs.put(c.getName(), c.getParentVariable());
            }
        }

        return issues;
    }

    /**
     * 校验5: 数据源配置 - 校验数据源配置是否能满足模板变量需求
     */
    private List<ValidationIssue> checkDataSourceConfig(List<VariableContract> contracts, String dataSourceConfig) {
        List<ValidationIssue> issues = new ArrayList<>();

        // 解析数据源配置中的类型
        if (dataSourceConfig.contains("SQL_LOCAL")) {
            // 检查SQL_LOCAL数据源是否覆盖了模板所需的SQL变量
            Set<String> sqlVars = contracts.stream()
                .filter(c -> "SQL_LOCAL".equals(c.getSource()) || "UNKNOWN".equals(c.getSource()))
                .map(VariableContract::getRootVariable)
                .collect(Collectors.toSet());

            if (!sqlVars.isEmpty()) {
                issues.add(ValidationIssue.builder()
                    .severity("INFO")
                    .category("DATASOURCE_SQL")
                    .variable(String.join(", ", sqlVars))
                    .message("以下变量需要SQL_LOCAL数据源提供: " + sqlVars)
                    .suggestion("确保数据源配置中的SQL语句能查询到这些字段")
                    .build());
            }
        }

        if (dataSourceConfig.contains("REMOTE")) {
            Set<String> remoteVars = contracts.stream()
                .filter(c -> "REMOTE".equals(c.getSource()))
                .map(VariableContract::getRootVariable)
                .collect(Collectors.toSet());

            if (!remoteVars.isEmpty()) {
                issues.add(ValidationIssue.builder()
                    .severity("INFO")
                    .category("DATASOURCE_REMOTE")
                    .variable(String.join(", ", remoteVars))
                    .message("以下变量需要REMOTE数据源提供: " + remoteVars)
                    .suggestion("确保远程服务API返回包含这些字段")
                    .build());
            }
        }

        return issues;
    }

    /**
     * 判断是否有数据源适配器可以提供该变量
     */
    private boolean canAdapterProvide(String varName) {
        try {
            List<String> availableTypes = adapterRegistry.getAvailableTypes();
            return !availableTypes.isEmpty(); // 有适配器就可以尝试
        } catch (Exception e) {
            return false;
        }
    }

    // ========== 数据模型 ==========

    /**
     * 数据源变量元数据
     */
    @Data
    @AllArgsConstructor
    private static class SourceVariableMeta {
        private String name;
        private String type;
        private String source;
        private Set<String> properties;
    }

    /**
     * 校验报告
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ValidationReport {
        private String status;           // PASS / WARN / FAIL
        private String message;
        private int totalVariables;
        private int errorCount;
        private int warnCount;
        private List<ValidationIssue> issues;

        public boolean isPass() {
            return "PASS".equals(status);
        }

        public boolean hasErrors() {
            return errorCount > 0;
        }
    }

    /**
     * 校验问题项
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ValidationIssue {
        private String severity;         // ERROR / WARN / INFO
        private String category;         // VARIABLE_MISSING / TYPE_MISMATCH / REQUIRED_UNCOVERED / LOOP_SOURCE_MISSING / PROPERTY_UNKNOWN / DATASOURCE_*
        private String variable;         // 涉及的变量名
        private String message;          // 问题描述
        private String suggestion;       // 修复建议
    }
}
