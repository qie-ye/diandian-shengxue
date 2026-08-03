package com.fkw.reportengine.variable;

import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.entity.TemplateSection;
import com.fkw.reportengine.repository.SectionRepository;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 变量契约服务
 *
 * 整合VariableContractExtractor和VariableContractValidator，提供:
 * 1. 模板变量提取: 从模板HTML中提取所有变量契约
 * 2. 变量契约校验: 交叉校验变量与数据源
 * 3. 章节级分析: 分析每个章节的变量依赖
 * 4. 模板保存触发: 模板保存时自动触发变量提取和校验
 * 5. 变量报告生成: 生成人类可读的变量依赖报告
 */
@Slf4j
@Service
public class VariableContractService {

    @Autowired
    private VariableContractExtractor extractor;

    @Autowired
    private VariableContractValidator validator;

    @Autowired
    private SectionRepository sectionRepository;

    /**
     * 分析单个模板的所有变量契约
     *
     * @param template 模板实体（含模板HTML）
     * @return 模板变量分析报告
     */
    public TemplateVariableReport analyzeTemplate(ReportTemplate template) {
        if (template == null || template.getHtmlContent() == null) {
            return TemplateVariableReport.builder()
                .status("EMPTY")
                .build();
        }

        long start = System.currentTimeMillis();

        // 1. 提取变量
        List<VariableContract> contracts = extractor.extract(template.getHtmlContent());

        // 2. 执行校验
        VariableContractValidator.ValidationReport validationReport =
            validator.validate(contracts, template.getDataSourceConfig());

        // 3. 按根变量分组
        List<VariableGroup> groups = groupByRootVariable(contracts);

        // 4. 生成依赖矩阵
        DependencyMatrix matrix = buildDependencyMatrix(contracts, template.getDataSourceConfig());

        long cost = System.currentTimeMillis() - start;

        TemplateVariableReport report = TemplateVariableReport.builder()
            .templateCode(template.getTemplateCode())
            .templateName(template.getTemplateName())
            .status(validationReport.getStatus())
            .totalVariables(contracts.size())
            .requiredCount((int) contracts.stream().filter(VariableContract::isRequired).count())
            .optionalCount((int) contracts.stream().filter(c -> !c.isRequired()).count())
            .loopVariableCount((int) contracts.stream().filter(VariableContract::isLoopVariable).count())
            .validationReport(validationReport)
            .variableGroups(groups)
            .dependencyMatrix(matrix)
            .costMs(cost)
            .build();

        log.info("[VariableContractService] 模板变量分析完成: code={}, vars={}, status={}, cost={}ms",
            template.getTemplateCode(), contracts.size(), validationReport.getStatus(), cost);

        return report;
    }

    /**
     * 分析模板的章节级变量依赖
     *
     * @param templateId 模板ID
     * @return 每个章节的变量分析
     */
    public List<SectionVariableReport> analyzeSections(Long templateId) {
        List<TemplateSection> sections = sectionRepository.findByTemplateId(templateId);
        List<SectionVariableReport> reports = new ArrayList<>();

        for (TemplateSection section : sections) {
            // 模板的HTML在ReportTemplate.htmlContent中，Section没有独立HTML
            String sectionConfig = section.getCustomConfig();
            if (sectionConfig == null || sectionConfig.isEmpty()) {
                continue;
            }

            List<VariableContract> contracts = extractor.extract(sectionConfig);
            VariableContractValidator.ValidationReport validation =
                validator.validate(contracts, null);

            reports.add(SectionVariableReport.builder()
                .sectionId(section.getId())
                .sectionName(section.getSectionName())
                .sectionType(section.getTypeCode())
                .variableCount(contracts.size())
                .variables(contracts)
                .validationStatus(validation.getStatus())
                .build());
        }

        log.info("[VariableContractService] 章节变量分析完成: templateId={}, sections={}",
            templateId, reports.size());

        return reports;
    }

