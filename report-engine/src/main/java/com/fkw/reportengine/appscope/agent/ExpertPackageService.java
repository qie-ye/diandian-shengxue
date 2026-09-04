package com.fkw.reportengine.appscope.agent;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.common.ApiException;
import com.fkw.common.ErrorCode;
import com.fkw.reportengine.config.ReportProperties;
import com.fkw.reportengine.entity.AgentPrompt;
import com.fkw.reportengine.repository.AgentPromptRepository;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 专家知识底座 · 本地文件知识库装载与指引注入（V2 重构）。
 *
 * <p><b>背景（V1.1 → V2）</b>：原方案把角色专家包（原则/案例）整体作为 System Prompt 最前端
 * 前缀注入，每次调用都吃掉全部角色知识，Token 成本固定且大文本下注意力易失焦。按《Java 21 +
 * AgentScope 轻量级文件知识库落地实施手册》改为<b>文件知识库 + 工具寻道</b>：
 * <ul>
 *   <li>角色知识以本地 .md 文件维护（{@code {base-dir}/AG-01..AG-05/*.md}），不引入向量库/RAG 切块；</li>
 *   <li>正文<b>不再注入</b> System Prompt，只注入紧凑的<b>角色身份 + 知识库寻道指引</b>；</li>
 *   <li>agent 需要原则/案例/政策/规则时，通过 {@code KnowledgeFileTool} 的
 *       {@code list_files}/{@code read_file} 按需读取（命中文件才产生 Token）。</li>
 * </ul>
 *
 * <p><b>装载</b>：文件系统目录优先（运维可直接改文件 + 热加载），classpath 内置模板
 * （expert/principles_cases_AGxx.md）兜底（无目录时零行为变化）。
 *
 * <p><b>配置驱动（红线 #1）</b>：agentCode→role 映射读 DB role 列，不写死在代码里；
 * role→角色名/指引 的映射是常量角色集合（AG-01~05），非业务分支。
 *
 * <p><b>空壳语义</b>：角色未分配 / 知识未填写（含占位符"请填写"）/ 注入开关关闭 →
 * 原样返回，零副作用——机制先行，知识文件补齐后自动生效。
 *
 * <p><b>注入点</b>：{@link PromptResolver#resolve(String)}（新链路汇聚处）与
 * {@link com.fkw.reportengine.appscope.builder.ReportAgentBuilder#zyPrompt}（志愿老链路）。
 */
@Slf4j
@Component
public class ExpertPackageService {

    private static final String RESOURCE_PREFIX = "expert/principles_cases_";
    private static final Set<String> ROLES = Set.of("AG-01", "AG-02", "AG-03", "AG-04", "AG-05");

    /** 角色有序清单（AG-01~05，供加载/重载/状态展示固定顺序） */
    static final List<String> ROLE_ORDER = List.of("AG-01", "AG-02", "AG-03", "AG-04", "AG-05");

    /** 共享知识伪角色（不绑定具体角色，全局可用，存放于 {base-dir}/SHARED/；不参与指引注入） */
    public static final String SHARED_ROLE = "SHARED";

    /** 知识桶有序清单：AG-01~05 + 共享（供加载/重载/状态展示） */
    static final List<String> BUCKET_ORDER = List.of(
            "AG-01", "AG-02", "AG-03", "AG-04", "AG-05", SHARED_ROLE);

    /** 角色名（有序：AG-01~05，供状态展示/指引文案） */
    public static final Map<String, String> ROLE_NAMES;
    static {
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        m.put("AG-01", "升学规划顾问");
        m.put("AG-02", "班主任");
        m.put("AG-03", "政策解读员");
        m.put("AG-04", "结论撰写员");
        m.put("AG-05", "叙事作者");
        ROLE_NAMES = Map.copyOf(m);
    }

    /** 空白模板占位标记：含此标记视为"未填写"，不注入 */
    private static final String PLACEHOLDER_MARKER = "请填写";

    /** 角色 → 知识内容（启动时加载；测试可覆盖） */
    private final Map<String, String> packages = new ConcurrentHashMap<>();

    /** agentCode → role（30s 缓存；与 PromptResolver 的 30s resolve 缓存节奏一致） */
    private final com.github.benmanes.caffeine.cache.Cache<String, String> roleCache =
            Caffeine.newBuilder().maximumSize(200).expireAfterWrite(30, TimeUnit.SECONDS).build();

    /** 知识库根目录配置（report.expert.base-dir；可选注入，测试可覆盖） */
    @Autowired(required = false)
    private ReportProperties reportProperties;

    @Autowired(required = false)
    private AgentPromptRepository agentPromptRepository;

    /** 知识库注入开关的 Redis key（默认开；关 = 不注入角色指引，用于 A/B 对比） */
    public static final String INJECT_ENABLED_REDIS_KEY = "report:config:expert-inject-enabled";

    @Autowired(required = false)
    private org.springframework.data.redis.core.StringRedisTemplate redisTemplate;

    /** 专家包注入是否开启（Redis 优先，缺失默认 true） */
    public boolean isInjectEnabled() {
        if (redisTemplate != null) {
            try {
                String v = redisTemplate.opsForValue().get(INJECT_ENABLED_REDIS_KEY);
                if (v != null && !v.isBlank()) {
                    return !"false".equalsIgnoreCase(v.trim()) && !"0".equals(v.trim());
                }
            } catch (Exception e) {
                log.warn("[ExpertPackage] 读取注入开关失败(按开启处理): {}", e.getMessage());
            }
        }
        return true;
    }

    /** 设置专家包注入开关（写 Redis；返回实际生效值） */
    public boolean setInjectEnabled(boolean enabled) {
        if (redisTemplate != null) {
            try {
                redisTemplate.opsForValue().set(INJECT_ENABLED_REDIS_KEY, enabled ? "true" : "false");
            } catch (Exception e) {
                log.warn("[ExpertPackage] 写入注入开关失败: {}", e.getMessage());
            }
        }
        log.info("[ExpertPackage] 知识库指引注入开关 -> {}", enabled ? "开启" : "关闭");
        return isInjectEnabled();
    }

    @PostConstruct
    public void load() {
        for (String bucket : BUCKET_ORDER) {
            String content = loadEffective(bucket);
            packages.put(bucket, content == null ? "" : content);
            log.info("[ExpertPackage] 知识加载: {} 来源={} ({} 字符, 含占位符={})", bucket, sourceOf(bucket),
                    content == null ? 0 : content.length(),
                    content != null && content.contains(PLACEHOLDER_MARKER));
        }
    }

    /** 生效内容：文件系统目录优先，否则内置模板（classpath） */
    private String loadEffective(String role) {
        String fromFile = fileContent(role);
        if (fromFile != null) {
            return fromFile;
        }
        return builtinContent(role);
    }

    /** 文件系统知识库：{base-dir}/{role}/*.md（文件名排序合并为一个逻辑包）；目录缺失/空返回 null */
    private String fileContent(String role) {
        Path roleDir = resolveRoleDir(role);
        if (roleDir == null || !Files.isDirectory(roleDir)) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        try (Stream<Path> s = Files.list(roleDir)) {
            List<Path> files = s.filter(Files::isRegularFile)
                    .filter(ExpertPackageService::isTextKnowledgeFile)
                    .sorted()
                    .toList();
            for (Path f : files) {
                try {
                    String c = Files.readString(f, StandardCharsets.UTF_8).trim();
                    if (!c.isEmpty()) {
                        parts.add(c);
                    }
                } catch (IOException e) {
                    log.warn("[ExpertPackage] 知识文件读取失败(跳过): {} error={}", f, e.getMessage());
                }
            }
        } catch (IOException e) {
            log.warn("[ExpertPackage] 知识目录读取失败: {} error={}", roleDir, e.getMessage());
        }
        if (parts.isEmpty()) {
            return null;
        }
        return String.join("\n\n", parts);
    }

    /** 角色知识文件数（status 观测用） */
    private int fileCountOf(String role) {
        return fileNamesOf(role).size();
    }

    /** 角色目录下的知识文件名（排序；无目录返回空） */
    private List<String> fileNamesOf(String role) {
        Path roleDir = resolveRoleDir(role);
        if (roleDir == null || !Files.isDirectory(roleDir)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(roleDir)) {
            return s.filter(Files::isRegularFile)
                    .filter(ExpertPackageService::isTextKnowledgeFile)
                    .map(p -> p.getFileName().toString())
                    .sorted()
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static boolean isTextKnowledgeFile(Path p) {
        String n = p.getFileName().toString().toLowerCase();
        return n.endsWith(".md") || n.endsWith(".txt") || n.endsWith(".json") || n.endsWith(".csv");
    }

    private Path resolveRoleDir(String role) {
        String base = baseDir();
        if (base == null || base.isBlank()) {
            return null;
        }
        return Path.of(base).toAbsolutePath().normalize().resolve(role);
    }

    private String baseDir() {
        if (reportProperties != null && reportProperties.getExpert() != null
                && reportProperties.getExpert().getBaseDir() != null
                && !reportProperties.getExpert().getBaseDir().isBlank()) {
            return reportProperties.getExpert().getBaseDir();
        }
        // 默认 ${user.dir}/knowledge
        return Path.of(System.getProperty("user.dir"), "knowledge").toString();
    }

    /** 内置模板内容（classpath resources/expert/*.md）。
     *  <p>文件名为无连字符的 AG01~AG05，角色常量为 AG-01~AG-05，拼接文件名时去掉连字符。 */
    private String builtinContent(String role) {
        String file = RESOURCE_PREFIX + (role == null ? role : role.replace("-", "")) + ".md";
        try (var in = getClass().getClassLoader().getResourceAsStream(file)) {
            if (in == null) {
                log.warn("[ExpertPackage] 内置模板未找到: {}（请确认 resources/expert/ 下有对应文件）", file);
                return null;
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (Exception e) {
            log.warn("[ExpertPackage] 内置模板读取失败: role={} error={}", role, e.getMessage());
            return null;
        }
    }

    /** 当前生效内容（文件系统或内置模板） */
    public String contentFor(String role) {
        return packages.get(role);
    }

    /** 当前来源：file=文件系统知识库，builtin=内置模板，none=均缺失 */
    public String sourceOf(String role) {
        if (fileContent(role) != null) {
            return "file";
        }
        return builtinContent(role) != null ? "builtin" : "none";
    }

    /** 内置模板内容（查看内置模板） */
    public String builtinOf(String role) {
        return builtinContent(role);
    }

    /** 重载单角色知识（文件/内置重读，无需重启） */
    public void reloadRole(String role) {
        String content = loadEffective(role);
        packages.put(role, content == null ? "" : content);
        log.info("[ExpertPackage] 角色知识重载: role={} 来源={} ({} 字符)", role, sourceOf(role),
                content == null ? 0 : content.length());
    }

    /** 重载全部知识桶（角色 + 共享；管理端运维 reload） */
    public void reloadAll() {
        for (String bucket : BUCKET_ORDER) {
            reloadRole(bucket);
        }
    }

    /** 知识库状态（管理端 status 观测：来源/文件数/文件清单/字符数/是否注入指引 + 根目录 + 注入开关） */
    public Map<String, Object> status() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String bucket : BUCKET_ORDER) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("role", bucket);
            m.put("roleName", SHARED_ROLE.equals(bucket) ? "共享知识（全局）" : ROLE_NAMES.get(bucket));
            m.put("source", sourceOf(bucket));
            m.put("fileCount", fileCountOf(bucket));
            m.put("files", fileNamesOf(bucket));
            String content = packages.get(bucket);
            m.put("chars", content == null ? 0 : content.length());
            // 共享知识不参与角色指引注入
            m.put("injectable", SHARED_ROLE.equals(bucket) ? Boolean.FALSE : isInjectable(content));
            out.put(bucket, m);
        }
        out.put("baseDir", baseDir());
        out.put("injectEnabled", isInjectEnabled());
        return out;
    }

    private boolean isInjectable(String content) {
        return content != null && !content.isBlank() && !content.contains(PLACEHOLDER_MARKER);
    }

    // ============================================================
    //  知识文件维护：上传 / 在线编辑 / 导出（管理端运维页配套）
    // ============================================================

    /** 上传/编辑仅支持 Markdown 文件 */
    private static final String UPLOAD_EXTENSION = ".md";
    /** 上传单文件大小上限（字节） */
    private static final long MAX_UPLOAD_BYTES = 1_000_000L;

    /** 保存上传的 .md 知识文件到 {base-dir}/{role}/；随后热重载该角色 */
    public String saveUploadedFile(String role, String originalName, byte[] content) {
        String fileName = sanitizeFileName(originalName);
        if (fileName == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "文件名非法：仅支持 .md 文件，且文件名不含路径/非法字符");
        }
        if (content == null || content.length == 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "文件内容为空");
        }
        if (content.length > MAX_UPLOAD_BYTES) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "文件超过 1MB 上限");
        }
        writeRoleFile(role, fileName, content);
        reloadRole(role);
        return fileName;
    }

    /** 在线编辑/新建 .md 知识文件（覆盖写入）；随后热重载该角色 */
    public String saveFile(String role, String fileName, String content) {
        String safeName = sanitizeFileName(fileName);
        if (safeName == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "文件名非法：仅支持 .md 文件，且文件名不含路径/非法字符");
        }
        if (content == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "文件内容不能为空");
        }
        writeRoleFile(role, safeName, content.getBytes(StandardCharsets.UTF_8));
        reloadRole(role);
        return safeName;
    }

    /** 导出角色知识：文件系统合并内容优先，无则内置模板；均无返回 null */
    public String exportRole(String role) {
        checkRole(role);
        return loadEffective(role);
    }

    /** 读取指定角色的 .md 知识文件内容（在线编辑预填）；文件不存在返回 null */
    public String readFileContent(String role, String fileName) {
        checkRole(role);
        String safeName = sanitizeFileName(fileName);
        if (safeName == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "文件名非法：仅支持 .md 文件");
        }
        Path roleDir = resolveRoleDir(role);
        if (roleDir == null || !Files.isDirectory(roleDir)) {
            return null;
        }
        try {
            Path target = roleDir.resolve(safeName).normalize();
            if (!target.startsWith(roleDir) || !Files.isRegularFile(target)) {
                return null;
            }
            return Files.readString(target, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "读取知识文件失败: " + e.getMessage());
        }
    }

    private void writeRoleFile(String role, String fileName, byte[] content) {
        checkRole(role);
        Path roleDir = resolveRoleDir(role);
        if (roleDir == null) {
            throw new ApiException(ErrorCode.CONFIG_INVALID, "知识库根目录未配置（report.expert.base-dir）");
        }
        try {
            Files.createDirectories(roleDir);
            Path target = roleDir.resolve(fileName).normalize();
            if (!target.startsWith(roleDir)) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "文件名非法（路径穿越被拒绝）");
            }
            Files.write(target, content);
            log.info("[ExpertPackage] 知识文件写入: role={} file={} bytes={}", role, fileName, content.length);
        } catch (IOException e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "知识文件写入失败: " + e.getMessage());
        }
    }

    private void checkRole(String role) {
        if (role == null || (!ROLE_ORDER.contains(role) && !SHARED_ROLE.equals(role))) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "无效角色: " + role + "（应为 AG-01~AG-05 或 SHARED）");
        }
    }

    /** 文件名消毒：取最后一段、去非法字符、仅允许 .md；非法返回 null */
    static String sanitizeFileName(String name) {
        if (name == null) {
            return null;
        }
        String base = name.replace('\\', '/');
        int slash = base.lastIndexOf('/');
        String file = (slash >= 0 ? base.substring(slash + 1) : base).trim();
        String cleaned = file.replaceAll("[^\\p{L}\\p{N}._\\-]", "_");
        if (cleaned.isEmpty() || cleaned.equals(".") || cleaned.equals("..")) {
            return null;
        }
        if (!cleaned.toLowerCase().endsWith(UPLOAD_EXTENSION)) {
            return null;
        }
        return cleaned;
    }

    /**
     * 注入角色知识库指引（TOOL_GUIDANCE 模式）。
     *
     * <p>不再把原则/案例正文整体注入；无角色 / 知识未填写（含占位符）/ 开关关闭 →
     * 原样返回，零副作用。注入内容为紧凑的角色身份 + 知识库寻道指引，引导 agent 调
     * {@code list_files}/{@code read_file} 按需读取。
     *
     * @param agentCode    agent 编码（用于查 DB role）
     * @param systemPrompt 已解析的 System Prompt
     * @return 注入指引后的 System Prompt（无注入时原样）
     */
    public String prepend(String agentCode, String systemPrompt) {
        if (agentCode == null || systemPrompt == null || systemPrompt.isBlank()) {
            return systemPrompt;
        }
        // A/B 对比开关：关闭则只走 DB 提示词，不注入角色指引
        if (!isInjectEnabled()) {
            return systemPrompt;
        }
        String role = resolveRole(agentCode);
        if (role == null || !packages.containsKey(role)) {
            return systemPrompt;
        }
        String pkg = packages.get(role);
        if (!isInjectable(pkg)) {
            return systemPrompt; // 空白/未填写模板不注入
        }
        String guidance = guidanceFor(role);
        String combined = guidance + "\n\n" + systemPrompt;
        log.info("[ExpertPackage] 注入知识库指引 agent={} role={} guidanceLen={} sysLen={}", agentCode, role,
                guidance.length(), systemPrompt.length());
        return combined;
    }

    /** 角色身份 + 知识库寻道指引（常量文案，非业务分支；开关开启时强制使用，关闭时不注入） */
    private String guidanceFor(String role) {
        String label = ROLE_NAMES.getOrDefault(role, role);
        return "## 角色知识库（强制使用）\n"
                + "你的角色：" + role + "（" + label + "）。\n"
                + "在生成【决策理由 / 冲稳保清单 / 院校取舍 / 专业取舍 / 结论总评 / 政策规则解读】等需要专家判断的板块时，"
                + "**必须**先调用知识库工具，禁止直接凭通用经验作答，顺序如下：\n"
                + "1. 先调用 list_files 查看知识库中可用的知识文件（含本角色目录 " + role + "/ 与共享目录 "
                + SHARED_ROLE + "/）；\n"
                + "2. 再调用 read_file 读取与当前板块最相关的知识文件（相对路径形如 " + role + "/xxx.md 或 "
                + SHARED_ROLE + "/xxx.md），严格依据专家包原则作答；\n"
                + "3. 共享目录（" + SHARED_ROLE + "/）的知识对所有角色可用，与角色知识同等效力；\n"
                + "4. 禁止编造文档中未提及的内容；在遵循知识库原则的同时，仍须严格遵守本提示词中既有的数据铁律与输出约束，"
                + "不得因引用知识库而违反它们；\n"
                + "5. 禁止一次性盲目读取所有文件，只读取必要的最小文件集合。";
    }

    /** 测试/运维覆盖：手工注册某角色知识（如测试注入真实内容） */
    void registerPackage(String role, String content) {
        if (role == null || content == null) return;
        packages.put(role, content);
    }

    /** 已加载角色数量（测试/观测用） */
    int packageCount() {
        return packages.size();
    }

    /** 测试注入仓库（无 Spring 上下文时） */
    void setAgentPromptRepository(AgentPromptRepository repository) {
        this.agentPromptRepository = repository;
    }

    /** 测试注入知识库根目录配置 */
    void setReportProperties(ReportProperties props) {
        this.reportProperties = props;
    }

    private String resolveRole(String agentCode) {
        String cached = roleCache.getIfPresent(agentCode);
        if (cached != null) return cached;
        if (agentPromptRepository == null) return null;
        try {
            String role = agentPromptRepository.findByAgentCode(agentCode)
                    .map(AgentPrompt::getRole)
                    .orElse(null);
            if (role != null && !role.isBlank()) {
                roleCache.put(agentCode, role);
            }
            return role;
        } catch (Exception e) {
            log.warn("[ExpertPackage] 角色解析失败(忽略): agent={} error={}", agentCode, e.getMessage());
            return null;
        }
    }

    // ============================================================
    //  专家包分段解析（V136 保留，供未来 HYBRID 模式复用；当前 TOOL_GUIDANCE 路径不使用）
    // ============================================================

    private static final ObjectMapper SECTION_MAPPER = new ObjectMapper();

    /** 解析 expert_sections JSON 数组（如 ["原则 1","案例 3"]）；非法/空返回 null（整包） */
    static List<String> parseSectionList(String raw) {
        try {
            List<String> list = SECTION_MAPPER.readValue(raw, new TypeReference<List<String>>() {});
            if (list == null) {
                return null;
            }
            return list.stream().filter(s -> s != null && !s.isBlank()).toList();
        } catch (Exception e) {
            return null;
        }
    }

    /** 从专家包中提取 base（全局约束/导言，恒注入）+ 指定段（原则/案例块），按包内顺序拼装 */
    static String selectSections(String pkg, List<String> keys) {
        Sectioned sp = parseSections(pkg);
        StringBuilder sb = new StringBuilder();
        if (sp.base() != null && !sp.base().isBlank()) {
            sb.append(sp.base().trim());
        }
        for (String key : keys) {
            String block = sp.sections().get(key);
            if (block == null || block.isBlank()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("\n\n");
            }
            sb.append(block.trim());
        }
        return sb.toString();
    }

    /** 段解析结果：base = 非原则/案例内容（全局约束/导言），sections = keyed 原则/案例块 */
    record Sectioned(String base, LinkedHashMap<String, String> sections) {}

    /** 把专家包按 "### 原则 N"/"### 案例 N" 拆分为 base + 各段（原则组等非段内容并入前一段） */
    static Sectioned parseSections(String pkg) {
        StringBuilder base = new StringBuilder();
        LinkedHashMap<String, String> sections = new LinkedHashMap<>();
        String currentKey = null;
        StringBuilder current = new StringBuilder();
        for (String line : pkg.split("\n", -1)) {
            String key = sectionKeyOf(line);
            if (key != null) {
                if (currentKey != null) {
                    sections.put(currentKey, current.toString().trim());
                }
                currentKey = key;
                current.setLength(0);
                current.append(line);
            } else if (currentKey != null) {
                current.append('\n').append(line);
            } else {
                base.append(line).append('\n');
            }
        }
        if (currentKey != null) {
            sections.put(currentKey, current.toString().trim());
        }
        return new Sectioned(base.toString().trim(), sections);
    }

    /** 行是否为段头：### 原则 N / ### 案例 N → 段键 "原则 N"/"案例 N" */
    static String sectionKeyOf(String line) {
        if (line == null) {
            return null;
        }
        Matcher m = Pattern.compile("^### (原则|案例) (\\d+)\\s*[：:]?").matcher(line);
        if (m.find()) {
            return m.group(1) + " " + m.group(2);
        }
        return null;
    }
}
