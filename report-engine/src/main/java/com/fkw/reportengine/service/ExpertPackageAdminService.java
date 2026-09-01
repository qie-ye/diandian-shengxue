package com.fkw.reportengine.service;

import com.fkw.common.ApiException;
import com.fkw.common.ErrorCode;
import com.fkw.common.security.AdminContext;
import com.fkw.reportengine.appscope.agent.ExpertPackageService;
import com.fkw.reportengine.entity.AgentPrompt;
import com.fkw.reportengine.entity.ExpertPackage;
import com.fkw.reportengine.repository.AgentPromptRepository;
import com.fkw.reportengine.repository.ExpertPackageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 专家知识底座 · 管理端服务（V1.1 步骤②知识库管理）。
 *
 * <p>管理 5 个角色专家包（AG-01~05）：列表 / 详情 / 保存（DB upsert + 版本递增 + 热重载）/
 * 重置为内置模板 / 三要素校验（适用条件/执行规则/例外情况，V1.1 验收标准）。
 *
 * <p>内容来源：DB（t_expert_package）优先，NULL 回退内置模板（resources/expert/*.md）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExpertPackageAdminService {

    public static final Set<String> ROLES = Set.of("AG-01", "AG-02", "AG-03", "AG-04", "AG-05");

    /** 角色名（有序：AG-01~05，供列表/前端固定顺序展示） */
    public static final Map<String, String> ROLE_NAMES;
    static {
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        m.put("AG-01", "升学规划顾问");
        m.put("AG-02", "班主任");
        m.put("AG-03", "政策解读员");
        m.put("AG-04", "结论撰写员");
        m.put("AG-05", "叙事作者");
        ROLE_NAMES = Collections.unmodifiableMap(m);
    }

    /** 空白模板占位标记（与 ExpertPackageService 一致） */
    private static final String PLACEHOLDER = "请填写";

    private static final Pattern PRINCIPLE_HEADER = Pattern.compile("^###\\s+原则\\s+\\d+", Pattern.MULTILINE);
    private static final Pattern CASE_HEADER = Pattern.compile("^###\\s+案例\\s+\\d+", Pattern.MULTILINE);

    private static final List<String> KEY_NAMES = List.of("适用条件", "执行规则", "例外情况");

    private final ExpertPackageRepository repository;
    private final ExpertPackageService expertPackageService;
    private final AgentPromptRepository agentPromptRepository;

    // ============================================================
    //  查询
    // ============================================================

    /** 5 个角色专家包概览（状态/来源/版本/统计/三要素缺口 + 映射的智能体清单） */
    public List<Map<String, Object>> list() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<String, String> e : ROLE_NAMES.entrySet()) { // 有序 AG-01~05
            String role = e.getKey();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("role", role);
            m.put("roleName", e.getValue());
            m.put("version", versionOf(role));
            m.put("source", expertPackageService.sourceOf(role));
            m.put("updatedAt", updatedAtOf(role));
            String content = expertPackageService.contentFor(role);
            Report r = report(content);
            m.put("principleCount", r.principleCount);
            m.put("caseCount", r.caseCount);
            m.put("missingCount", r.missing.size());
            m.put("filled", content != null && !content.isBlank() && !content.contains(PLACEHOLDER));
            m.put("agents", agentsOf(role));
            out.add(m);
        }
        return out;
    }

    /** 角色 → 映射的智能体清单（中文名 + 代码名，V124 分配） */
    private List<Map<String, Object>> agentsOf(String role) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (agentPromptRepository == null) return list;
        try {
            for (AgentPrompt a : agentPromptRepository.findByRoleOrderByAgentCodeAsc(role)) {
                Map<String, Object> am = new LinkedHashMap<>();
                am.put("agentCode", a.getAgentCode());
                am.put("agentName", a.getAgentName());
                list.add(am);
            }
        } catch (Exception ex) {
            log.warn("[ExpertPackage] 角色智能体清单读取失败: role={} error={}", role, ex.getMessage());
        }
        return list;
    }

    /** 单角色详情（生效内容 + 内置模板 + 校验报告） */
    public Map<String, Object> detail(String role) {
        checkRole(role);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("role", role);
        m.put("roleName", ROLE_NAMES.get(role));
        m.put("version", versionOf(role));
        m.put("source", expertPackageService.sourceOf(role));
        m.put("updatedAt", updatedAtOf(role));
        String effective = expertPackageService.contentFor(role);
        m.put("content", effective == null ? "" : effective);
        m.put("builtin", expertPackageService.builtinOf(role));
        m.put("report", report(effective));
        return m;
    }

    // ============================================================
    //  写操作
    // ============================================================

    /** 保存专家包：DB upsert + 版本递增 + 热重载（无需重启即生效） */
    public Map<String, Object> save(String role, String content) {
        checkRole(role);
        if (content == null || content.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "专家包内容不能为空");
        }
        ExpertPackage row = repository.findByRole(role).orElseGet(() -> {
            ExpertPackage p = new ExpertPackage();
            p.setRole(role);
            p.setRoleName(ROLE_NAMES.get(role));
            return p;
        });
        row.setContent(content.trim());
        row.setVersion(nextVersion(versionOf(role)));
        row.setUpdatedBy(AdminContext.getCurrentUsername());
        row.setUpdatedAt(LocalDateTime.now());
        repository.save(row);
        expertPackageService.reloadRole(role);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("version", row.getVersion());
        res.put("warnings", buildWarnings(report(content.trim())));
        return res;
    }

    /** 重置为内置模板（DB content 置 NULL，运行时回退内置） */
    public Map<String, Object> reset(String role) {
        checkRole(role);
        repository.findByRole(role).ifPresent(row -> {
            row.setContent(null);
            row.setVersion(nextVersion(versionOf(role)));
            row.setUpdatedBy(AdminContext.getCurrentUsername());
            row.setUpdatedAt(LocalDateTime.now());
            repository.save(row);
        });
        expertPackageService.reloadRole(role);
        return Map.of("version", versionOf(role));
    }

    /** 三要素校验（不落库），供前端保存前提示 */
    public Map<String, Object> validate(String role, String content) {
        checkRole(role);
        Report r = report(content);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("principleCount", r.principleCount);
        m.put("caseCount", r.caseCount);
        m.put("missing", r.missing);
        m.put("warnings", buildWarnings(r));
        return m;
    }

    // ============================================================
    //  内部
    // ============================================================

    private void checkRole(String role) {
        if (role == null || !ROLES.contains(role)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "无效角色: " + role + "（应为 AG-01~AG-05）");
        }
    }

    private String versionOf(String role) {
        return repository.findByRole(role).map(ExpertPackage::getVersion).orElse("v1.0");
    }

    private String updatedAtOf(String role) {
        return repository.findByRole(role).map(ExpertPackage::getUpdatedAt)
                .map(LocalDateTime::toString).orElse(null);
    }

    /** 版本递增：v{maj}.{min} → v{maj}.{min+1}；格式不符回退 v1.1 */
    static String nextVersion(String v) {
        if (v == null || !v.matches("v\\d+\\.\\d+")) return "v1.1";
        String[] parts = v.substring(1).split("\\.");
        int minor = Integer.parseInt(parts[1]) + 1;
        return "v" + parts[0] + "." + minor;
    }

    /** 解析专家包：原则/案例计数 + 每条原则三要素缺失 */
    static Report report(String content) {
        if (content == null || content.isBlank()) {
            return new Report(0, 0, Collections.emptyList());
        }
        List<String> principleBlocks = splitBlocks(content, "原则");
        int caseCount = countHeaders(content, "案例");
        List<Map<String, Object>> missing = new ArrayList<>();
        for (int i = 0; i < principleBlocks.size(); i++) {
            List<String> absent = new ArrayList<>();
            for (String key : KEY_NAMES) {
                String val = findKeyLine(principleBlocks.get(i), key);
                if (val == null || val.isBlank() || val.contains(PLACEHOLDER)) {
                    absent.add(key);
                }
            }
            if (!absent.isEmpty()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("index", i + 1);
                item.put("missing", absent);
                missing.add(item);
            }
        }
        return new Report(principleBlocks.size(), caseCount, missing);
    }

    private static List<String> splitBlocks(String content, String header) {
        List<String> blocks = new ArrayList<>();
        Matcher m = Pattern.compile("^###\\s+" + Pattern.quote(header) + "\\s+\\d+", Pattern.MULTILINE).matcher(content);
        List<int[]> spans = new ArrayList<>();
        while (m.find()) spans.add(new int[]{m.start(), m.end()});
        for (int i = 0; i < spans.size(); i++) {
            int start = spans.get(i)[0];
            int end = (i + 1 < spans.size()) ? spans.get(i + 1)[0] : content.length();
            blocks.add(content.substring(start, end));
        }
        return blocks;
    }

    private static int countHeaders(String content, String header) {
        return (int) Pattern.compile("^###\\s+" + Pattern.quote(header) + "\\s+\\d+", Pattern.MULTILINE)
                .matcher(content).results().count();
    }

    private static String findKeyLine(String block, String key) {
        Matcher m = Pattern.compile("^- \\*\\*" + Pattern.quote(key) + "\\*\\*：(.+)$", Pattern.MULTILINE).matcher(block);
        return m.find() ? m.group(1).trim() : null;
    }

    private static List<String> buildWarnings(Report r) {
        List<String> warnings = new ArrayList<>();
        if (r.principleCount == 0) {
            warnings.add("未检测到任何「### 原则 N」条目（模板结构：## 一、核心原则 → ### 原则 1..N）");
        }
        if (r.caseCount == 0) {
            warnings.add("未检测到任何「### 案例 N」条目（AG-05 可缺省）");
        }
        for (Map<String, Object> item : r.missing) {
            warnings.add("原则 " + item.get("index") + " 缺少三要素: " + String.join("、", (List<String>) item.get("missing")));
        }
        return warnings;
    }

    /** 解析报告载体 */
    record Report(int principleCount, int caseCount, List<Map<String, Object>> missing) {}
}