    /**
     * 模板保存时自动触发变量校验
     * 返回校验结果，调用方决定是否阻止保存
     *
     * @param template 待保存的模板
     * @return 校验报告
     */
    public VariableContractValidator.ValidationReport validateOnSave(ReportTemplate template) {
        if (template.getHtmlContent() == null || template.getHtmlContent().isEmpty()) {
            return VariableContractValidator.ValidationReport.builder()
                .status("PASS")
                .message("模板内容为空，跳过变量校验")
                .build();
        }

        List<VariableContract> contracts = extractor.extract(template.getHtmlContent());
        VariableContractValidator.ValidationReport report =
            validator.validate(contracts, template.getDataSourceConfig());

        if (report.hasErrors()) {
            log.warn("[VariableContractService] 模板变量校验未通过: code={}, errors={}",
                template.getTemplateCode(), report.getErrorCount());
        } else {
            log.info("[VariableContractService] 模板变量校验通过: code={}", template.getTemplateCode());
        }

        return report;
    }

    /**
     * 快速检查模板变量健康度
     * 用于模板列表页的批量健康检查
     *
     * @param template 模板
     * @return 健康度评分 (0-100)
     */
    public int checkHealthScore(ReportTemplate template) {
        if (template.getHtmlContent() == null || template.getHtmlContent().isEmpty()) {
            return 100; // 空模板算健康
        }

        List<VariableContract> contracts = extractor.extract(template.getHtmlContent());
        VariableContractValidator.ValidationReport report =
            validator.validate(contracts, template.getDataSourceConfig());

        if (report.getTotalVariables() == 0) return 100;

        int baseScore = 100;
        baseScore -= report.getErrorCount() * 20; // 每个错误扣20分
        baseScore -= report.getWarnCount() * 5;   // 每个警告扣5分

        return Math.max(0, Math.min(100, baseScore));
    }

    // ========== 内部方法 ==========

    /**
     * 按根变量分组
     */
    private List<VariableGroup> groupByRootVariable(List<VariableContract> contracts) {
        return contracts.stream()
            .collect(Collectors.groupingBy(VariableContract::getRootVariable))
            .entrySet().stream()
            .map(entry -> {
                List<VariableContract> vars = entry.getValue();
                VariableContract first = vars.get(0);
                return VariableGroup.builder()
                    .rootVariable(entry.getKey())
                    .variableCount(vars.size())
                    .source(first.getSource())
                    .required(vars.stream().anyMatch(VariableContract::isRequired))
                    .type(first.getType())
                    .variables(vars)
                    .build();
            })
            .collect(Collectors.toList());
    }

    /**
     * 构建变量-数据源依赖矩阵
     */
    private DependencyMatrix buildDependencyMatrix(List<VariableContract> contracts, String dataSourceConfig) {
        List<String> sources = List.of("BUILTIN", "SQL_LOCAL", "REMOTE", "AGENT", "LOOP_VAR", "UNKNOWN");
        List<DependencyRow> rows = new ArrayList<>();

        for (String source : sources) {
            List<String> vars = contracts.stream()
                .filter(c -> source.equals(c.getSource()))
                .map(VariableContract::getName)
                .distinct()
                .collect(Collectors.toList());

            if (!vars.isEmpty()) {
                rows.add(DependencyRow.builder()
                    .source(source)
                    .variables(vars)
                    .count(vars.size())
                    .build());
            }
        }

        return DependencyMatrix.builder()
            .totalVariables(contracts.size())
            .rows(rows)
            .dataSourceConfig(dataSourceConfig)
            .build();
    }

    // ========== 变量目录（阶段三：后端动态数据） ==========

