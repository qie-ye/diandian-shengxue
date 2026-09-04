package com.fkw.reportengine.appscope.tools;

import com.fkw.reportengine.config.ReportProperties;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;

/**
 * 本地文件知识库工具集 — AgentScope @Tool 注册到 Toolkit（轻量级文件知识库模式）。
 *
 * <p>参照《Java 21 + AgentScope 轻量级文件知识库落地实施手册》：不引入向量库、不做 RAG 切块，
 * 让 ReAct agent 先 {@link #listFiles()} 看知识库有哪些文件，再 {@link #readFile(String)}
 * 按需读取最相关的文件，命中文件才产生 Token。
 *
 * <p>目录布局：{@code {report.expert.base-dir}/AG-01..AG-05/*.md}（按角色分目录，文件名自解释）。
 *
 * <p>安全：
 * <ul>
 *   <li>readFile 对相对路径 normalize + startsWith 校验，拒绝 {@code ../} 越出知识库根目录；</li>
 *   <li>单文件读取上限 {@code report.expert.read-max-bytes}（默认 20 万字符），超限截断提示，
 *       防大文件撑爆上下文/拉高延迟。</li>
 * </ul>
 */
@Slf4j
@Component
public class KnowledgeFileTool {

    private static final List<String> TEXT_EXTENSIONS = List.of(".md", ".txt", ".json", ".csv");

    private final Path root;
    private final int maxBytes;

    @Autowired
    public KnowledgeFileTool(ReportProperties props) {
        this(resolveRoot(props), props == null || props.getExpert() == null
                ? 200_000 : props.getExpert().getReadMaxBytes());
    }

    /** 测试用构造器 */
    KnowledgeFileTool(Path root, int maxBytes) {
        this.root = root == null ? null : root.toAbsolutePath().normalize();
        this.maxBytes = maxBytes > 0 ? maxBytes : 200_000;
    }

    private static Path resolveRoot(ReportProperties props) {
        String base = (props != null && props.getExpert() != null
                && props.getExpert().getBaseDir() != null
                && !props.getExpert().getBaseDir().isBlank())
                ? props.getExpert().getBaseDir()
                : Path.of(System.getProperty("user.dir"), "knowledge").toString();
        return Paths.get(base).toAbsolutePath().normalize();
    }

    @Tool(name = "list_files", concurrencySafe = true, readOnly = true,
          description = "列出本地知识库中的角色目录与可用知识文件（相对路径，形如 AG-01/原则.md；共享知识位于 SHARED/）。回答需要知识时先调用本工具。")
    public String listFiles() {
        log.info("[KnowledgeFileTool] list_files 被调用");
        if (root == null || !Files.isDirectory(root)) {
            log.warn("[KnowledgeFileTool] list_files 知识库目录不可读: {}", root);
            return "错误：知识库目录不存在或不可读：" + root;
        }
        try (Stream<Path> stream = Files.walk(root, 3)) {
            List<String> files = stream
                    .filter(Files::isRegularFile)
                    .filter(KnowledgeFileTool::isTextFile)
                    .map(root::relativize)
                    // 统一正斜杠（Windows Path::toString 用反斜杠，与指引示例/跨平台一致）
                    .map(p -> p.toString().replace('\\', '/'))
                    .sorted()
                    .toList();
            if (files.isEmpty()) {
                return "知识库目录为空，暂无可用知识文件。";
            }
            return "知识库包含以下文件列表：\n" + String.join("\n", files);
        } catch (IOException e) {
            return "遍历知识库目录异常: " + e.getMessage();
        }
    }

    @Tool(name = "read_file", concurrencySafe = true, readOnly = true,
          description = "读取知识库中指定文本文件的完整内容（支持 md/txt/json/csv）。路径为相对知识库根目录，如 AG-01/原则.md。")
    public String readFile(
            @ToolParam(name = "path", description = "相对于知识库根目录的文件路径，例如 AG-01/原则.md 或 AG-01/config.json") String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            return "错误：文件路径不能为空。";
        }
        if (root == null) {
            return "错误：知识库根目录未配置。";
        }
        try {
            // 兼容反斜杠输入（Windows 用户/旧输出），统一按正斜杠解析
            Path target = root.resolve(relativePath.replace('\\', '/')).normalize();
            // 安全防范：防止使用 ../ 越权读取知识库目录以外的敏感系统文件
            if (!target.startsWith(root)) {
                log.warn("[KnowledgeFileTool] read_file 越权路径被拒: {}", relativePath);
                return "错误：拒绝访问非法越权路径（禁止使用 ../ 越出知识库目录）！";
            }
            if (!Files.isRegularFile(target)) {
                log.warn("[KnowledgeFileTool] read_file 文件不存在: {}", relativePath);
                return "错误：文件不存在，路径为：" + relativePath;
            }
            String content = Files.readString(target, StandardCharsets.UTF_8);
            log.info("[KnowledgeFileTool] read_file 被调用 path={} chars={}", relativePath, content.length());
            if (content.length() > maxBytes) {
                content = content.substring(0, maxBytes)
                        + "\n……[已达单文件读取上限 " + maxBytes + " 字符，内容已截断，如需完整内容请人工查阅该文件]……";
            }
            return content;
        } catch (IOException e) {
            return "读取文件内容异常: " + e.getMessage();
        }
    }

    private static boolean isTextFile(Path p) {
        String n = p.getFileName().toString().toLowerCase();
        for (String ext : TEXT_EXTENSIONS) {
            if (n.endsWith(ext)) {
                return true;
            }
        }
        return false;
    }
}
