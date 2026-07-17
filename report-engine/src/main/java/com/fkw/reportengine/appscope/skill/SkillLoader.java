package com.fkw.reportengine.appscope.skill;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Skill 加载器 — 从 classpath 读取 workspace/skills/ 下的 SKILL.md 文件
 *
 * 每个 Skill 是一个目录，包含 SKILL.md（必选）。
 * 启动时扫描并缓存所有 Skill 内容。
 *
 * shortcut: 手动加载 + sysPrompt 注入方式;
 *   升级方案: AgentScope ClasspathSkillRepository if agentscope-extensions-skill 模块可用
 */
@Slf4j
@Component
public class SkillLoader {

    private final Map<String, String> skills = new LinkedHashMap<>();

    /** workspace/skills/ 目录在 classpath 下的前缀 */
    private static final String SKILLS_ROOT = "workspace/skills/";
    /** 已知的 Skill 目录名 */
    private static final List<String> KNOWN_SKILLS = List.of(
            "湖南排名转换", "广东排名转换", "北京排名转换"
    );

    public SkillLoader() {
        for (String skillName : KNOWN_SKILLS) {
            loadSkill(skillName);
        }
        log.info("[SkillLoader] loaded {} skills: {}", skills.size(), skills.keySet());
    }

    private void loadSkill(String skillName) {
        try {
            String path = SKILLS_ROOT + skillName + "/SKILL.md";
            ClassPathResource resource = new ClassPathResource(path);
            if (!resource.exists()) {
                log.warn("[SkillLoader] skill not found: {}", path);
                return;
            }
            String content;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
                content = reader.lines().collect(Collectors.joining("\n"));
            }
            skills.put(skillName, content);
            log.debug("[SkillLoader] loaded skill: {}, {} chars", skillName, content.length());
        } catch (Exception e) {
            log.warn("[SkillLoader] failed to load skill: {}, error={}", skillName, e.getMessage());
        }
    }

    /**
     * 获取所有Skill的简要列表（供 Agent 了解可用技能，≤200 tokens）
     */
    public String getAvailableSkillsSummary() {
        if (skills.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("\n## 可用省份技能\n");
        for (var entry : skills.entrySet()) {
            String frontMatter = extractFrontMatter(entry.getValue());
            sb.append("- ").append(entry.getKey()).append(": ").append(frontMatter).append("\n");
        }
        return sb.toString();
    }

    /**
     * 获取指定省份对应的 Skill 名称
     */
    public String getSkillForProvince(String province) {
        return switch (province) {
            case "湖南", "HN" -> "湖南排名转换";
            case "广东", "GD" -> "广东排名转换";
            case "北京", "BJ" -> "北京排名转换";
            default -> null;
        };
    }

    /**
     * 获取指定 Skill 的完整内容（供 Agent 需要时加载）
     */
    public String getSkillContent(String skillName) {
        return skills.getOrDefault(skillName, "");
    }

    /**
     * 根据省份获取对应的 Skill 内容，未匹配到则返回空
     */
    public String getSkillForProvinceContent(String province) {
        String name = getSkillForProvince(province);
        return name != null ? getSkillContent(name) : "";
    }

    private String extractFrontMatter(String content) {
        int end = content.indexOf("---", 3);
        if (end > 0) {
            String fm = content.substring(3, end);
            for (String line : fm.split("\n")) {
                if (line.startsWith("description:")) {
                    return line.substring("description:".length()).trim();
                }
            }
        }
        return content.lines().skip(1).findFirst().orElse("");
    }
}