    /**
     * 构建中文变量目录，供编辑器动态拉取
     * 描述来源：BUILTIN → VariableTypeInferencer 常量 + 中文映射；SQL_LOCAL → 静态元数据；AGENT → 静态元数据
     *
     * @param templateId 模板ID（预留，未来可按模板定制）
     * @return 分类变量目录
     */
    public VariableCatalogResponse resolveCatalog(Long templateId) {
        List<VariableCategory> categories = new ArrayList<>();

        categories.add(VariableCategory.builder()
            .name("学生信息")
            .icon("mdi-account-school")
            .variables(List.of(
                var("student.name", "String", "学生姓名", "张三"),
                var("student.schoolName", "String", "学校名称", "长沙市第一中学"),
                var("student.province", "String", "省份", "广东"),
                var("student.grade", "Number", "年级", "高三"),
                var("student.subjectCombination", "String", "选科组合", "物理+化学+生物"),
                var("student.totalScore", "Number", "总分", "675"),
                var("student.rank", "Number", "位次排名", "8500"),
                var("student.phone", "String", "手机号", "13800138000"),
                var("student.idCard", "String", "身份证号", "430***********0012"),
                var("student.gender", "String", "性别", "男"),
                var("student.wenli", "String", "文/理科", "物理类"),
                var("student.graduationYear", "Number", "毕业年份", "2026")
            ))
            .build());

        categories.add(VariableCategory.builder()
            .name("成绩数据")
            .icon("mdi-chart-line")
            .variables(List.of(
                var("scores", "List", "成绩列表", "[{...}]"),
                var("scores[].examType", "String", "考试类型", "一模"),
                var("scores[].examDate", "String", "考试日期", "2026-03-15"),
                var("scores[].totalScore", "Number", "总分", "650"),
                var("scores[].schoolRank", "Number", "校排名", "120"),
                var("scores[].provinceRank", "Number", "省排名", "9200"),
                var("scores[].yuwen", "Number", "语文", "120"),
                var("scores[].shuxue", "Number", "数学", "135"),
                var("scores[].yingyu", "Number", "英语", "130"),
                var("scores[].wuli", "Number", "物理", "88"),
                var("scores[].huaxue", "Number", "化学", "85"),
                var("scores[].shengwu", "Number", "生物", "90"),
                var("scores[].lishi", "Number", "历史", "75"),
                var("scores[].dili", "Number", "地理", "80"),
                var("scores[].zhengzhi", "Number", "政治", "82")
            ))
            .build());

        categories.add(VariableCategory.builder()
            .name("志愿信息")
            .icon("mdi-format-list-checkbox")
            .variables(List.of(
                var("aspirationList", "List", "志愿列表", "[{...}]"),
                var("aspirationList[].universityName", "String", "院校名称", "中山大学"),
                var("aspirationList[].majorName", "String", "专业名称", "计算机科学与技术"),
                var("aspirationList[].batch", "String", "批次", "本科批"),
                var("aspirationList[].priority", "Number", "优先级", "1"),
                var("aspirationList[].isAdjustable", "Boolean", "是否服从调剂", "是")
            ))
            .build());

        categories.add(VariableCategory.builder()
            .name("推荐结果")
            .icon("mdi-star-box")
            .variables(List.of(
                var("recommendList", "List", "推荐院校列表", "[{...}]"),
                var("recommendList[].uniName", "String", "院校名称", "华中科技大学"),
                var("recommendList[].probability", "String", "匹配度/概率", "85%"),
                var("recommendList[].tier", "String", "档位(冲/稳/保)", "稳"),
                var("recommendList[].admissionScore", "Number", "录取分数", "665"),
                var("recommendList[].planNum", "Number", "计划招生数", "120"),
                var("recommendList[].lastYearScore", "Number", "去年录取分", "660"),
                var("recommendList[].province", "String", "院校所在省份", "湖北")
            ))
            .build());

        categories.add(VariableCategory.builder()
            .name("报告元数据")
            .icon("mdi-file-document")
            .variables(List.of(
                var("reportTitle", "String", "报告标题", "升学评估报告"),
                var("reportType", "String", "报告类型", "志愿填报"),
                var("generateDate", "String", "生成日期", "2026-07-20"),
                var("reportLevel", "String", "报告级别", "标准版"),
                var("userLevel", "Number", "用户付费等级", "2")
            ))
            .build());

        categories.add(VariableCategory.builder()
            .name("AI生成内容")
            .icon("mdi-robot")
            .variables(List.of(
                var("aiAdvice.summary", "String", "AI建议摘要", "根据您的成绩..."),
                var("aiAdvice.recommendations", "List", "AI建议列表", "[{...}]"),
                var("aiAdvice.riskWarnings", "List", "风险提示", "[\"注意批次截止时间\"]"),
                var("aiAnalysis.trendAnalysis", "String", "趋势分析", "成绩呈上升趋势..."),
                var("aiAnalysis.strengthSubjects", "List", "优势学科", "[\"数学\",\"物理\"]"),
                var("aiAnalysis.weakSubjects", "List", "薄弱学科", "[\"英语\",\"语文\"]"),
                var("aiAnalysis.predictedScore", "Object", "预测分数", "{total:680}"),
                var("aiPolicy.summary", "String", "政策摘要", "2026年本省实行..."),
                var("aiPolicy.policyChanges", "List", "政策变化列表", "[{...}]")
            ))
            .build());

        log.info("[VariableContractService] 变量目录构建完成: templateId={}, categories={}",
            templateId, categories.size());

        return VariableCatalogResponse.builder()
            .categories(categories)
            .build();
    }

