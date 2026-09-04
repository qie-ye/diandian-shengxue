package com.fkw.reportengine.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 报告引擎配置属性
 * 
 * 所有参数启动时校验，禁止负值/零值超时。
 * 动态参数通过Admin API修改 → 写Redis频道 → 各实例监听刷新。
 */
@Data
@Validated
@ConfigurationProperties(prefix = "diandian.report")
public class ReportProperties {

    /** 模板缓存模式: caffeine / redis / none */
    @NotNull
    private String templateCacheMode = "caffeine";

    /** PDF线程池大小 */
    @Min(1)
    @Max(32)
    private int pdfThreadPoolSize = 8;

    /** PDF线程池队列容量 */
    @Min(1)
    @Max(1000)
    private int pdfQueueCapacity = 200;

    /** AI调用超时(毫秒) */
    @Min(1000)
    @Max(60000)
    private int aiCallTimeoutMs = 10000;

    /** REMOTE数据源调用超时(毫秒) */
    @Min(1000)
    @Max(30000)
    private int remoteCallTimeoutMs = 5000;

    /** 字体路径 */
    @NotEmpty
    private String fontPath = "/opt/fonts/";

    /** 是否启用开发模式（关闭模板缓存） */
    private boolean devMode = false;

    /** PDF print 覆盖层开关（旧域移动端模板 HTML↔PDF 差距收敛，默认开；关闭则按原 OpenHTMLToPDF 直渲） */
    private boolean pdfPrintCssEnabled = true;

    /** Chromium PDF 渲染配置（TASK-PDF-11；服务 shengxue_G1；实测线上可用内存 2.35G → 并发 1 起步） */
    @Valid
    private ChromiumConfig chromium = new ChromiumConfig();

    /** 是否强制校验模板变量（校验失败阻止保存） */
    private boolean variableValidationEnforced = true;

    /** 灰度配置 */
    private GrayConfig gray = new GrayConfig();

    /** 缓存配置 */
    private CacheConfig cache = new CacheConfig();

    /** MinIO文件存储配置 */
    private MinioConfig minio = new MinioConfig();

    /** 生成时间仪式感配置（运营可动态调整，Redis 覆盖；yml 为兜底默认） */
    @Valid
    private GenTimeConfig generationTime = new GenTimeConfig();

    /** 测试专用秒级等待（仅测试 profile 生效，优先级最高，规避分钟粒度无法跑集成测试） */
    @Min(1)
    @Max(3600)
    private Integer overrideSeconds;

    /** 本地文件知识库（轻量级：不引入向量库，知识以 .md 文件维护，agent 经 list_files/read_file 工具按需寻道读取） */
    @Valid
    private ExpertKbConfig expert = new ExpertKbConfig();

    @Data
    public static class GrayConfig {
        /** 默认灰度比例 */
        @Min(0)
        @Max(100)
        private int defaultPercent = 0;
    }

    @Data
    public static class CacheConfig {
        /** L1 Caffeine TTL(分钟) */
        @Min(1)
        private int l1TtlMinutes = 10;

        /** L2 Redis TTL(分钟) */
        @Min(1)
        private int l2TtlMinutes = 60;

        /** 缓存互斥锁TTL(秒) */
        @Min(1)
        @Max(30)
        private int lockTtlSeconds = 5;
    }

    @Data
    public static class ChromiumConfig {
        /** 是否启用 Chromium 引擎（false = resolve 到 chromium 时直接报错回退，一键回退开关） */
        private boolean enabled = true;
        /** 自定义 Chromium 可执行文件路径（空 = Playwright 默认浏览器缓存；生产可指系统 Chrome） */
        private String executablePath = "";
        /** 启动参数（root 环境需 --no-sandbox；容器可加 --disable-dev-shm-usage） */
        private List<String> args = new ArrayList<>(List.of("--no-sandbox", "--disable-dev-shm-usage", "--disable-gpu"));
        /** 最大并发页面数（实测线上可用内存 2.35G / 无 swap → 默认 1，压测后上调） */
        @Min(1)
        @Max(32)
        private int maxConcurrentPages = 1;
        /** 页面操作超时（秒） */
        @Min(1)
        @Max(120)
        private int timeoutSeconds = 30;
        /** Playwright 浏览器缓存路径（生产固定如 /opt/playwright；空=默认 ~/.cache/ms-playwright） */
        private String browsersPath = "";
    }

    @Data
    public static class MinioConfig {
        /** 是否启用MinIO */
        private boolean enabled = true;

        /** MinIO服务端点 */
        @NotEmpty
        private String endpoint = "http://localhost:9000";

        /** 访问密钥 */
        @NotEmpty
        private String accessKey = "minioadmin";

        /** 秘密密钥 */
        @NotEmpty
        private String secretKey = "minioadmin";

        /** 存储桶名 */
        @NotEmpty
        private String bucket = "diandian-reports";

        /** CDN域名（返回给前端的URL前缀） */
        private String cdnDomain = "";

        /** 预签名URL过期时间(小时) */
        @Min(1)
        @Max(168)
        private int presignedExpiryHours = 24;

        /** 上传超时(秒) */
        @Min(1)
        @Max(300)
        private int uploadTimeoutSeconds = 30;
    }

    /** 本地文件知识库配置（report.expert.*，对应 ExpertPackageService / KnowledgeFileTool） */
    @Data
    public static class ExpertKbConfig {
        /** 知识库根目录：运维直接按角色放 AG-01~AG-05/*.md。空 = ${user.dir}/knowledge（目录缺失时回退 classpath 内置模板） */
        private String baseDir = "";

        /** read_file 单文件读取上限（字符），超限截断并提示，防大文件撑爆上下文 */
        @Min(1024)
        @Max(5_000_000)
        private int readMaxBytes = 200_000;
    }
}