    private CatalogVariable var(String code, String type, String label, String exampleValue) {
        return CatalogVariable.builder()
            .code(code)
            .label(label)
            .type(type)
            .syntax(buildSyntax(code, type))
            .exampleValue(exampleValue)
            .build();
    }

    private String buildSyntax(String code, String type) {
        if ("List".equals(type) && !code.contains("[]")) {
            // 方括号语法，HTML 解析友好（可安全穿过编辑器）
            return "[#list " + code + " as item]\n  ${item}\n[/#list]";
        }
        if (code.contains("[]")) {
            String field = code.substring(code.lastIndexOf('.') + 1);
            return "${item." + field + "!\"-\"}";
        }
        if ("Number".equals(type)) {
            return "${" + code + "!0}";
        }
        if ("Boolean".equals(type)) {
            return "${" + code + "!false}";
        }
        return "${" + code + "!\"\"}";
    }

    // ========== DTO ==========

    /**
     * 模板变量分析报告
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TemplateVariableReport {
        /** 模板编码 */
        private String templateCode;
        /** 模板名称 */
        private String templateName;
        /** 整体状态: PASS / WARN / FAIL / EMPTY */
        private String status;
        /** 变量总数 */
        private int totalVariables;
        /** 必填变量数 */
        private int requiredCount;
        /** 可选变量数 */
        private int optionalCount;
        /** 循环变量数 */
        private int loopVariableCount;
        /** 校验报告 */
        private VariableContractValidator.ValidationReport validationReport;
        /** 按根变量分组 */
        private List<VariableGroup> variableGroups;
        /** 变量-数据源依赖矩阵 */
        private DependencyMatrix dependencyMatrix;
        /** 分析耗时(ms) */
        private long costMs;

        public boolean isHealthy() {
            return "PASS".equals(status) || "WARN".equals(status);
        }
    }

    /**
     * 变量分组（按根变量聚合）
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VariableGroup {
        /** 根变量名 */
        private String rootVariable;
        /** 子变量数量 */
        private int variableCount;
        /** 数据来源 */
        private String source;
        /** 是否必填 */
        private boolean required;
        /** 推断类型 */
        private String type;
        /** 子变量列表 */
        private List<VariableContract> variables;
    }

    /**
     * 变量-数据源依赖矩阵
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DependencyMatrix {
        /** 变量总数 */
        private int totalVariables;
        /** 按来源分组的数据行 */
        private List<DependencyRow> rows;
        /** 数据源配置JSON */
        private String dataSourceConfig;
    }

    /**
     * 依赖矩阵的一行（一个数据源 → 其提供的变量列表）
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DependencyRow {
        /** 数据来源 (BUILTIN/SQL_LOCAL/REMOTE/AGENT等) */
        private String source;
        /** 该来源提供的变量名列表 */
        private List<String> variables;
        /** 变量数量 */
        private int count;
    }

    /**
     * 单个章节的变量分析报告
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SectionVariableReport {
        /** 章节ID */
        private Long sectionId;
        /** 章节名称 */
        private String sectionName;
        /** 章节类型 */
        private String sectionType;
        /** 变量数量 */
        private int variableCount;
        /** 变量契约列表 */
        private List<VariableContract> variables;
        /** 校验状态 */
        private String validationStatus;
    }

    // ========== 变量目录 DTO（阶段三） ==========

    /**
     * 变量目录响应（供编辑器动态拉取）
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VariableCatalogResponse {
        /** 变量分类列表 */
        private List<VariableCategory> categories;
    }

    /**
     * 变量分类（如"学生信息"、"成绩数据"等）
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VariableCategory {
        /** 分类名称 */
        private String name;
        /** Material Design图标class */
        private String icon;
        /** 该分类下的变量列表 */
        private List<CatalogVariable> variables;
    }

    /**
     * 目录中的单个变量条目
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CatalogVariable {
        /** 变量代码（如"student.name"） */
        private String code;
        /** 中文标签 */
        private String label;
        /** 变量类型 */
        private String type;
        /** FreeMarker语法示例 */
        private String syntax;
        /** 示例值 */
        private String exampleValue;
    }
}
