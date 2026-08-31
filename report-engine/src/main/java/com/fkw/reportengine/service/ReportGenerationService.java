package com.fkw.reportengine.service;

import com.fkw.common.ErrorCode;
import com.fkw.common.ApiException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.reportengine.appscope.agent.AgentConfig;
import com.fkw.reportengine.appscope.agent.AiResult;
import com.fkw.reportengine.appscope.agent.ReportContext;
import com.fkw.reportengine.appscope.bridge.AgentScopeBridge;
import com.fkw.reportengine.appscope.orchestrator.GenericAgentOrchestrator;
import com.fkw.reportengine.audit.ReportAuditService;
import com.fkw.reportengine.client.EnergyBeanClient;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import com.fkw.reportengine.config.CeremonyPacer;
import com.fkw.reportengine.config.GenerationTimeConfigService;
import com.fkw.reportengine.config.ProgressPolicy;
import com.fkw.reportengine.config.ReportProperties;
import com.fkw.reportengine.config.VisibleTimeExtender;
import org.springframework.jdbc.core.JdbcTemplate;
import com.fkw.reportengine.controller.ReportUserController;
import com.fkw.reportengine.datasource.DataSourceAdapterRegistry;
import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.entity.ReportGenerationLog;
import com.fkw.reportengine.render.PdfQualityChecker;
import com.fkw.reportengine.render.PdfRenderOptions;
import com.fkw.reportengine.render.PdfRenderer;
import com.fkw.reportengine.render.PdfRendererRegistry;
import com.fkw.reportengine.render.TemplateRenderer;
import com.fkw.reportengine.repository.ReportGenerationLogRepository;
import com.fkw.reportengine.storage.FileStorageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;

/**
 * 报告生成服务
 *
 * 核心流程编排:
 * 1. 幂等校验（同用户+模板+等级 5s内去重）
 * 2. 加载模板（L1 Caffeine → L2 Redis → L3 MySQL）
 * 3. 并行执行数据源适配器（SQL_LOCAL < 100ms / REMOTE < 5s）
 * 4. 变量契约校验
 * 5. FreeMarker渲染HTML
 * 6. OWASP安全净化
 * 7. AI内容生成（AgentScope Agent）
 * 8. PDF生成 + MinIO上传
 * 9. 更新任务状态 + 埋点 + 通知
 *
 * 降级路径:
 * - L1: 数据部分缺失 → AI标注"暂无数据"
 * - L2: AI格式不合法 → 重试1次 → fallback_text
 * - L3: AI全部失败 → 纯数据表格版报告
 * - L4: PDF生成失败 → 返回HTML供浏览器查看
 *
 * 状态存储: Redis Hash (7天过期) + 内存L1缓存
 * 线程池: 优雅关闭(PreDestroy等待60s)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportGenerationService {

    private final TemplateService templateService;
    private final DataSourceAdapterRegistry adapterRegistry;
    private final ReportProperties reportProperties;
    private final StringRedisTemplate redisTemplate;
    /** PDF 渲染器注册表（引擎由 t_report_template.pdf_engine 配置驱动，AGENTS.md 红线：禁 templateCode 字面量分支） */
    private final PdfRendererRegistry pdfRendererRegistry;

    /** PDF 质量检测（非空/页数>0/上限/A4；失败降级 HTML + 结构化日志，禁静默空 PDF） */
    private final PdfQualityChecker pdfQualityChecker;
    /** 生成时间仪式感配置服务（运营可动态调整） */
    private final GenerationTimeConfigService generationTimeConfigService;
    /** 动态延长 visibleTimeDisplay（超时防卡壳，限次、不回写） */
    private final VisibleTimeExtender visibleTimeExtender;

    /** 文件存储服务（MinIO，可选） */
    @Autowired(required = false)
    private FileStorageService fileStorageService;

    /** 生成日志仓库（可选） */
    @Autowired(required = false)
    private ReportGenerationLogRepository generationLogRepository;

    /** AgentScope桥接（可选，用于AI推理） */
    @Autowired(required = false)
    private AgentScopeBridge agentScopeBridge;

    /** ATB 渲染服务（T3-2：ATB 模板用 BuilderRenderService 渲染组件树；字段注入避免构造器签名破坏） */
    @Autowired(required = false)
    private com.fkw.reportengine.atb.render.BuilderRenderService builderRenderService;

    /** ATB 数据源装配器（T3-2：执行 data_source_config REMOTE → 硬数据进 data） */
    @Autowired(required = false)
    private com.fkw.reportengine.atb.AtbDataAssembler atbDataAssembler;

    /** ATB 模板仓库（T3-2：渲染读组件树 content） */
    @Autowired(required = false)
    private com.fkw.reportengine.repository.AtbTemplateRepository atbTemplateRepository;

    /** 数字回检器（T6：报告数字质检——防幻觉三铁律，Agent 不产数/数字可追溯/估算必标注） */
    @Autowired(required = false)
    private com.fkw.reportengine.reportcheck.ReportNumberBackchecker reportNumberBackchecker;

    /** 配置化 Agent 编排器（可选：降级板块重新生成时用于选择性重跑 Agent） */
    @Autowired(required = false)
    private GenericAgentOrchestrator genericOrchestrator;

    /** 能量豆客户端（可选） */
    @Autowired(required = false)
    private EnergyBeanClient energyBeanClient;

    /** Redisson分布式锁客户端（可选） */
    @Autowired(required = false)
    private RedissonClient redissonClient;

    /** 审计服务（可选） */
    @Autowired(required = false)
    private ReportAuditService auditService;

    /** 内容兜底失败人工干预站内信服务（可选，缺失不阻断） */
    @Autowired(required = false)
    private ReportInterventionService interventionService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final TemplateRenderer templateRenderer;
    private final JdbcTemplate jdbcTemplate;

    /** 生成任务线程池 */
    @Qualifier("generateExecutor")
    private final Executor generateExecutor;

    /** PDF生成线程池 */
    @Qualifier("pdfExecutor")
    private final Executor pdfExecutor;

    /** 任务状态Redis Key前缀 */
    private static final String TASK_KEY_PREFIX = "report:task:";
    /** 任务状态过期时间（7天） */
    private static final long TASK_TTL_DAYS = 7;

    /** 内存L1缓存(仅加速读, 1小时过期, 避免长期OOM) */
    private final com.github.benmanes.caffeine.cache.Cache<String, ReportUserController.TaskStatus> taskCache =
        com.github.benmanes.caffeine.cache.Caffeine.newBuilder()
            .maximumSize(10000)
            .expireAfterWrite(1, TimeUnit.HOURS)
            .recordStats()
            .build();

    /**
     * 提交生成任务
     *
     * 流程:
     * 1. 快速幂等校验 (Redis SET NX, 5s)
     * 2. 分布式锁内创建taskId + 记录幂等键 (锁仅保护临界区)
     * 3. 锁外: 能量豆预扣 + 异步派发
     *
     * 幂等性: 同templateCode+studentId+level 5秒内返回同一个taskId
     */
    public String submitGenerate(ReportUserController.GenerateRequest request) {
        validateSnapshotRequest(request);
        validateSnapshotIntegrity(request);

        String idempotencyKey = buildIdempotencyKey(request);

        String existingTaskId = checkIdempotency(idempotencyKey);
        if (existingTaskId != null) {
            log.info("[ReportGenerationService] 幂等命中, 返回已有taskId={}, key={}", existingTaskId, idempotencyKey);
            return existingTaskId;
        }

        // 生成时间仪式感: 仅在 submit 时刻解析一次（含绝对时间戳，禁止复用）
        GenerationTimeConfigService.ResolvedResult resolved =
                generationTimeConfigService.resolve(request.getTemplateCode(), request.getLevel());

        // 运营审核: 生成完成后等待人工放行（超时自动放行）。visibleTimeDisplay 叠加审核时长，
        // 用户端进度条从一开始按"生成+审核"总时长平滑铺；visibleTimeOriginal 仍为生成节拍基准（pacing 不变）。
        GenerationTimeConfigService.ReviewConfig reviewConfig =
                generationTimeConfigService.resolveReview(request.getTemplateCode(), request.getLevel());

        String taskId = createTaskWithLock(request, idempotencyKey);

        // 仪式感开启时顺延幂等TTL，覆盖等待期重复提交返回同一taskId（防重复扣能量豆）
        maybeExtendIdempotencyTtl(idempotencyKey, resolved);

        int energyCost = resolveEnergyCost(request.getLevel());

        deductAndDispatch(request, taskId, energyCost, resolved, reviewConfig);
        return taskId;
    }

    /**
     * 前端快照模式参数校验（fail-fast，不创建任务）。
     * <p>
     * 仅当请求携带了前端快照数据（sxpg / scores / xkpt / interest 任一非空）时，要求 student 必传——基础数据缺失报告无从生成。
     * 走 dataView 的旧模板（如 zhiyuan_*，不传这些字段）不受影响。
     */
    private void validateSnapshotRequest(ReportUserController.GenerateRequest request) {
        boolean snapshotMode = request.getSxpg() != null || request.getScores() != null
                || request.getXkpt() != null || request.getInterest() != null
                || request.getDysx() != null || request.getProfile() != null
                || request.getXqzd() != null;
        if (!snapshotMode) {
            return;
        }
        if (request.getStudent() == null || request.getStudent().isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_MISSING.getCode(), "缺少必填参数: student（前端快照模式必须携带学生档案）");
        }
    }

    /**
     * 信任边界校验（v1.3.1，低成本兜底）：请求体快照模式下数据客户端可控，
     * 对关键数值字段做合理性校验，异常则拒绝并记 warn（不创建任务）。
     * <p>
     * 校验项：
     * <ol>
     *   <li>单科分数不超科目满分上限（默认 150）；</li>
     *   <li>同场考试 student.totalScore 与 scores[].totalScore 不一致超阈值（默认 ±30）→ 拒绝。</li>
     * </ol>
     * 若 scores 为空或字段缺失则跳过（可选增强不阻塞）。
     */
    private void validateSnapshotIntegrity(ReportUserController.GenerateRequest request) {
        if (request.getScores() == null || request.getScores().isEmpty()) {
            return;
        }
        int subjectMax = 150;
        int totalTolerance = 30;
        Map<String, Object> student = request.getStudent();
        for (Map<String, Object> exam : request.getScores()) {
            Object totalScore = exam.get("totalScore");
            // 1) 同场总分与 student.totalScore 一致性
            if (student != null && totalScore instanceof Number st) {
                Object stuTotal = student.get("totalScore");
                if (stuTotal instanceof Number stu) {
                    double diff = Math.abs(stu.doubleValue() - st.doubleValue());
                    if (diff > totalTolerance) {
                        log.warn("[ReportGenerationService] 快照数据不一致(totalScore差异超阈值): student={}, score={}, diff={}",
                                stu, st, diff);
                        throw new ApiException(ErrorCode.PARAM_INVALID.getCode(),
                                "快照数据异常: 总分与成绩明细不一致（差异超过" + totalTolerance + "分）");
                    }
                }
            }
            // 2) 单科分数上限
            Object subjList = exam.get("scores");
            if (subjList instanceof List<?> items) {
                for (Object item : items) {
                    if (item instanceof Map<?, ?> m && m.get("score") instanceof Number sc) {
                        if (sc.doubleValue() > subjectMax) {
                            log.warn("[ReportGenerationService] 快照数据异常(单科超上限): score={}, subject={}",
                                    sc, m.get("subjectName"));
                            throw new ApiException(ErrorCode.PARAM_INVALID.getCode(),
                                    "快照数据异常: 单科分数超出上限(" + subjectMax + "分)");
                        }
                    }
                }
            }
        }
    }

    /**
     * 幂等 TTL 条件顺延：仅当仪式感开启（enabled && 参考时长>0）才顺延到 visibleTimeOriginal+5min；
     * 关闭/实时场景保持原 5 秒语义，避免实时模式下报告完成却被幂等锁锁住无法重新生成。
     */
    private void maybeExtendIdempotencyTtl(String idempotencyKey,
                                           GenerationTimeConfigService.ResolvedResult resolved) {
        if (resolved == null || !resolved.isEnabled() || resolved.getReferenceSeconds() <= 0) {
            return;
        }
        long remain = resolved.getVisibleTimeOriginal() - System.currentTimeMillis();
        long ttlMs = Math.max(5_000L, remain + 5 * 60_000L);
        try {
            redisTemplate.expire(idempotencyKey, Duration.ofMillis(ttlMs));
            log.info("[ReportGenerationService] 幂等TTL顺延至: key={}, ttl={}ms", idempotencyKey, ttlMs);
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 幂等TTL顺延失败(降级): {}", e.getMessage());
        }
    }

    /**
     * 构建幂等Key: templateCode:studentId:level[:snapshotHash]
     * <p>
     * v1.3.1 核心链路改动：追加快照摘要（student/sxpg/scores/xkpt/interest/dysx/profile/xqzd
     * + subjectType/subjectCombination/batch/province/schoolName/gkInfoId 稳定 JSON 的 SHA-256 前 12 位）。
     * 用户修改成绩/测评/选科/定位/批次等任何影响报告数据的维度后重提 → hash 变化 → 命中不同幂等 key → 生成新报告；
     * 相同数据重提 → hash 相同 → 命中同一 key → 返回同一 taskId（不重复扣能量豆）。
     * <p>
     * v1.3.2 修复：原 hash 遗漏 sxpg（升学评估定位快照）与选科等基础参数——用户改定位/选科后
     * hash 不变 → 幂等命中旧 taskId → 新请求被吞（表现为列表遗漏 + 返回旧报告内容）。
     */
    private String buildIdempotencyKey(ReportUserController.GenerateRequest request) {
        String base = String.format("generate:%s:%d:%d",
                request.getTemplateCode(), request.getStudentId(), request.getLevel());
        String discriminator = idempotencyDiscriminator(request);
        return discriminator.isEmpty() ? base : base + ":" + discriminator;
    }

    /**
     * 幂等/锁的区分维度：用于把“同一学生连续生成的多份不同报告”区分开，避免被旧模板
     * 退化为 templateCode:studentId:level 的幂等键合并（表现为列表遗漏 + 内容错乱）。
     * <p>
     * 维度 = 快照摘要（含 sxpg 定位快照 + 选科/批次/省份/gkInfoId 等全部数据维度） + reportTitle。
     * 任一变化（改数据 / 改选科 / 改定位 / 换报告名再生成一份）→ 不同 key → 生成新报告；
     * 真正重复的提交（同数据 + 同 reportTitle）才命中同一键 → TTL 内去重防重复扣豆。
     * <p>
     * 快照与标题皆空（极简提交）时退化为 gkInfoId 兜底，再空则返回空串保持原语义。
     * 注意：v1.3.2 前的"hash 优先级短路 reportTitle"缺陷——同数据换标题再生成会被旧
     * taskId 吞掉（TTL 顺延后窗口达分钟级），本次已并入维度修复。
     */
    private String idempotencyDiscriminator(ReportUserController.GenerateRequest request) {
        String hash = snapshotHash(request);
        String title = request.getReportTitle() != null ? request.getReportTitle().trim() : "";
        if (hash.isEmpty() && title.isEmpty()) {
            return request.getGkInfoId() != null ? "gk" + request.getGkInfoId() : "";
        }
        return hash + ":t:" + title;
    }

    /**
     * 快照数据稳定摘要：序列化全部影响报告数据的请求维度，排除可变字段（reportTitle 等非数据源），
     * SHA-256 前 12 位十六进制。
     * <p>
     * 维度集合（v1.3.2 对齐 validateSnapshotRequest 并补齐基础参数）：
     * <ul>
     *   <li>快照字段：student / sxpg（升学评估定位，原遗漏项）/ scores / xkpt / interest / dysx / profile / xqzd；</li>
     *   <li>基础参数：subjectType / subjectCombination（选科）/ batch / province / schoolName / gkInfoId。</li>
     * </ul>
     * 任一维度变化 → hash 变化 → 新幂等 key → 生成新报告（防"改选科/定位后仍返回旧报告"）。
     */
    private String snapshotHash(ReportUserController.GenerateRequest request) {
        try {
            Map<String, Object> payload = new java.util.LinkedHashMap<>();
            payload.put("student", request.getStudent());
            payload.put("sxpg", request.getSxpg());
            payload.put("scores", request.getScores());
            payload.put("xkpt", request.getXkpt());
            payload.put("interest", request.getInterest());
            payload.put("dysx", request.getDysx());
            payload.put("profile", request.getProfile());
            payload.put("xqzd", request.getXqzd());
            payload.put("subjectType", request.getSubjectType());
            payload.put("subjectCombination", request.getSubjectCombination());
            payload.put("batch", request.getBatch());
            payload.put("province", request.getProvince());
            payload.put("schoolName", request.getSchoolName());
            payload.put("gkInfoId", request.getGkInfoId());
            boolean any = request.getStudent() != null || request.getSxpg() != null
                    || request.getScores() != null || request.getXkpt() != null
                    || request.getInterest() != null || request.getDysx() != null
                    || request.getProfile() != null || request.getXqzd() != null
                    || request.getSubjectType() != null || request.getSubjectCombination() != null
                    || request.getBatch() != null || request.getProvince() != null
                    || request.getSchoolName() != null || request.getGkInfoId() != null;
            if (!any) {
                return "";
            }
            String json = objectMapper.writeValueAsString(payload);
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 6; i++) {
                sb.append(String.format("%02x", digest[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 快照摘要计算失败(降级为不含摘要的幂等 key): {}", e.getMessage());
            return "";
        }
    }

    /**
     * 分布式锁保护临界区: idempotency二次检查 → taskId生成 → 幂等键写入
     * 锁仅保护这里的竞态窗口，不涵盖能量豆扣费和异步派发。
     */
    private String createTaskWithLock(ReportUserController.GenerateRequest request, String idempotencyKey) {
        String lockKey = "report:lock:" + idempotencyKey;
        RLock lock = redissonClient != null ? redissonClient.getLock(lockKey) : null;

        try {
            if (lock != null && !lock.tryLock(1, 30, TimeUnit.SECONDS)) {
                log.warn("[ReportGenerationService] 分布式锁获取失败: lockKey={}", lockKey);
                return checkIdempotencyOrThrow(idempotencyKey);
            }

            // 二次校验: 获锁后可能已有其他请求创建了任务
            String existing = checkIdempotency(idempotencyKey);
            if (existing != null) {
                return existing;
            }

            String taskId = UUID.randomUUID().toString().replace("-", "");
            redisTemplate.opsForValue().set(idempotencyKey, taskId, Duration.ofSeconds(5));
            return taskId;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("[ReportGenerationService] 锁等待被中断: lockKey={}", lockKey);
            return checkIdempotencyOrThrow(idempotencyKey);
        } finally {
            if (lock != null && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 能量豆预扣（强约束）+ 任务状态初始化 + 异步派发生成任务
     *
     * 预扣失败（余额不足/能量豆服务异常）时直接抛出异常拒绝生成，任务状态与PENDING日志均不落库；
     * 同时清理幂等键，保证用户补足能量豆后可立即重试。
     */
    private void deductAndDispatch(ReportUserController.GenerateRequest request, String taskId, int energyCost,
                                   GenerationTimeConfigService.ResolvedResult resolved,
                                   GenerationTimeConfigService.ReviewConfig reviewConfig) {
        tryDeductEnergyOrThrow(request, energyCost, taskId);

        ReportUserController.TaskStatus status = new ReportUserController.TaskStatus();
        status.setTaskId(taskId);
        status.setStatus("PENDING");
        status.setProgressPercent(0);
        status.setCreateTime(System.currentTimeMillis());
        // 仪式感开启才记录 visibleTimeOriginal（finalize 延迟只认它，永不延长）；关闭=完即见(null)
        if (resolved != null && resolved.isEnabled() && resolved.getReferenceSeconds() > 0) {
            status.setVisibleTimeOriginal(resolved.getVisibleTimeOriginal());
            status.setVisibleTimeDisplay(resolved.getVisibleTimeDisplay());
        }
        // 运营审核：visibleTimeDisplay 叠加审核时长（进度总时长=生成+审核），reviewSeconds 供 finalize 计算截止
        if (reviewConfig != null && reviewConfig.isEnabled() && reviewConfig.getReviewSeconds() > 0) {
            status.setReviewStatus("PENDING");
            status.setReviewSeconds((long) reviewConfig.getReviewSeconds());
            if (status.getVisibleTimeDisplay() != null) {
                status.setVisibleTimeDisplay(status.getVisibleTimeDisplay() + reviewConfig.getReviewSeconds() * 1000L);
            } else {
                // 仪式感关闭但开启审核：以"生成完成时刻+审核时长"为进度总时长，保证进度平滑而非卡死
                status.setVisibleTimeDisplay(status.getCreateTime() + reviewConfig.getReviewSeconds() * 1000L);
            }
        }
        status.setVisibleStatus("no");
        saveTaskStatus(taskId, status);

        // 生成时间仪式感: submit 即落一条 PENDING 日志记录（含 visible_time），
        // 历史列表可展示"生成中"卡片；finalize 时 ON DUPLICATE 更新为 SUCCESS，失败更新为 FAILED
        insertPendingLog(request, taskId, resolved);

        executeGenerate(taskId, request)
                .subscribeOn(Schedulers.boundedElastic())
                .subscribe(
                        v -> {},
                        e -> onGenerateFailed(taskId, request, energyCost, e)
                );
    }

    /**
     * submit 时插入 PENDING 日志记录（非致命：失败仅记录日志，不阻断生成）
     */
    private void insertPendingLog(ReportUserController.GenerateRequest request, String taskId,
                                  GenerationTimeConfigService.ResolvedResult resolved) {
        try {
            Long visibleTime = resolved != null && resolved.isEnabled() && resolved.getReferenceSeconds() > 0
                    ? resolved.getVisibleTimeOriginal() : null;
            jdbcTemplate.update("""
                INSERT INTO t_report_generation_log
                  (task_id, template_code, template_id, template_version, student_id, user_id,
                   level, status, report_title, visible_time, created_at, updated_at)
                VALUES (?, ?, 0, '', ?, ?, ?, 'PENDING', ?, ?, NOW(), NOW())
                """, taskId, request.getTemplateCode(), request.getStudentId(), request.getUserId(),
                request.getLevel() != null ? request.getLevel() : 1,
                request.getReportTitle() != null ? request.getReportTitle() : "", visibleTime);
        } catch (Exception e) {
            log.warn("[ReportGenerationService] PENDING日志落库失败(非致命): taskId={}, error={}", taskId, e.getMessage());
        }
    }

    /**
     * 生成失败回调：退款 + 更新状态 + 通知用户
     */
    private void onGenerateFailed(String taskId, ReportUserController.GenerateRequest request,
                                  int energyCost, Throwable e) {
        log.error("[ReportGenerationService] 生成失败: taskId={}, error={}", taskId, e.getMessage(), e);
        tryRefundEnergy(request.getUserId(), energyCost, taskId);
        // 日志记录置为 FAILED，避免 PENDING 永远卡在"生成中"
        try {
            jdbcTemplate.update("UPDATE t_report_generation_log SET status='FAILED', updated_at=NOW() WHERE task_id=?", taskId);
        } catch (Exception ex) {
            log.warn("[ReportGenerationService] 日志置FAILED失败(非致命): taskId={}, error={}", taskId, ex.getMessage());
        }
        ReportUserController.TaskStatus fs = getTaskStatus(taskId);
        if (fs != null) {
            fs.setStatus("FAILED");
            fs.setErrorMsg(e.getMessage());
            fs.setProgressPercent(0);
            saveTaskStatus(taskId, fs);
        }
        notifyUser(taskId, request.getUserId(), false, "报告生成失败: " + e.getMessage());
    }

    private String checkIdempotencyOrThrow(String idempotencyKey) {
        String existing = checkIdempotency(idempotencyKey);
        if (existing != null) return existing;
        throw new ApiException(ErrorCode.GENERATE_DUPLICATE.getCode(), "正在生成中，请勿重复提交");
    }

    /**
     * 查询任务状态（健壮性增强：内存/Redis 缺失时从 DB 恢复）
     * <p>
     * 引擎重启后内存态丢失：已完成任务从 DB 恢复为 SUCCESS（报告可继续打开，html 走 /html 的 DB 兜底）；
     * 生成中任务（孤儿）标记为 FAILED 并提示重新生成，避免前端永久"生成中"/"任务不存在"。
     */
    public ReportUserController.TaskStatus queryStatus(String taskId) {
        ReportUserController.TaskStatus status = getTaskStatus(taskId);
        if (status == null) {
            status = recoverFromDb(taskId);
            if (status == null) {
                throw new ApiException(ErrorCode.TEMPLATE_NOT_FOUND.getCode(), "任务不存在: " + taskId);
            }
            try {
                saveTaskStatus(taskId, status);
            } catch (Exception e) {
                log.warn("[ReportGenerationService] 恢复状态写缓存失败(非致命): taskId={}", taskId);
            }
        }
        return applyDisplay(status, taskId);
    }

    /**
     * 状态 DB 恢复兜底（引擎重启后内存态丢失）。
     * SUCCESS → 恢复为可打开；PENDING/GENERATING → 孤儿，DB 标记 FAILED 并提示重生成；其余原样。
     * 无 DB 行 → 返回 null（调用方抛"任务不存在"）。
     */
    private ReportUserController.TaskStatus recoverFromDb(String taskId) {
        if (generationLogRepository == null) {
            return null;
        }
        try {
            java.util.Optional<ReportGenerationLog> opt = generationLogRepository.findByTaskId(taskId);
            if (opt.isEmpty()) {
                return null;
            }
            ReportGenerationLog log = opt.get();
            ReportUserController.TaskStatus st = new ReportUserController.TaskStatus();
            st.setTaskId(taskId);
            st.setPdfUrl(log.getPdfUrl());
            st.setCreateTime(log.getCreatedAt() != null ? toEpochMs(log.getCreatedAt()) : null);
            // 运营审核状态从 DB 恢复（重启后 Redis 丢失，避免审核中的报告被误判为立即可见）
            st.setReviewStatus(log.getReviewStatus());
            st.setReviewUntil(log.getReviewUntil());
            if (log.getStatus() == ReportGenerationLog.GenerationStatus.SUCCESS) {
                st.setStatus("SUCCESS");
                st.setProgressPercent("PENDING".equals(log.getReviewStatus()) ? 95 : 100);
                st.setVisibleStatus("PENDING".equals(log.getReviewStatus()) ? "no" : "yes");
            } else if (log.getStatus() == ReportGenerationLog.GenerationStatus.PENDING
                    || log.getStatus() == ReportGenerationLog.GenerationStatus.GENERATING) {
                // 引擎重启中断的孤儿任务：DB 标记 FAILED + 返回中断提示
                markOrphanFailed(taskId);
                st.setStatus("FAILED");
                st.setProgressPercent(100);
                st.setVisibleStatus("no");
                st.setErrorMsg("任务中断（引擎重启），请重新生成");
            } else {
                st.setStatus(log.getStatus() != null ? log.getStatus().name() : "FAILED");
                st.setProgressPercent(log.getStatus() == ReportGenerationLog.GenerationStatus.FAILED ? 100 : 0);
                st.setVisibleStatus("no");
            }
            return st;
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 状态DB恢复失败: taskId={}, error={}", taskId, e.getMessage());
            return null;
        }
    }

    /** 孤儿 PENDING/GENERATING 标记为 FAILED（引擎重启中断），避免前端永久"生成中" */
    private void markOrphanFailed(String taskId) {
        markOrphanFailed(taskId, "任务中断（引擎重启），请重新生成");
    }

    /** 孤儿 PENDING/GENERATING 标记为 FAILED（可自定义失败原因） */
    private void markOrphanFailed(String taskId, String reason) {
        if (jdbcTemplate == null) {
            return;
        }
        try {
            int rows = jdbcTemplate.update(
                    "UPDATE t_report_generation_log SET status=?, error_msg=?, completed_at=NOW(), updated_at=NOW() "
                            + "WHERE task_id=? AND status IN ('PENDING','GENERATING')",
                    "FAILED", reason, taskId);
            if (rows > 0) {
                log.info("[ReportGenerationService] 孤儿任务标记 FAILED: taskId={}", taskId);
            }
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 孤儿任务标记失败(非致命): taskId={}, error={}", taskId, e.getMessage());
        }
    }

    /**
     * 超时清扫入口：将卡死的 PENDING/GENERATING 任务置为 FAILED（DB + Redis 双写）。
     *
     * <p>场景：引擎发布/重启中断了在途生成任务，但 Redis 里陈旧的"生成中"态仍存活（TTL 7 天），
     * queryStatus 会一直返回旧态，永远走不到 {@link #recoverFromDb} 的孤儿清理，前端进度条永久卡死。
     * 这里 DB 置 FAILED 的同时把 Redis 任务态也覆写为 FAILED，保证用户下次轮询立即返回失败。
     *
     * @param taskId 任务ID
     * @param reason 失败原因（为空时使用默认文案）
     */
    public void failStuckTask(String taskId, String reason) {
        String safeReason = (reason == null || reason.isBlank()) ? "生成超时（任务中断），请重新生成" : reason;
        markOrphanFailed(taskId, safeReason);
        try {
            ReportUserController.TaskStatus st = getTaskStatus(taskId);
            if (st != null && !("SUCCESS".equals(st.getStatus()) || "SUCCESS_HTML_ONLY".equals(st.getStatus()))) {
                st.setStatus("FAILED");
                st.setErrorMsg(safeReason);
                st.setProgressPercent(100);
                st.setVisibleStatus("no");
                saveTaskStatus(taskId, st);
                log.warn("[ReportGenerationService] 卡死任务 Redis 态已置 FAILED: taskId={}, reason={}", taskId, safeReason);
            } else if (st != null) {
                // DB 判定为孤儿但 Redis 已是成功态（极端不一致）：以清扫结果为准，清除缓存态
                redisTemplate.delete(TASK_KEY_PREFIX + taskId);
                log.warn("[ReportGenerationService] 卡死任务缓存态与DB不一致，已清除 Redis 态: taskId={}", taskId);
            }
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 卡死任务 Redis 态处理失败(非致命): taskId={}, error={}", taskId, e.getMessage());
        }
    }

    /**
     * 应用展示层：动态延长 visibleTimeDisplay（仅展示，不回写 original）+
     * 时间平滑进度（单调不减，峰值存 Redis）+ visibleStatus 按真实状态判定。
     * 返回的是副本，不污染缓存中的任务状态对象。
     */
    private ReportUserController.TaskStatus applyDisplay(ReportUserController.TaskStatus status, String taskId) {
        long now = System.currentTimeMillis();
        if (status.getVisibleTimeOriginal() != null) {
            boolean extended = visibleTimeExtender.tryExtend(status);
            if (extended) {
                saveTaskStatus(taskId, status);
            }
        }
        // 运营审核：超时自动放行（懒判定，幂等；DB 兜底由定时扫表负责）
        if ("PENDING".equals(status.getReviewStatus())
                && status.getReviewUntil() != null && now >= status.getReviewUntil()) {
            status.setReviewStatus("AUTO_RELEASED");
            status.setProgressPercent(100);
            saveTaskStatus(taskId, status);
            log.info("[ReportGenerationService] taskId={} 审核超时自动放行", taskId);
            tryAutoReleaseDb(taskId);
        }
        int raw = ProgressPolicy.computeRaw(status, now);
        Integer peak = getPeak(taskId);
        int peakVal = peak != null ? peak : 0;
        int next = Math.max(peakVal, raw);
        if (next > peakVal) {
            setPeak(taskId, next);
        }

        ReportUserController.TaskStatus display;
        try {
            display = objectMapper.convertValue(status, ReportUserController.TaskStatus.class);
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 状态副本转换失败(降级直接返回): {}", e.getMessage());
            display = status;
        }
        display.setProgressPercent(next);
        display.setVisibleStatus(isVisible(status) ? "yes" : "no");
        return display;
    }

    private boolean isVisible(ReportUserController.TaskStatus status) {
        String st = status.getStatus();
        if (!("SUCCESS".equals(st) || "SUCCESS_HTML_ONLY".equals(st))) {
            return false;
        }
        // 审核中不可见；放行(APPROVED/AUTO_RELEASED)或未启用(null)可见
        return !"PENDING".equals(status.getReviewStatus());
    }

    /** 该任务是否命中运营审核（submit 时已置 reviewStatus=PENDING 且带 reviewSeconds） */
    private boolean reviewEnabled(ReportUserController.TaskStatus s) {
        return s != null && "PENDING".equals(s.getReviewStatus()) && s.getReviewSeconds() != null
                && s.getReviewSeconds() > 0;
    }

    // ============ 运营审核：放行 / 自动放行 ============

    /** 运营放行：立即对用户可见（Redis + DB 同步） */
    public boolean releaseReport(String taskId, String operator) {
        ReportUserController.TaskStatus s = getTaskStatus(taskId);
        boolean statusFound = false;
        if (s != null) {
            if (!"PENDING".equals(s.getReviewStatus())) {
                log.warn("[ReportGenerationService] 非待审核状态，不可放行: taskId={}, reviewStatus={}",
                        taskId, s.getReviewStatus());
                return false;
            }
            s.setReviewStatus("APPROVED");
            s.setProgressPercent(100);
            saveTaskStatus(taskId, s);
            statusFound = true;
        }
        int rows = 0;
        if (jdbcTemplate != null) {
            try {
                rows = jdbcTemplate.update(
                    "UPDATE t_report_generation_log SET review_status='APPROVED', reviewed_by=?, reviewed_at=NOW(), updated_at=NOW() "
                            + "WHERE task_id=? AND review_status='PENDING'",
                    operator, taskId);
            } catch (Exception e) {
                log.warn("[ReportGenerationService] 放行DB同步失败(非致命): taskId={}, error={}", taskId, e.getMessage());
            }
        }
        // 任务状态与 DB 均无该待审核记录 → 报告不存在，返回失败（与 intervention-resolve 一致）
        if (!statusFound && rows == 0) {
            log.warn("[ReportGenerationService] 放行失败: 待审核报告不存在 taskId={}", taskId);
            return false;
        }
        log.info("[ReportGenerationService] 运营放行报告: taskId={}, operator={}", taskId, operator);
        return true;
    }

    // ============ 降级板块重新生成（人工干预 → 编辑内容弹窗） ============

    /**
     * 重新生成降级板块内容（从 data_context_snapshot 恢复上下文，重跑 AI → 整篇重渲染）。
     *
     * <p>两条路径（同一方法内分支，配置驱动）：
     * <ul>
     *   <li>有 agent_config：走 GenericAgentOrchestrator 只跑降级 outputKey 对应的 Agent；
     *   <li>无 agent_config（旧模板 zhiyuan_*）：走 AgentScopeBridge 整篇重跑全部 AI Agent。
     * </ul>
     * 两条路径后统一走 FreeMarker 整篇重渲染，结果写回 DB + Redis。
     *
     * @param taskId   生成任务 ID
     * @param operator 操作人用户名
     * @return 重新生成结果（含新 HTML、重生成板块、仍降级板块）
     */
    @org.springframework.transaction.annotation.Transactional
    public RegenerateResult regenerateDegraded(String taskId, String operator) {
        if (taskId == null || taskId.isBlank()) {
            return RegenerateResult.fail("taskId 不能为空");
        }
        // 1. 查快照
        Map<String, Object> row = null;
        try {
            row = jdbcTemplate.queryForMap(
                    "SELECT data_context_snapshot, template_code, student_id, user_id, level " +
                    "FROM t_report_generation_log WHERE task_id = ?",
                    taskId);
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 重新生成: 快照查询失败 taskId={}, error={}", taskId, e.getMessage());
            return RegenerateResult.fail("报告数据不存在: " + taskId);
        }
        String snapshotJson = (String) row.get("data_context_snapshot");
        if (snapshotJson == null || snapshotJson.isBlank()) {
            return RegenerateResult.fail("报告数据快照为空，无法重新生成");
        }
        String templateCode = (String) row.get("template_code");

        // 2. 反序列化 dataContext
        Map<String, Object> dataContext;
        try {
            dataContext = objectMapper.readValue(snapshotJson, Map.class);
        } catch (Exception e) {
            log.error("[ReportGenerationService] 重新生成: 快照反序列化失败 taskId={}", taskId, e);
            return RegenerateResult.fail("报告数据快照解析失败");
        }

        // 3. 加载模板 + agent_config
        ReportTemplate template = templateService.findByCode(templateCode);
        if (template == null) {
            return RegenerateResult.fail("模板不存在: " + templateCode);
        }
        long studentId = ((Number) row.get("student_id")).longValue();
        long userId = ((Number) row.get("user_id")).longValue();
        int level = ((Number) row.get("level")).intValue();
        AgentConfig agentCfg = templateService.loadAgentConfig(templateCode);

        @SuppressWarnings("unchecked")
        Map<String, Object> ai = dataContext.get("ai") instanceof Map
                ? (Map<String, Object>) dataContext.get("ai") : new LinkedHashMap<>();

        List<String> regeneratedSections = new ArrayList<>();
        List<String> stillDegraded = new ArrayList<>();

        try {
            if (agentCfg != null && !agentCfg.isEmpty() && genericOrchestrator != null) {
                // 路径 A：只跑降级板块
                Set<String> missing = new LinkedHashSet<>(
                        GenericAgentOrchestrator.collectMissingKeys(ai, agentCfg));
                if (missing.isEmpty()) {
                    return RegenerateResult.fail("没有检测到降级板块");
                }
                regeneratedSections.addAll(missing);
                log.info("[ReportGenerationService] 重新生成(路径A-Selective): taskId={}, missing={}", taskId, missing);

                ReportContext rcCtx = new ReportContext(userId, studentId, level, templateCode, dataContext);
                AiResult result = genericOrchestrator.analyze(taskId, rcCtx, agentCfg, missing).block();
                if (result != null && result.getAi() != null) {
                    // 只覆盖重跑板块的 key，其他板块保留旧值
                    for (String key : missing) {
                        Object newVal = result.getAi().get(key);
                        if (newVal != null) {
                            ai.put(key, newVal);
                        }
                    }
                }
                // 再次检查仍降级的板块
                Set<String> stillMissing = GenericAgentOrchestrator.collectMissingKeys(ai, agentCfg);
                stillDegraded.addAll(stillMissing);
            } else if (agentScopeBridge != null) {
                // 路径 B：旧模板整篇重跑 AI
                log.info("[ReportGenerationService] 重新生成(路径B-Full): taskId={}, templateCode={}", taskId, templateCode);
                String aiJson = agentScopeBridge.executeAiReasoning(
                        taskId, userId, template.getId(), templateCode, level, studentId, dataContext).block();
                if (aiJson != null && !aiJson.isEmpty()) {
                    Map<String, Object> newAi = parseAiJson(aiJson);
                    ai = newAi;
                    dataContext.put("ai", ai);
                }
                // 扫描 meta 中 FALLBACK 标记
                Object meta = ai.get("meta");
                if (meta instanceof Map<?, ?> metaMap) {
                    for (Map.Entry<?, ?> e : metaMap.entrySet()) {
                        if ("FALLBACK".equals(String.valueOf(e.getValue()))) {
                            stillDegraded.add(String.valueOf(e.getKey()));
                        }
                    }
                }
                // 旧模板无法精确知道重跑了哪些（全跑），用原 degradedSections 做记录
                regeneratedSections.add("全部板块");
            } else {
                return RegenerateResult.fail("AI 推理服务不可用，无法重新生成");
            }
        } catch (Exception e) {
            log.error("[ReportGenerationService] 重新生成: AI推理失败 taskId={}", taskId, e);
            return RegenerateResult.fail("AI 推理失败: " + e.getMessage());
        }

        // 5. 重新渲染整篇 HTML
        String newHtml;
        try {
            newHtml = renderHtml(template, dataContext);
        } catch (Exception e) {
            log.error("[ReportGenerationService] 重新生成: HTML渲染失败 taskId={}", taskId, e);
            return RegenerateResult.fail("报告渲染失败: " + e.getMessage());
        }

        // 6. 写回 DB + Redis
        try {
            jdbcTemplate.update(
                    "UPDATE t_report_generation_log SET html_content = ?, updated_at = NOW() WHERE task_id = ?",
                    newHtml, taskId);
            saveHtmlToStatus(taskId, newHtml);
            // 关联的 PENDING 干预站内信批量置 RESOLVED
            jdbcTemplate.update(
                    "UPDATE t_report_intervention SET status = 'RESOLVED', handled_by = ?, handled_at = NOW() " +
                    "WHERE task_id = ? AND status = 'PENDING'",
                    operator, taskId);
        } catch (Exception e) {
            log.error("[ReportGenerationService] 重新生成: 写回失败 taskId={}", taskId, e);
            return RegenerateResult.fail("结果保存失败: " + e.getMessage());
        }

        String msg = "已重新生成 " + regeneratedSections.size() + " 个板块";
        if (!stillDegraded.isEmpty()) {
            msg += "，仍有 " + stillDegraded.size() + " 个板块降级（可手动编辑）";
        }
        log.info("[ReportGenerationService] 重新生成完成: taskId={}, operator={}, regenerated={}, stillDegraded={}",
                taskId, operator, regeneratedSections, stillDegraded);

        return new RegenerateResult(true, newHtml, regeneratedSections, stillDegraded, msg);
    }

    /** 审核超时自动放行 → DB 落 AUTO_RELEASED（幂等；Redis 态由 applyDisplay 懒判定写入） */
    private void tryAutoReleaseDb(String taskId) {
        if (jdbcTemplate == null) return;
        try {
            jdbcTemplate.update(
                "UPDATE t_report_generation_log SET review_status='AUTO_RELEASED', updated_at=NOW() "
                        + "WHERE task_id=? AND review_status='PENDING'",
                taskId);
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 自动放行DB同步失败(非致命): taskId={}, error={}", taskId, e.getMessage());
        }
    }

    private static final String PEAK_KEY_PREFIX = "report:task:peak:";

    private Integer getPeak(String taskId) {
        try {
            String v = redisTemplate.opsForValue().get(PEAK_KEY_PREFIX + taskId);
            return v != null && !v.isBlank() ? Integer.valueOf(v) : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private void setPeak(String taskId, int peak) {
        try {
            redisTemplate.opsForValue().set(PEAK_KEY_PREFIX + taskId, String.valueOf(peak), Duration.ofDays(TASK_TTL_DAYS));
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 峰值写入失败(降级): taskId={}", taskId);
        }
    }

    public String getHtml(String taskId) {
        ReportUserController.TaskStatus status = getTaskStatus(taskId);
        if (status != null) {
            String html = status.getHtmlPreview();
            if (html != null && !html.isEmpty()) {
                // 幂等补注入页脚防遮挡样式：旧报告（修复前生成）也能保证免责声明不被底部操作栏遮挡
                return injectD1UiFix(injectFooterClearance(html));
            }
            // Redis 中有任务但 HTML 未生成：生成中明确提示，避免 web-view 加载裸 404
            String st = status.getStatus();
            if (st == null || "PENDING".equals(st) || "GENERATING".equals(st)) {
                throw new ApiException(ErrorCode.REPORT_GENERATING.getCode(),
                    "报告生成中，请稍后再试: " + taskId);
            }
        }
        // Redis 未命中/HTML 缺失 → 从数据库恢复已落库的 HTML（Redis 7天过期后兜底）
        String recovered = recoverHtmlFromDb(taskId);
        if (recovered != null) {
            return injectD1UiFix(injectFooterClearance(recovered));
        }
        throw new ApiException(ErrorCode.REPORT_EXPIRED.getCode(),
            "报告已过期或不存在: " + taskId);
    }

    /**
     * 从 t_report_generation_log 恢复已落库的 HTML（Redis 过期后兜底）
     */
    private String recoverHtmlFromDb(String taskId) {
        if (generationLogRepository == null) return null;
        try {
            return generationLogRepository.findByTaskId(taskId)
                .map(ReportGenerationLog::getHtmlContent)
                .filter(html -> html != null && !html.isEmpty())
                .orElse(null);
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 从DB恢复HTML失败: taskId={}, err={}",
                taskId, e.getMessage());
            return null;
        }
    }

    private static final String PDF_URL_PREFIX = "pdf:url:";

    /**
     * 获取PDF URL（Redis缓存, TTL=24h）
     */
    public String getPdfUrl(String objectKey) {
        if (objectKey == null || objectKey.isEmpty()) {
            return null;
        }
        if (objectKey.startsWith("/fallback/")) {
            return objectKey;
        }

        // L1: Redis缓存
        String cacheKey = PDF_URL_PREFIX + objectKey;
        try {
            if (redisTemplate != null) {
                String cached = redisTemplate.opsForValue().get(cacheKey);
                if (cached != null && !cached.isEmpty()) {
                    return cached;
                }
            }
        } catch (Exception e) {
            log.warn("[ReportGenerationService] Redis URL缓存读取失败: key={}, error={}", cacheKey, e.getMessage());
        }

        String url = fileStorageService.getPresignedUrl(objectKey);

        // 回填缓存 (TTL 24h)
        if (url != null && redisTemplate != null) {
            try {
                redisTemplate.opsForValue().set(cacheKey, url, Duration.ofHours(24));
            } catch (Exception e) {
                log.warn("[ReportGenerationService] Redis URL缓存写入失败: key={}, error={}", cacheKey, e.getMessage());
            }
        }

        return url;
    }

    /**
     * 获取 PDF 字节数组 (供 app-service 代理下载)
     * 从任务状态中提取 objectKey → MinIO 下载
     */
    public byte[] getPdfBytes(String taskId) {
        ReportUserController.TaskStatus status = getTaskStatus(taskId);
        if (status == null) {
            // 引擎重启兜底：从 DB 恢复（SUCCESS 恢复后 PDF 可下载；孤儿返回 FAILED → PDF 未生成）
            status = recoverFromDb(taskId);
        }
        if (status == null) {
            throw new ApiException(ErrorCode.TEMPLATE_NOT_FOUND.getCode(),
                "任务不存在: " + taskId);
        }

        String pdfUrl = status.getPdfUrl();
        // 本地回源：pdf_url 丢失(Redis 过期/未落库)或 MinIO 降级时，优先读 fallback 目录下的 report-{taskId}.pdf
        if (pdfUrl == null || pdfUrl.isEmpty()) {
            byte[] local = readLocalPdf(taskId);
            if (local != null) {
                log.info("[ReportGenerationService] taskId={} PDF从本地fallback回源, {}KB", taskId, local.length / 1024);
                return local;
            }
            throw new ApiException(ErrorCode.PDF_GENERATE_FAILED.getCode(),
                "PDF尚未生成或已过期");
        }

        // 提取 objectKey: URL 格式 → http://{endpoint}/{bucket}/{objectKey}
        if (pdfUrl.startsWith("/fallback/")) {
            byte[] local = readLocalPdf(taskId);
            if (local != null) {
                log.info("[ReportGenerationService] taskId={} MinIO降级, PDF从本地fallback回源, {}KB", taskId, local.length / 1024);
                return local;
            }
            throw new ApiException(ErrorCode.PDF_GENERATE_FAILED.getCode(),
                "PDF存储降级，无法下载");
        }

        if (fileStorageService == null) {
            byte[] local = readLocalPdf(taskId);
            if (local != null) {
                log.info("[ReportGenerationService] taskId={} 文件存储服务不可用, PDF从本地fallback回源, {}KB", taskId, local.length / 1024);
                return local;
            }
            throw new ApiException(ErrorCode.PDF_GENERATE_FAILED.getCode(),
                "文件存储服务不可用");
        }

        // 从 URL 中提取 objectKey: 取 bucket 之后的部分，不依赖 endpoint 前缀（endpoint 变更后仍能正确提取）
        String bucket = reportProperties.getMinio().getBucket();
        String bucketMarker = "/" + bucket + "/";
        String objectKey;
        int markerIdx = pdfUrl.indexOf(bucketMarker);
        if (markerIdx >= 0) {
            objectKey = pdfUrl.substring(markerIdx + bucketMarker.length());
        } else {
            // 兼容无 bucket 前缀的 URL（如 CDN 直链），取路径最后一段
            objectKey = pdfUrl.substring(pdfUrl.lastIndexOf("/") + 1);
        }

        try {
            return fileStorageService.downloadObject(objectKey);
        } catch (RuntimeException e) {
            // MinIO 下载失败（对象被清理/网络异常），兜底本地回源
            byte[] local = readLocalPdf(taskId);
            if (local != null) {
                log.warn("[ReportGenerationService] taskId={} MinIO下载失败, PDF从本地fallback回源: {}", taskId, e.getMessage());
                return local;
            }
            throw e;
        }
    }

    /**
     * 本地 fallback 回源：读取 fallback 目录下 report-{taskId}.pdf（生成时 saveLocalFile 的落盘副本）
     */
    private byte[] readLocalPdf(String taskId) {
        try {
            java.nio.file.Path p = desktopPath(taskId, ".pdf");
            if (java.nio.file.Files.exists(p)) {
                byte[] bytes = java.nio.file.Files.readAllBytes(p);
                if (bytes.length > 0) {
                    return bytes;
                }
            }
        } catch (Exception e) {
            log.warn("[ReportGenerationService] taskId={} 本地PDF读取失败: {}", taskId, e.getMessage());
        }
        return null;
    }

    /**
     * 提交用户评分
     */
    public void submitRating(String taskId, Integer rating) {
        ReportUserController.TaskStatus status = getTaskStatus(taskId);
        if (status != null) {
            status.setRating(rating);
            saveTaskStatus(taskId, status);
        }
        if (generationLogRepository != null) {
            var opt = generationLogRepository.findByTaskId(taskId);
            opt.ifPresent(log -> {
                log.setRating(rating);
                generationLogRepository.save(log);
            });
        }
        log.info("[ReportGenerationService] 用户评分: taskId={}, rating={}", taskId, rating);
    }

    /**
     * 获取报告等级定价
     */
    public ReportUserController.PricingInfo getPricing(String typeCode) {
        int cost = switch (typeCode.toUpperCase()) {
            case "BASIC" -> 30;
            case "STANDARD" -> 50;
            case "PROFESSIONAL" -> 100;
            case "VIP" -> 200;
            default -> 30;
        };
        ReportUserController.PricingInfo info = new ReportUserController.PricingInfo();
        info.setTypeCode(typeCode.toUpperCase());
        info.setEnergyCost(cost);
        info.setFeatures(switch (typeCode.toUpperCase()) {
            case "BASIC" -> List.of("数据表格", "页头页脚", "无AI内容");
            case "STANDARD" -> List.of("数据表格", "AI数据分析", "页头页脚");
            case "PROFESSIONAL" -> List.of("数据表格", "AI数据分析", "AI升学建议", "页头页脚");
            case "VIP" -> List.of("全部功能", "AI政策解读", "优先生成");
            default -> List.of("数据表格");
        });
        return info;
    }

    /**
     * 查询学生的报告列表
     */
    public List<ReportUserController.ReportSummary> listReports(Long studentId, String moduleCode) {
        if (generationLogRepository == null) return new ArrayList<>();
        try {
            // 列表投影查询：不加载 html_content / data_context_snapshot 两个 LONGTEXT 大字段，
            // 避免远程 DB 大字段全量传输导致列表接口超时（历史记录多时 230 条 x 大字段 = 20s+）。
            List<ReportGenerationLogRepository.GenerationLogSummary> logs = generationLogRepository
                .findSummaryByStudentIdOrderByCreatedAtDesc(studentId);
            return logs.stream().map(log -> {
                ReportUserController.ReportSummary s = new ReportUserController.ReportSummary();
                s.setTaskId(log.getTaskId());
                s.setTemplateCode(log.getTemplateCode());
                s.setStatus(log.getStatus() != null ? log.getStatus().name() : "UNKNOWN");
                s.setPdfUrl(log.getPdfUrl());
                s.setCreatedAt(log.getCreatedAt() != null ? log.getCreatedAt().toString() : "");
                // 前端契约字段：createTime(epoch ms) / visibleTime(submit固化) / visibleStatus
                s.setCreateTime(log.getCreatedAt() != null ? toEpochMs(log.getCreatedAt()) : null);
                s.setVisibleTime(log.getVisibleTime());
                s.setVisibleStatus(isSuccessStatus(log.getStatus()) && !"PENDING".equals(log.getReviewStatus()) ? "yes" : "no");
                s.setReportTitle(log.getReportTitle());
                s.setReviewStatus(log.getReviewStatus());
                return s;
            }).toList();
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 历史报告查询失败: studentId={}, error={}",
                studentId, e.getMessage());
            return new ArrayList<>();
        }
    }

    /**
     * 按报告(taskId)读取其生成时刻的志愿表快照。
     *
     * <p>用途：历史报告列表“查看对应志愿表”不再读实时志愿数据，而是从本次报告生成时落库的
     * data_context_snapshot 中抽取志愿表相关字段（aspirations / majorHistory / recommendMajors）返回，
     * 保证每份历史报告都能看到它生成当时的志愿表，且不受后续切换定位/重算影响。
     *
     * <p>快照结构说明：data-asset 的 {@code aspiration_list} 视图返回 {@code {"aspirations":[...]}}，
     * report-engine 将其包裹在 {@code aspirationList} 键下（见 data_source_config resultKey=aspirationList）。
     * 因此志愿表实际位于 {@code dataContext.aspirationList.aspirations}，而非顶层 {@code aspirations}。
     * 此处读取该位置，并做扁平化映射，对齐前端志愿表模板所需字段（collegeName/enrollmentCode/cwbType/
     * mgSort/majors[].majorSort/majors[].history 等），同时统计冲稳保数量供前端筛选栏展示。
     *
     * @param taskId 报告生成任务ID
     * @return 志愿表相关字段（aspirations/majorHistory/recommendMajors + 冲稳保计数；为空表示该报告快照不含对应字段）
     */
    public Map<String, Object> getAspirations(String taskId) {
        if (generationLogRepository == null) {
            throw new ApiException(ErrorCode.TEMPLATE_NOT_FOUND.getCode(),
                    "报告服务不可用，无法读取志愿表");
        }
        if (taskId == null || taskId.isBlank()) {
            throw new ApiException(ErrorCode.TEMPLATE_NOT_FOUND.getCode(), "taskId 不能为空");
        }
        ReportGenerationLog report = generationLogRepository.findByTaskId(taskId)
                .orElseThrow(() -> new ApiException(ErrorCode.TEMPLATE_NOT_FOUND.getCode(),
                        "报告不存在: " + taskId));
        String snapshotJson = report.getDataContextSnapshot();
        if (snapshotJson == null || snapshotJson.isBlank()) {
            throw new ApiException(ErrorCode.TEMPLATE_NOT_FOUND.getCode(),
                    "该报告无志愿表快照，无法读取");
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> dataContext = objectMapper.readValue(snapshotJson, Map.class);
            Map<String, Object> result = new LinkedHashMap<>();

            // 志愿表实际位置：aspirationList.aspirations（data-asset aspiration_list 视图返回 {"aspirations":[...]}）
            Object aspirationListRaw = dataContext.get("aspirationList");
            List<Map<String, Object>> rawAspirations = Collections.emptyList();
            if (aspirationListRaw instanceof Map<?, ?> alMap) {
                Object aspObj = alMap.get("aspirations");
                if (aspObj instanceof List<?> aspList) {
                    @SuppressWarnings("unchecked")
                    List<Map<String, Object>> casted = (List<Map<String, Object>>) aspList;
                    rawAspirations = casted;
                }
            }

            // 历年录取索引：majorHistory.majors[].majorCode → history[]
            Map<String, Object> historyByMajorCode = indexMajorHistory(dataContext.get("majorHistory"));

            List<Map<String, Object>> flat = new ArrayList<>();
            for (Map<String, Object> raw : rawAspirations) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("collegeName", str(raw.get("universityName")));
                row.put("collegeId", raw.get("universityCode"));
                row.put("enrollmentCode", raw.get("universityCode"));
                // 透传 data-asset aspiration_list 返回的完整字段；旧快照缺失时 fallback 为 null/false/默认
                // （runningType/runningLevel 是旧表结构残留字段，新链路 data-asset 不返回，保持 null）
                row.put("collegeLogo", raw.get("collegeLogo"));
                row.put("majorGroupCode", raw.get("majorGroupCode"));
                row.put("province", raw.get("province"));
                row.put("runningType", raw.get("runningType"));
                row.put("runningLevel", raw.get("runningLevel"));
                row.put("tags", raw.get("tags"));
                row.put("cwbType", raw.get("cwbType"));
                row.put("cwbSort", raw.get("cwbSort"));
                row.put("isAdjust", raw.get("isAdjust"));
                row.put("admissionProbability", raw.get("admissionProbability"));
                Object rawMgSort = raw.get("mgSort");
                row.put("mgSort", rawMgSort instanceof Number mn ? mn.intValue()
                        : (raw.get("cwbSort") instanceof Number n ? n.intValue() : 0));
                row.put("isHandMove", raw.get("isHandMove") != null ? raw.get("isHandMove") : false);
                // majors 扁平化：透传 data-asset 的 majorSort/history；旧快照缺失时用数组下标 + majorHistory 关联兜底
                List<Map<String, Object>> majors = new ArrayList<>();
                Object rawMajorsObj = raw.get("majors");
                if (rawMajorsObj instanceof List<?> rawMajors) {
                    int sort = 0;
                    for (Object mObj : rawMajors) {
                        if (!(mObj instanceof Map<?, ?> m)) continue;
                        @SuppressWarnings("unchecked")
                        Map<String, Object> major = new LinkedHashMap<>((Map<String, Object>) m);
                        Object rawMajorSort = major.get("majorSort");
                        if (!(rawMajorSort instanceof Number)) {
                            major.put("majorSort", sort);
                        }
                        major.putIfAbsent("history", historyByMajorCode.get(String.valueOf(major.get("majorCode"))));
                        majors.add(major);
                        sort++;
                    }
                }
                row.put("majors", majors);
                flat.add(row);
            }

            result.put("aspirations", flat);
            result.put("majorHistory", dataContext.get("majorHistory"));
            result.put("recommendMajors", dataContext.get("recommendMajors"));
            result.put("cwbTotal", flat.size());
            result.put("chongNum", countByTier(flat, "CHONG"));
            result.put("wenNum", countByTier(flat, "WEN"));
            result.put("baoNum", countByTier(flat, "BAO"));
            // 考生头部信息：供"分析报告/志愿表"视图顶部展示（省份/选科/分数/进度），
            // 数据来自该报告生成时刻的快照（student/province/subjectCombination），与实时档案解耦
            Map<String, Object> student = asMap(dataContext.get("student"));
            Map<String, Object> provinceRule = student != null ? asMap(student.get("provinceRule")) : null;
            result.put("aspirationCategory", provinceRule != null ? provinceRule.get("aspirationType") : null);
            result.put("enrollArea", dataContext.get("province") != null
                    ? dataContext.get("province") : (student != null ? student.get("province") : null));
            result.put("score", student != null ? student.get("score") : null);
            result.put("filledNum", flat.size());
            result.put("fillableNum", provinceRule != null ? provinceRule.get("aspirationNum") : null);
            result.put("batch", provinceRule != null ? provinceRule.get("batch") : null);
            // 选科组合快照形如 "物理+化学,生物" → primarySubject/secondarySubject
            String subjectCombination = str(dataContext.get("subjectCombination"));
            if (subjectCombination != null && !subjectCombination.isBlank()) {
                int plus = subjectCombination.indexOf('+');
                if (plus > 0) {
                    result.put("primarySubject", subjectCombination.substring(0, plus).trim());
                    result.put("secondarySubject", subjectCombination.substring(plus + 1).trim());
                } else {
                    result.put("primarySubject", subjectCombination.trim());
                }
            }
            return result;
        } catch (Exception e) {
            log.error("[ReportGenerationService] 读取志愿表快照反序列化失败 taskId={}", taskId, e);
            throw new ApiException(ErrorCode.TEMPLATE_NOT_FOUND.getCode(), "报告数据快照解析失败");
        }
    }

    /** 把快照里的对象安全转为 Map（非 Map 返回 null） */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object o) {
        return o instanceof Map<?, ?> m ? (Map<String, Object>) m : null;
    }

    /** 提取 majorHistory 中每个专业的历年录取（按 majorCode 索引），供志愿表关联展示 */
    @SuppressWarnings("unchecked")
    private Map<String, Object> indexMajorHistory(Object majorHistoryRaw) {
        Map<String, Object> index = new HashMap<>();
        if (majorHistoryRaw instanceof Map<?, ?> mhMap) {
            Object majorsObj = mhMap.get("majors");
            if (majorsObj instanceof List<?> majors) {
                for (Object mObj : majors) {
                    if (!(mObj instanceof Map<?, ?> m)) continue;
                    Object code = m.get("majorCode");
                    if (code != null) {
                        index.put(String.valueOf(code), m.get("history"));
                    }
                }
            }
        }
        return index;
    }

    /** 统计某冲稳保档位的志愿（按 cwbType） */
    private int countByTier(List<Map<String, Object>> flat, String tier) {
        int count = 0;
        for (Map<String, Object> row : flat) {
            if (tier.equals(String.valueOf(row.get("cwbType")))) {
                count++;
            }
        }
        return count;
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static long toEpochMs(java.time.LocalDateTime ldt) {
        return ldt.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private static boolean isSuccessStatus(ReportGenerationLog.GenerationStatus status) {
        return status != null && status == ReportGenerationLog.GenerationStatus.SUCCESS;
    }

    @Autowired(required = false)
    private SharePosterService sharePosterService;

    /**
     * 获取分享海报URL
     */
    public String getSharePoster(String reportId) {
        if (sharePosterService == null) return "/share-poster/" + reportId + ".png";
        try {
            byte[] poster = sharePosterService.generatePoster(reportId, null);
            if (poster != null) {
                String key = "poster/" + reportId + ".png";
                if (fileStorageService != null) {
                    return fileStorageService.uploadPdfWithRetry(poster, "poster", 0L, true);
                }
                return "/share-poster/" + reportId + ".png";
            }
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 海报生成失败: {}", e.getMessage());
        }
        return "/share-poster/" + reportId + ".png";
    }

    /**
     * 获取任务状态 (Redis + L1缓存)
     */
    private ReportUserController.TaskStatus getTaskStatus(String taskId) {
        // L1: Caffeine缓存
        ReportUserController.TaskStatus cached = taskCache.getIfPresent(taskId);
        if (cached != null) return cached;

        // L2: Redis
        try {
            String json = redisTemplate.opsForValue().get(TASK_KEY_PREFIX + taskId);
            if (json != null) {
                ReportUserController.TaskStatus status = objectMapper.readValue(json, ReportUserController.TaskStatus.class);
                taskCache.put(taskId, status); // 回填L1
                return status;
            }
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 从Redis读取任务状态失败: taskId={}, error={}", taskId, e.getMessage());
        }
        return null;
    }

    /**
     * 保存任务状态到Redis + 内存缓存
     */
    private void saveTaskStatus(String taskId, ReportUserController.TaskStatus status) {
        taskCache.put(taskId, status); // L1
        try {
            String json = objectMapper.writeValueAsString(status);
            redisTemplate.opsForValue().set(TASK_KEY_PREFIX + taskId, json, Duration.ofDays(TASK_TTL_DAYS));
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 保存任务状态到Redis失败: taskId={}, error={}", taskId, e.getMessage());
        }
    }

    /**
     * 任务完成后通知用户（生成成功/失败推送）
     * 降级: 通知服务不可用只记日志，不阻断主流程
     */
    private void notifyUser(String taskId, Long userId, boolean success, String message) {
        try {
            Map<String, String> notification = new HashMap<>();
            notification.put("taskId", taskId);
            notification.put("userId", String.valueOf(userId));
            notification.put("type", success ? "REPORT_SUCCESS" : "REPORT_FAIL");
            notification.put("message", message);
            notification.put("timestamp", String.valueOf(System.currentTimeMillis()));
            String json = objectMapper.writeValueAsString(notification);
            redisTemplate.opsForList().rightPush("report:notification:queue", json);
            redisTemplate.expire("report:notification:queue", Duration.ofDays(1));
            log.info("[ReportGenerationService] 通知已入队: taskId={}, userId={}, success={}", taskId, userId, success);
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 通知入队失败(降级): taskId={}, error={}", taskId, e.getMessage());
        }
    }

    // ========== Reactive 生成流水线 ==========

    /**
     * Reactive 生成流水线 — 消除 .block()，全链路异步非阻塞
     *
     * 阶段: DB加载 → 数据源 → 渲染 → AI推理 → PDF → 完成
     * 每阶段独立 onErrorResume，单阶段失败不阻断后续
     */
    private Mono<Void> executeGenerate(String taskId, ReportUserController.GenerateRequest request) {
        GenContext ctx = new GenContext(taskId, request.getStudentId(), request.getUserId());
        // 生成时间仪式感: 流水线起始时刻（真实计算耗时统计基准；paddedMs 由各节拍点累加）
        ctx.computeStartMs = System.currentTimeMillis();
        // 只用 visibleTimeOriginal（finalize 延迟只认它）；null=仪式感未开启(完即见)
        ReportUserController.TaskStatus st = getTaskStatus(taskId);
        if (st != null && st.getVisibleTimeOriginal() != null) {
            ctx.visibleTimeOriginal = st.getVisibleTimeOriginal();
            ctx.simulatedMs = Math.max(0L, st.getVisibleTimeOriginal() - ctx.computeStartMs);
        }

        return Mono.fromCallable(() -> templateService.findByCode(request.getTemplateCode()))
            .subscribeOn(Schedulers.boundedElastic())
            .doOnNext(t -> {
                ctx.template = t;
                updateProgress(taskId, "GENERATING", 10);
                log.info("[ReportGenerationService] taskId={} 模板加载完成: {}", taskId, t.getTemplateCode());
                // shortcut: audit 异步不阻塞; 增强审计字段 if 需更细粒度阶段耗时
                if (auditService != null) {
                    auditService.logGenerateEvent(request.getUserId(), t.getId(),
                            t.getTemplateCode(), String.valueOf(request.getLevel()));
                }
            })
            .flatMap(t -> pace(ctx, 0.10, t))
            .flatMap(t -> Mono.fromCallable(() -> executeDataSources(t, request))
                .subscribeOn(Schedulers.boundedElastic()))
            .doOnNext(dc -> {
                ctx.dataContext = dc;
                updateProgress(taskId, "GENERATING", 30);
            })
            // 志愿为空拦截：模板配置了 aspiration_list 数据源（志愿分析类）时，若 data-asset 返回空志愿表，
            // 直接明确报错（走 onGenerateFailed → FAILED + 通知），避免生成"无志愿"的空白报告却以 SUCCESS 落库。
            .flatMap(dc -> validateAspirationsNotEmpty(taskId, dc))
            .flatMap(dc -> pace(ctx, 0.30, dc))
            .flatMap(dc -> Mono.fromCallable(() -> renderHtml(ctx.template, dc))
                .subscribeOn(Schedulers.boundedElastic()))
            .doOnNext(h -> {
                ctx.html = h;
                updateProgress(taskId, "GENERATING", 50);
            })
            .flatMap(h -> pace(ctx, 0.50, h))
            // AI推理 — AgentScope (50s Agent + 10s 余量；含兜底重试时按 retryTimes 顺延，防重试被外层超时误杀)
            .flatMap(h -> callAiIfNeeded(taskId, ctx, request)
                .timeout(Duration.ofSeconds(aiPhaseTimeoutSeconds(ctx.template)))
                .onErrorResume(e -> {
                    log.warn("[ReportGenerationService] taskId={} AI超时/失败(已降级): {}", taskId, e.getMessage());
                    notifyAiPhaseFailure(taskId, ctx, "AI阶段超时/异常(报告已降级为无AI内容): " + e.getMessage());
                    return Mono.just(false);
                }))
            .doOnNext(v -> updateProgress(taskId, "GENERATING", 80))
            .flatMap(v -> pace(ctx, 0.80, v))
            .doOnNext(v -> saveHtmlToStatus(taskId, ctx.html))
            // PDF生成 (MinIO不可用时跳过, result为null仍正常完结)
            // 加 30s 超时：Batik/OpenHTMLToPDF 可能对复杂 SVG 挂起，超时视为失败降级 HTML 查看，避免任务永久卡 GENERATING
            .flatMap(v -> Mono.fromCallable(() -> generatePdf(taskId, ctx.html, ctx.template, request.getStudentId(),
                    ctx.dataContext != null ? String.valueOf(ctx.dataContext.getOrDefault("reportTitle", "")) : null))
                .subscribeOn(Schedulers.boundedElastic())
                .timeout(Duration.ofSeconds(30))
                .onErrorResume(e -> {
                    log.warn("[ReportGenerationService] taskId={} PDF生成超时/失败(降级HTML): {}", taskId, e.getMessage());
                    return Mono.just((String) null);
                }))
            .doOnNext(pdf -> {
                ctx.pdfUrl = pdf;
                updateProgress(taskId, "GENERATING", 90);
            })
            .flatMap(pdf -> pace(ctx, 1.0, pdf))
            .flatMap(pdf -> Mono.fromRunnable(() -> finalizeTask(taskId, ctx)))
            .doOnSuccess(v -> log.info("[ReportGenerationService] taskId={} 生成完成, pdfUrl={}", taskId, ctx.pdfUrl))
            .doOnError(e -> log.error("[ReportGenerationService] taskId={} 流水线异常: {}", taskId, e.getMessage()))
            .then();
    }

    /**
     * 生成仪式感节拍点：时间轴刻度对齐（target = computeStartMs + fraction×simulatedMs，只补差值）。
     * simulatedMs=0（未启用仪式感）时为空操作，全链路行为与未接入时完全一致。
     * 实际补齐的等待时长累加到 ctx.paddedMs，供统计真实计算耗时使用。
     * <p>delayMs 在此方法调用时（reactive 链惰性执行到该阶段）计算，确保计时点在正确的阶段。
     */
    /**
     * 志愿为空拦截：仅当 dataContext 含 {@code aspirationList} 键（即模板配置了 aspiration_list 数据源，
     * 配置驱动，不针对具体 templateCode）时校验。data-asset 返回空志愿表（aspirations 为空/缺失）则抛错，
     * 由 onGenerateFailed 置 FAILED + 通知用户，避免生成"无志愿"空白报告却以 SUCCESS 落库。
     */
    private Mono<Map<String, Object>> validateAspirationsNotEmpty(String taskId, Map<String, Object> dc) {
        if (dc == null || !dc.containsKey("aspirationList")) {
            // 非志愿分析类模板（无 aspiration_list 数据源）不校验
            return Mono.just(dc);
        }
        Object aspirationListRaw = dc.get("aspirationList");
        boolean empty = true;
        if (aspirationListRaw instanceof Map<?, ?> alMap) {
            Object aspObj = alMap.get("aspirations");
            if (aspObj instanceof List<?> aspList) {
                empty = aspList.isEmpty();
            }
        }
        if (empty) {
            log.warn("[ReportGenerationService] taskId={} 志愿表为空，拦截生成(ASPIRATION_EMPTY)", taskId);
            return Mono.error(new ApiException(ErrorCode.ASPIRATION_EMPTY.getCode(),
                    ErrorCode.ASPIRATION_EMPTY.getMessage()));
        }
        return Mono.just(dc);
    }

    private <T> Mono<T> pace(GenContext ctx, double fraction, T value) {
        long delayMs = CeremonyPacer.computeDelayMs(ctx.computeStartMs, ctx.simulatedMs, fraction);
        if (delayMs > 0) {
            ctx.paddedMs += delayMs;
        }
        return CeremonyPacer.delay(delayMs).thenReturn(value);
    }

    /**
     * AI推理阶段超时（秒）：基线 60s + 每轮兜底重试追加 60s。
     * 重试只重跑失败板块，但外层 .timeout 需覆盖全部轮次，否则兜底重试会被外层超时误杀，
     * 直接回退成"无 AI 内容"（比降级占位更差）。
     */
    /**
     * 外层 AI 阶段超时预算（秒）。
     *
     * <p>zhiyuan_*（志愿分析）旧链路编排器 {@code ZyDiagnosisOrchestrator} 的内部预算：
     * a1/a2/a2b 并行（每个 Agent 内部最多重试 1 次、单次 {@code AGENT_TIMEOUT}=45s），
     * 随后 a3 串行，最坏约 2×45s(并行) + 2×45s(a3) = 180s。
     * 外层超时若小于该预算，DeepSeek 一慢就会被外层掐断，导致整段 {@code ai} 不注入、
     * 卡片5 等全部显示"暂未生成"。故 zhiyuan_* 的预算固定为 180s。
     */
    private static final long ZHIYUAN_AI_PHASE_TIMEOUT_SECONDS = 180L;
    private static final long DEFAULT_AI_PHASE_TIMEOUT_SECONDS = 60L;

    private long aiPhaseTimeoutSeconds(ReportTemplate template) {
        if (template == null || templateService == null) {
            return DEFAULT_AI_PHASE_TIMEOUT_SECONDS;
        }
        try {
            String code = template.getTemplateCode();
            // 旧链路 zhiyuan_*（走 ZyDiagnosisOrchestrator、无 agent_config）：外层超时对齐编排器预算
            if (code != null && code.startsWith("zhiyuan_")) {
                return ZHIYUAN_AI_PHASE_TIMEOUT_SECONDS;
            }
            AgentConfig agentCfg = templateService.loadAgentConfig(code);
            int retryTimes = agentCfg != null ? Math.max(0, agentCfg.getRetryTimes()) : 0;
            return DEFAULT_AI_PHASE_TIMEOUT_SECONDS + retryTimes * DEFAULT_AI_PHASE_TIMEOUT_SECONDS;
        } catch (Exception e) {
            log.warn("[ReportGenerationService] AI阶段超时计算失败(降级 60s): {}", e.getMessage());
            return DEFAULT_AI_PHASE_TIMEOUT_SECONDS;
        }
    }

    /**
     * AI推理阶段 — 仅在灰度命中时执行
     */
    private Mono<Boolean> callAiIfNeeded(String taskId, GenContext ctx, ReportUserController.GenerateRequest request) {
        if (agentScopeBridge == null) return Mono.just(false);

        boolean useAgent = templateService.shouldUseAgent(request.getUserId(), ctx.template);
        log.info("[ReportGenerationService] taskId={} Agent灰度: user={}, agentGray={}, hit={}",
            taskId, request.getUserId(), ctx.template.getAgentGrayPercent(), useAgent);

        if (!useAgent) {
            log.info("[ReportGenerationService] taskId={} 未命中Agent灰度, 跳过AI生成", taskId);
            return Mono.just(false);
        }

        updateProgress(taskId, "GENERATING", 60);
        saveLocalFile(taskId, ctx.html, ".html", "HTML(BEFORE_AI)");

        return agentScopeBridge.executeAiReasoning(
                taskId, request.getUserId(), ctx.template.getId(), ctx.template.getTemplateCode(),
                request.getLevel(), request.getStudentId(), ctx.dataContext,
                // AI 阶段进度细分（a1/a2/a2b/a3 各 Agent 完成时回调）——避免"生成中"长时间停在 60% 的"卡住"体感
                pct -> updateProgress(taskId, "GENERATING", pct))
            .flatMap(aiContent -> {
                if (aiContent == null || aiContent.isEmpty()) {
                    notifyAiPhaseFailure(taskId, ctx, "AI返回内容为空(报告已降级为无AI内容)");
                    return Mono.just(false);
                }
                String validated = validateAiContent(ctx.dataContext, aiContent);
                if (validated == null || validated.isEmpty()) {
                    notifyAiPhaseFailure(taskId, ctx, "AI内容校验失败(报告已降级为无AI内容)");
                    return Mono.just(false);
                }

                // 解析AI JSON → 注入为结构化Map（FreeMarker可访问子字段）
                Map<String, Object> aiData = parseAiJson(validated);
                // JSON 字面量 "null" 会解析为 null Map：无键可比对，自查会静默漏报，这里显式降级并落干预信
                if (aiData == null) {
                    notifyAiPhaseFailure(taskId, ctx, "AI内容解析为空(报告已降级为无AI内容)");
                    return Mono.just(false);
                }
                // 深层解析：将 aiData 中嵌套的 JSON 字符串值（如 reportData）递归解析为 Map
                // 避免模板使用 ?eval 解析（SAFER_RESOLVER 禁用 ?eval）
                deepParseJsonStrings(aiData);
                ctx.dataContext.put("ai", aiData);

                // 展示前自查：重试后仍缺失/降级的板块 → 记日志（模板按 fallback 显示占位，不阻断完整报告）
                // 仍缺失时落站内信人工干预（异步、非致命）
                try {
                    AgentConfig agentCfg = templateService.loadAgentConfig(ctx.template.getTemplateCode());
                    Set<String> stillMissing = new java.util.LinkedHashSet<>(
                            GenericAgentOrchestrator.collectMissingKeys(aiData, agentCfg));
                    // 旧链路（zhiyuan_*，无 agent_config）：meta Map 中出现 FALLBACK 即视为板块降级
                    Object meta = aiData.get("meta");
                    if (meta instanceof Map<?, ?> metaMap) {
                        for (Map.Entry<?, ?> e : metaMap.entrySet()) {
                            if ("FALLBACK".equals(String.valueOf(e.getValue()))) {
                                stillMissing.add("meta." + e.getKey());
                            }
                        }
                    }
                    if (!stillMissing.isEmpty()) {
                        log.warn("[ReportGenerationService] taskId={} 展示前自查: 内容仍缺失/降级(重试已尽力)={}, 报告将显示降级占位",
                                taskId, stillMissing);
                        if (interventionService != null) {
                            interventionService.notifyDegraded(taskId, ctx.template.getTemplateCode(),
                                    ctx.studentId, ctx.userId, new java.util.ArrayList<>(stillMissing),
                                    "展示前自查发现内容缺失/降级(重试用尽): " + stillMissing);
                        }
                    } else {
                        log.info("[ReportGenerationService] taskId={} 展示前自查通过: AI板块内容完整", taskId);
                    }
                } catch (Exception e) {
                    log.warn("[ReportGenerationService] taskId={} 展示前自查执行失败(非致命): {}", taskId, e.getMessage());
                }

                try {
                    String newHtml = renderHtml(ctx.template, ctx.dataContext);
                    ctx.html = newHtml;
                    log.info("[ReportGenerationService] taskId={} AI渲染成功, len={}", taskId, newHtml.length());
                } catch (Exception re) {
                    log.error("[ReportGenerationService] taskId={} AI渲染失败(已降级): {}", taskId, re.getMessage());
                }
                return Mono.just(true);
            });
    }

    /**
     * AI 阶段整体失败（超时/异常/空内容）→ 落站内信人工干预（异步、非致命）。
     * 与展示前自查（stillMissing 分支）互补：覆盖"AI 根本没产出内容"的完全降级场景，
     * 此时报告以无 AI 的 HTML 正常 SUCCESS 落库，全部 AI 板块显示降级占位。
     * degraded_sections 取 agent_config 全部 outputKey（config 不可得时留空，仅靠 reason 归因）。
     */
    private void notifyAiPhaseFailure(String taskId, GenContext ctx, String reason) {
        try {
            if (interventionService == null || ctx == null || ctx.template == null) return;
            List<String> sections = null;
            try {
                AgentConfig agentCfg = templateService.loadAgentConfig(ctx.template.getTemplateCode());
                Set<String> keys = GenericAgentOrchestrator.collectMissingKeys(new HashMap<>(), agentCfg);
                if (!keys.isEmpty()) sections = new ArrayList<>(keys);
            } catch (Exception ignore) {
                // agent_config 不可得时不阻断落信，degraded_sections 留空
            }
            interventionService.notifyDegraded(taskId, ctx.template.getTemplateCode(),
                    ctx.studentId, ctx.userId, sections, reason);
        } catch (Exception e) {
            log.warn("[ReportGenerationService] taskId={} AI阶段失败站内信落库异常(非致命): {}", taskId, e.getMessage());
        }
    }

    /**
     * 完成阶段 — 持久化状态 + 通知
     */
    // shortcut: 在PDF之前保存HTML到状态，方便调试
    /**
     * 解析AI输出的JSON，失败时降级为raw字符串
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> parseAiJson(String json) {
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (Exception e) {
            log.warn("[ReportGenerationService] AI JSON parse failed, using raw string: {}", e.getMessage());
            return Map.of("raw", json);
        }
    }

    /**
     * 深层解析：将 Map 中值为 JSON 字符串的字段递归解析为 Map/List。
     * 避免模板使用 ?eval 解析（SAFER_RESOLVER 禁用 ?eval 内置函数）。
     */
    @SuppressWarnings("unchecked")
    private void deepParseJsonStrings(Map<String, Object> map) {
        if (map == null) return;
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            if (entry.getValue() instanceof String strVal) {
                String trimmed = strVal.trim();
                // DeepSeek 偶发把 JSON 用 ```json 围栏包裹（违反提示词约定），先剥离再判定，
                // 否则 reportData 等字段保持字符串，模板取不到子字段导致整块降级
                if (trimmed.startsWith("```")) {
                    trimmed = trimmed.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "").trim();
                }
                if ((trimmed.startsWith("{") && trimmed.endsWith("}")) ||
                    (trimmed.startsWith("[") && trimmed.endsWith("]"))) {
                    try {
                        Object parsed = objectMapper.readValue(trimmed, Object.class);
                        if (parsed instanceof Map) {
                            Map<String, Object> nestedMap = (Map<String, Object>) parsed;
                            deepParseJsonStrings(nestedMap); // 递归解析嵌套 JSON
                            entry.setValue(nestedMap);
                        } else {
                            entry.setValue(parsed);
                        }
                    } catch (Exception e) {
                        // 不是 JSON 或解析失败，保持原值
                        log.debug("[ReportGenerationService] deepParseJsonStrings: 非JSON字符串, key={}", entry.getKey());
                    }
                }
            }
        }
    }

    /**
     * 将渲染后的HTML保存到任务状态（供前端预览）
     */
    private void saveHtmlToStatus(String taskId, String html) {
        ReportUserController.TaskStatus s = getTaskStatus(taskId);
        if (s != null && html != null) {
            s.setHtmlPreview(html);
            saveTaskStatus(taskId, s);
        }
    }

    /**
     * 任务最终完成：更新状态 → 快照数据 → 审计 → 通知用户
     */
    private void finalizeTask(String taskId, GenContext ctx) {
        String status = ctx.pdfUrl != null ? "SUCCESS" : "SUCCESS_HTML_ONLY";
        updateProgress(taskId, status, 100);

        ReportUserController.TaskStatus s = getTaskStatus(taskId);
        if (s != null) {
            s.setPdfUrl(ctx.pdfUrl);
            s.setHtmlPreview(ctx.html);
            // 运营审核：命中配置 → 进入 PENDING，visibleStatus=no（applyDisplay 判定），超时自动放行
            if (Boolean.TRUE.equals(reviewEnabled(s))) {
                long reviewSeconds = s.getReviewSeconds() != null ? s.getReviewSeconds() : 0L;
                s.setReviewStatus("PENDING");
                s.setReviewUntil(System.currentTimeMillis() + reviewSeconds * 1000L);
                s.setProgressPercent(95);
            } else {
                s.setReviewStatus(null);
                s.setReviewUntil(null);
                s.setProgressPercent(100);
            }
            saveTaskStatus(taskId, s);
        }
        // 清理动态延长计数 key，防堆积
        try {
            visibleTimeExtender.clear(taskId);
        } catch (Exception ignored) {
            // 清理失败不影响主流程
        }
        // P1: 数据快照 — 保存生成时输入的完整 dataContext 用于审计和结果复现
        snapshotDataContext(taskId, ctx);
        // shortcut: audit 异步; 增强阶段快照 if 需细化各阶段耗时
        if (auditService != null) {
            auditService.logSuccessEvent(ctx.userId, ctx.template.getId(),
                    ctx.template.getTemplateCode(), String.valueOf(0), 0);
        }
        notifyUser(taskId, ctx.userId, ctx.pdfUrl != null,
            ctx.pdfUrl != null ? "报告生成成功" : "报告生成成功(HTML查看)");
    }

    /**
     * 保存数据上下文快照到MySQL（用于审计和问题复现）
     */
    private void snapshotDataContext(String taskId, GenContext ctx) {
        try {
            String snapshot = objectMapper.writeValueAsString(ctx.dataContext);
            String html = ctx.html;
            String reportTitle = ctx.dataContext != null
                    ? String.valueOf(ctx.dataContext.getOrDefault("reportTitle", "")) : "";
            // 真实计算耗时 = 完成时刻 - 起始时刻 - 仪式补齐等待；total_cost_ms = 完成时刻 - 起始时刻（含等待）
            long finishMs = System.currentTimeMillis();
            long realComputeMs = Math.max(0L, finishMs - ctx.computeStartMs - ctx.paddedMs);
            long totalCostMs = Math.max(0L, finishMs - ctx.computeStartMs);
            Long visibleTime = ctx.visibleTimeOriginal > 0 ? ctx.visibleTimeOriginal : null;
            // 运营审核字段（从任务状态读取，finalize 已写入）
            ReportUserController.TaskStatus ts = getTaskStatus(taskId);
            String reviewStatus = ts != null ? ts.getReviewStatus() : null;
            Long reviewUntil = ts != null ? ts.getReviewUntil() : null;
            String sql = """
                INSERT INTO t_report_generation_log
                  (task_id, template_code, template_id, template_version, student_id, user_id,
                   level, status, pdf_url, html_content, data_context_snapshot, report_title,
                   real_compute_ms, total_cost_ms, visible_time,
                   review_status, review_until, reviewed_by, reviewed_at,
                   created_at, updated_at)
                VALUES (?, ?, 0, '', ?, ?, ?, 'SUCCESS', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                ON DUPLICATE KEY UPDATE
                  status = VALUES(status),
                  pdf_url = VALUES(pdf_url),
                  html_content = VALUES(html_content),
                  data_context_snapshot = VALUES(data_context_snapshot),
                  report_title = VALUES(report_title),
                  real_compute_ms = VALUES(real_compute_ms),
                  total_cost_ms = VALUES(total_cost_ms),
                  visible_time = VALUES(visible_time),
                  review_status = VALUES(review_status),
                  review_until = VALUES(review_until),
                  updated_at = NOW()
                """;
            long studentId = ctx.studentId;
            long userId = ctx.dataContext != null
                    ? ((Number) ctx.dataContext.getOrDefault("userId", 0L)).longValue() : 0L;
            int level = ctx.dataContext != null
                    ? ((Number) ctx.dataContext.getOrDefault("level", 1)).intValue() : 1;
            jdbcTemplate
                .update(sql, taskId, ctx.template.getTemplateCode(),
                    studentId, userId, level, ctx.pdfUrl, html, snapshot, reportTitle, realComputeMs, totalCostMs, visibleTime,
                    reviewStatus, reviewUntil, null, null);
            log.info("[ReportGenerationService] taskId={} 数据快照已保存, html={} chars, data={} chars, realComputeMs={}ms, totalCostMs={}ms",
                    taskId, html != null ? html.length() : 0, snapshot != null ? snapshot.length() : 0,
                    realComputeMs, totalCostMs);
        } catch (Exception e) {
            log.warn("[ReportGenerationService] taskId={} 数据快照保存失败(非致命): {}", taskId, e.getMessage());
        }
    }

    /**
     * 更新任务进度（状态 + 百分比）
     */
    private void updateProgress(String taskId, String status, int percent) {
        ReportUserController.TaskStatus s = getTaskStatus(taskId);
        if (s != null) {
            s.setStatus(status);
            s.setProgressPercent(percent);
            saveTaskStatus(taskId, s);
        }
    }

    /**
     * 生成流水线上下文（线程安全，单任务单实例）
     */
    private static class GenContext {
        /** 任务ID */
        final String taskId;
        /** 学生ID */
        final Long studentId;
        /** 账号用户ID（用于通知/能量豆归属） */
        final Long userId;
        /** 模板 */
        ReportTemplate template;
        /** 数据上下文 */
        Map<String, Object> dataContext;
        /** 渲染后的HTML */
        String html;
        /** PDF URL */
        String pdfUrl;
        /** 生成时间仪式感: 流水线起始时刻(ms)，真实计算耗时统计基准 */
        long computeStartMs;
        /** 生成时间仪式感: 各节拍点已补齐的等待总时长(ms)，统计真实计算耗时需剔除 */
        long paddedMs;
        /** 生成时间仪式感: 模拟总时长(ms)，0=未启用（本卡恒0，由后续配置层注入） */
        long simulatedMs;
        /** 生成时间仪式感: 参考可见时刻(epoch ms)，0=未启用；snapshot 落库用 */
        long visibleTimeOriginal;

        GenContext(String taskId, Long studentId, Long userId) {
            this.taskId = taskId;
            this.studentId = studentId;
            this.userId = userId;
        }
    }

    /** 降级板块重新生成结果 DTO */
    public static class RegenerateResult {
        private final boolean success;
        private final String html;
        private final List<String> regeneratedSections;
        private final List<String> stillDegraded;
        private final String message;

        public RegenerateResult(boolean success, String html, List<String> regeneratedSections,
                                List<String> stillDegraded, String message) {
            this.success = success;
            this.html = html;
            this.regeneratedSections = regeneratedSections != null ? regeneratedSections : List.of();
            this.stillDegraded = stillDegraded != null ? stillDegraded : List.of();
            this.message = message;
        }

        public static RegenerateResult fail(String message) {
            return new RegenerateResult(false, null, List.of(), List.of(), message);
        }

        public boolean isSuccess() { return success; }
        public String getHtml() { return html; }
        public List<String> getRegeneratedSections() { return regeneratedSections; }
        public List<String> getStillDegraded() { return stillDegraded; }
        public String getMessage() { return message; }
    }

    // ========== 原有生成流程（已废弃，保留兼容） ==========

    /**
     * 执行数据源适配器，获取完整数据上下文
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> executeDataSources(ReportTemplate template, ReportUserController.GenerateRequest request) {
        String title = (request.getReportTitle() != null && !request.getReportTitle().isEmpty())
            ? request.getReportTitle() : template.getTemplateName();
        Map<String, Object> context = baseContext(request, title);

        // T3-2 ATB 模板：数据由 AtbDataAssembler 装配（data_source_config REMOTE → scoreRank/scoreWeightResult 硬数据），
        // 不走旧域 executeSingleAdapter；score_weight_result 合并进 scores 逻辑复用。
        if (isAtbTemplate(template)) {
            if (atbDataAssembler != null) {
                atbDataAssembler.assemble(template.getTemplateCode(), context);
            }
            mergeScoreWeightResult(context);
            injectStudentProvinceRule(context);
            injectStudentProvinceControlLines(context);
            return context;
        }

        try {
            String dsConfig = template.getDataSourceConfig();
            List<Map<String, Object>> configs = parseDataSourceConfigs(dsConfig);
            for (Map<String, Object> config : configs) {
                String type = (String) config.get("type");
                if (type != null) {
                    executeSingleAdapter(type, config, context);
                }
            }
        } catch (Exception e) {
            log.error("[ReportGenerationService] 数据源执行异常: {}", e.getMessage());
        }

        // score_weight_result(8084) 合并进 scores：按 subjectName 匹配，补 full/rate/tier/segment，
        // 保留前端快照的 examName/classRank/schoolRank；前端无该科成绩时以 8084 items 兜底生成。
        mergeScoreWeightResult(context);

        // 省份规则注入 student.provinceRule：供模板 2.5「新高考怎么考、怎么招」与 Agent 解读使用。
        // 优先级: province_rule 数据源（按报告页省份查，V102 配置）→ score_rank.provinceRule（学生档案省份）。
        injectStudentProvinceRule(context);

        // 省控线注入 student.provinceControlLines：供 AI 解读（ProvinceRuleService.buildScoreLines）使用。
        // 优先级: province_control 数据源（按报告页省份查，V101 配置，含最新年份）→ score_rank.provinceControlLines（档案省份）。
        injectStudentProvinceControlLines(context);

        return context;
    }

    /**
     * 省份规则注入 student.provinceRule（数据服务 8084 返回的填报规则）。
     *
     * <p>唯一数据源：{@code province_rule} 数据源（V102 配置，按报告页省份查，31 省全覆盖，权威数据源）。
     * <b>不回退 {@code score_rank.provinceRule}</b>——档案省份口径曾致河北学生展示湖北 45×6 的错省事故，
     * province_rule 上线后该兜底失去存在意义；8084 未覆盖的缺口由 AI ruleTable 兜底、模板置空展示，宁缺勿错。
     * 注入到 {@code student.provinceRule} 后：模板 2.5 可读；GenericPromptAgent 白名单含 student，
     * 规则随 student 进 AI userContent，供 AI 生成 ruleNote/ruleTable（提示词 v12：以输入真实数据为准）。
     */
    @SuppressWarnings("unchecked")
    private void injectStudentProvinceRule(Map<String, Object> context) {
        if (context == null) return;
        Object rule = null;
        Object top = context.get("provinceRule");
        if (top instanceof Map<?, ?> m && !m.isEmpty()) {
            rule = extractPrimaryProvinceRule(m);
        }
        if (rule == null) return;
        Object studentObj = context.get("student");
        if (studentObj instanceof Map<?, ?> student) {
            // student 可能为不可变 Map（请求未带快照时 baseContext 塞 emptyMap），直接 put 会抛
            // UnsupportedOperationException 导致整条流水线失败，故复制为可变 Map 再注入
            Map<String, Object> mutableStudent = new LinkedHashMap<>((Map<String, Object>) student);
            mutableStudent.put("provinceRule", rule);
            context.put("student", mutableStudent);
            log.info("[ReportGenerationService] 省份规则已注入 student.provinceRule: {}",
                rule instanceof Map<?, ?> r ? r.keySet() : rule);
        }
    }

    /**
     * province_rule 数据响应解包：8084 真实返回 {@code {items:[{batch,gkMode,admissionMode,aspirationNum,majorNum,isAdjust}]}}
     * （未传 batch 时本科批+专科批多行），取主行注入 —— 优先 batch 含「本科」，其次志愿数最多；
     * 兼容直接返回单对象的形态（接口契约预留）。取不到主行返回 null（模板回退 AI ruleTable/暂无）。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> extractPrimaryProvinceRule(Map<?, ?> data) {
        Object itemsObj = data.get("items");
        if (itemsObj instanceof List<?> items && !items.isEmpty()) {
            Map<String, Object> best = null;
            for (Object o : items) {
                if (!(o instanceof Map<?, ?> row) || !hasProvinceRuleContent(row)) continue;
                if (best == null) {
                    best = new LinkedHashMap<>((Map<String, Object>) row);
                    continue;
                }
                boolean rowBen = String.valueOf(row.get("batch")).contains("本科");
                boolean bestBen = String.valueOf(best.get("batch")).contains("本科");
                if (rowBen && !bestBen) {
                    best = new LinkedHashMap<>((Map<String, Object>) row);
                } else if (rowBen == bestBen) {
                    Integer rn = toInteger(row.get("aspirationNum"));
                    Integer bn = toInteger(best.get("aspirationNum"));
                    if (rn != null && bn != null && rn > bn) {
                        best = new LinkedHashMap<>((Map<String, Object>) row);
                    }
                }
            }
            return best;
        }
        if (hasProvinceRuleContent(data)) {
            return new LinkedHashMap<>((Map<String, Object>) data);
        }
        return null;
    }

    private static Integer toInteger(Object v) {
        if (v instanceof Number n) return n.intValue();
        try {
            return v == null ? null : Integer.valueOf(String.valueOf(v).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 省份规则是否有实质内容（防空 Map 覆盖） */
    private boolean hasProvinceRuleContent(Map<?, ?> rule) {
        return rule.get("gkMode") != null || rule.get("aspirationNum") != null
                || rule.get("admissionMode") != null || rule.get("batch") != null
                || rule.get("majorNum") != null;
    }

    /**
     * 省控线注入 student.provinceControlLines（消费方: ProvinceRuleService.buildScoreLines → AI prompt，
     * 消费端零改动，形状沿用现有 {year, typeName, batchName, score, rank}）。
     *
     * <p>优先级：① 顶层 {@code provinceControl.items}（province_control 数据源，按报告页省份查，含最新年份，
     * 补 score_rank 数据只到 2025 的缺口）；② {@code scoreRank.provinceControlLines}（score_rank 按学生档案省份返回，兜底）。
     * 8084 items 无科类字段（每批次物理类/历史类各一行），typeName 留空；静态源兜底的 items 带 typeName 时透传
     * （归一化去掉尾缀「类」，buildScoreLines 会再追加）。
     * 注入前做提示词卫生过滤：剔除艺术类/体育类批次，仅保留最新年份往前 4 年，上限 40 条。
     * 模板 2.2 卡读的是顶层 provinceControl / scoreRank，不受本注入影响。
     */
    @SuppressWarnings("unchecked")
    private void injectStudentProvinceControlLines(Map<String, Object> context) {
        if (context == null) return;
        List<Map<String, Object>> lines = null;
        String source = null;
        Object pc = context.get("provinceControl");
        if (pc instanceof Map<?, ?> pm) {
            List<Map<String, Object>> mapped = mapProvinceControlItems(pm.get("items"));
            if (!mapped.isEmpty()) {
                lines = mapped;
                source = "province_control";
            }
        }
        if (lines == null) {
            Object sr = context.get("scoreRank");
            if (sr instanceof Map<?, ?> sm) {
                Object pcl = sm.get("provinceControlLines");
                if (pcl instanceof List<?> l && !l.isEmpty()) {
                    lines = new ArrayList<>();
                    for (Object o : l) {
                        if (o instanceof Map<?, ?> m) {
                            lines.add(new LinkedHashMap<>((Map<String, Object>) m));
                        }
                    }
                    source = "score_rank";
                }
            }
        }
        if (lines == null || lines.isEmpty()) return;
        Object studentObj = context.get("student");
        if (studentObj instanceof Map<?, ?> student) {
            ((Map<String, Object>) student).put("provinceControlLines", lines);
            log.info("[ReportGenerationService] 省控线已注入 student.provinceControlLines: {} 条, 来源={}", lines.size(), source);
        }
    }

    /**
     * 8084/静态源 items[{batch,batchName,(typeName,)year,score,rank,scoreSection,diff}]
     * → 现有 provinceControlLines 形状 {year, typeName?, batchName, score, rank}，附提示词卫生过滤。
     */
    private List<Map<String, Object>> mapProvinceControlItems(Object itemsObj) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (!(itemsObj instanceof List<?> items) || items.isEmpty()) return out;
        int maxYear = 0;
        for (Object o : items) {
            if (o instanceof Map<?, ?> m) {
                maxYear = Math.max(maxYear, parseYear(m.get("year")));
            }
        }
        if (maxYear <= 0) return out;
        for (Object o : items) {
            if (!(o instanceof Map<?, ?> m)) continue;
            String batchName = str(m.get("batchName")) == null ? "" : str(m.get("batchName"));
            // 艺术类/体育类批次与省控线解读无关，剔除
            if (batchName.startsWith("艺术") || batchName.startsWith("体育")) continue;
            int y = parseYear(m.get("year"));
            if (y > 0 && y < maxYear - 3) continue; // 近 4 年
            Map<String, Object> line = new LinkedHashMap<>();
            line.put("year", m.get("year"));
            Object typeName = m.get("typeName");
            if (typeName != null && !String.valueOf(typeName).isBlank()) {
                String t = String.valueOf(typeName);
                line.put("typeName", t.endsWith("类") ? t.substring(0, t.length() - 1) : t);
            }
            line.put("batchName", batchName);
            line.put("score", m.get("score"));
            line.put("rank", m.get("rank"));
            out.add(line);
            if (out.size() >= PROVINCE_CONTROL_LINE_LIMIT) break;
        }
        return out;
    }

    /** AI prompt 省控线条数上限（防数据异常时撑爆提示词） */
    private static final int PROVINCE_CONTROL_LINE_LIMIT = 40;

    private static int parseYear(Object v) {
        if (v == null) return 0;
        String s = String.valueOf(v).trim();
        if (s.length() < 4) return 0;
        try {
            return Integer.parseInt(s.substring(0, 4));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** T3：是否为 ATB 模板（findByCode ATB 回退时 category=ATB 标记） */
    private boolean isAtbTemplate(ReportTemplate template) {
        return template != null && "ATB".equals(template.getCategory());
    }

    /**
     * 将数据服务 score_weight_result（dataView=score_weight_result, params.bizId）返回的
     * items[{subject,score,fullScore,segment}] 合并进 context.scores（引擎统一结构）。
     *
     * <p>匹配规则：按 subjectName 与前端 scores[].scores[] 匹配，补齐 full/rate/tier/segment，
     * 不覆盖前端已有的 classRank/schoolRank；前端 scores 为空/未匹配到该科时，以 8084 数据生成兜底条目。
     *
     * <p>8084 权限：segment 为 T1-T7 分段评级（成绩权重测评算法已算），fullScore 为满分，
     * rate 由 score/fullScore 计算。tier 以 8084 为准，智能体禁止改写（V60/V61 提示词硬约束）。
     */
    @SuppressWarnings("unchecked")
    private void mergeScoreWeightResult(Map<String, Object> context) {
        Object swr = context.get("scoreWeightResult");
        if (!(swr instanceof Map<?, ?> swrMap)) {
            return; // 未配置/未拉回 8084 数据
        }
        Object itemsObj = swrMap.get("items");
        if (!(itemsObj instanceof List<?> items) || items.isEmpty()) {
            log.info("[ReportGenerationService] scoreWeightResult 无 items，跳过合并");
            return;
        }
        // 8084 科目 → 明细（subject, score, fullScore, segment）
        java.util.Map<String, Map<String, Object>> bySubject = new java.util.LinkedHashMap<>();
        for (Object o : items) {
            if (!(o instanceof Map<?, ?> m)) continue;
            String subject = m.get("subject") == null ? "" : String.valueOf(m.get("subject"));
            if (subject.isEmpty()) continue;
            bySubject.put(subject, new java.util.LinkedHashMap<>((Map<String, Object>) m));
        }
        if (bySubject.isEmpty()) return;

        Object scoresObj = context.get("scores");
        if (scoresObj instanceof List<?> exams && !exams.isEmpty()) {
            // 前端 scores：嵌套 [{examName, scores:[{subjectName,score,classRank,schoolRank,...}]}]
            // 只合并第一条考试（或所有考试），按 subjectName 匹配补 full/rate/tier
            boolean anyMatched = false;
            for (Object eo : exams) {
                if (!(eo instanceof Map<?, ?> examMap)) continue;
                Object subObj = examMap.get("scores");
                if (!(subObj instanceof List<?> subs)) continue;
                for (Object so : subs) {
                    if (!(so instanceof Map<?, ?> subMap)) continue;
                    String name = subMap.get("subjectName") == null ? "" : String.valueOf(subMap.get("subjectName"));
                    Map<String, Object> sw = bySubject.get(name);
                    if (sw == null) continue;
                    Map<String, Object> row = (Map<String, Object>) subMap;
                    Object full = sw.get("fullScore");
                    Object score = row.containsKey("score") ? row.get("score") : sw.get("score");
                    double s = score instanceof Number n ? n.doubleValue() : 0d;
                    double f = full instanceof Number n2 ? n2.doubleValue() : 0d;
                    row.put("full", f);
                    row.put("rate", f > 0 ? Math.round(s * 1000d / f) / 10d : null);
                    row.put("tier", sw.get("segment") != null ? String.valueOf(sw.get("segment")) : "");
                    row.put("segment", sw.get("segment") != null ? String.valueOf(sw.get("segment")) : "");
                    if (row.get("score") == null) row.put("score", sw.get("score"));
                    anyMatched = true;
                }
            }
            if (anyMatched) {
                log.info("[ReportGenerationService] 8084 段位已合并进前端 scores");
                return;
            }
            log.warn("[ReportGenerationService] 前端 scores 未匹配到 8084 科目，改用 8084 生成 scores");
        }

        // 兜底：前端无 scores / 未匹配 → 用 8084 items 生成单场"成绩权重测评" scores
        List<Map<String, Object>> mapped = new java.util.ArrayList<>();
        for (Map.Entry<String, Map<String, Object>> e : bySubject.entrySet()) {
            Map<String, Object> sw = e.getValue();
            Object score = sw.get("score");
            Object full = sw.get("fullScore");
            double s = score instanceof Number n ? n.doubleValue() : 0d;
            double f = full instanceof Number n2 ? n2.doubleValue() : 0d;
            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("subjectName", e.getKey());
            row.put("score", s);
            row.put("full", f);
            row.put("rate", f > 0 ? Math.round(s * 1000d / f) / 10d : null);
            row.put("tier", sw.get("segment") != null ? String.valueOf(sw.get("segment")) : "");
            row.put("segment", sw.get("segment") != null ? String.valueOf(sw.get("segment")) : "");
            mapped.add(row);
        }
        Map<String, Object> exam = new java.util.LinkedHashMap<>();
        exam.put("examName", "成绩权重测评");
        exam.put("scores", mapped);
        List<Map<String, Object>> scores = new java.util.ArrayList<>();
        scores.add(exam);
        context.put("scores", scores);
        log.info("[ReportGenerationService] 前端无成绩，8084 scores 兜底生成 {} 科", mapped.size());
    }

    /**
     * 构建基础数据上下文（含studentId、province、subjectType等请求参数）
     */
    private Map<String, Object> baseContext(ReportUserController.GenerateRequest request, String reportTitle) {
        Map<String, Object> context = new HashMap<>();
        context.put("studentId", request.getStudentId());
        context.put("userId", request.getUserId());
        context.put("level", request.getLevel());
        context.put("province", request.getProvince());
        if (request.getProvince() == null && request.getStudent() != null) {
            // 顶层 province 未传时，从 student.enrollArea 兜底（province_control 等按省份查询的数据源需要）
            Object enrollArea = request.getStudent().get("enrollArea");
            if (enrollArea != null && !enrollArea.toString().isBlank()) {
                context.put("province", enrollArea.toString());
                log.info("[ReportGenerationService] province 由 student.enrollArea 兜底: {}", enrollArea);
            }
        }
        context.put("subjectType", request.getSubjectType());
        context.put("batch", request.getBatch());
        context.put("reportTitle", reportTitle);
        context.put("schoolName", request.getSchoolName());
        context.put("subjectCombination", request.getSubjectCombination());
        if (request.getGkInfoId() != null) {
            context.put("gkInfoId", request.getGkInfoId());
        } else {
            context.put("gkInfoId", request.getStudentId());
            log.warn("[ReportGenerationService] gkInfoId未提供, 降级使用studentId: {}", request.getStudentId());
        }
        if (request.getBizId() != null) {
            context.put("bizId", request.getBizId());
            log.info("[ReportGenerationService] bizId注入: {}", request.getBizId());
        }
        context.put("student", request.getStudent() != null ? request.getStudent() : java.util.Collections.emptyMap());
        context.put("scores", request.getScores() != null ? request.getScores() : java.util.Collections.emptyList());
        if (request.getSxpg() != null) {
            context.put("sxpg", request.getSxpg());
        }
        if (request.getXkpt() != null) {
            context.put("xkpt", request.getXkpt());
        }
        if (request.getInterest() != null) {
            context.put("interest", request.getInterest());
        }
        if (request.getDysx() != null) {
            context.put("dysx", request.getDysx());
        }
        if (request.getProfile() != null) {
            context.put("profile", request.getProfile());
        }
        if (request.getXqzd() != null) {
            context.put("xqzd", request.getXqzd());
        }
        return context;
    }

    /**
     * 解析数据源配置JSON（支持数组格式和{sources:[...]}对象格式）
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> parseDataSourceConfigs(String dsConfig) throws Exception {
        if (dsConfig == null || dsConfig.isEmpty()) {
            return defaultDataSourceConfigs();
        }
        String trimmed = dsConfig.trim();
        if (trimmed.startsWith("[")) {
            return objectMapper.readValue(dsConfig, List.class);
        }
        if (trimmed.startsWith("{")) {
            Map<String, Object> root = objectMapper.readValue(dsConfig, Map.class);
            if (root.containsKey("sources")) {
                return (List<Map<String, Object>>) root.get("sources");
            }
            return java.util.Collections.singletonList(root);
        }
        throw new IllegalArgumentException("无法解析 data_source_config, 必须以 [ 或 { 开头");
    }

    /**
     * 默认数据源配置（仅日期函数）
     */
    private List<Map<String, Object>> defaultDataSourceConfigs() {
        return List.of(
                Map.of("type", "BUILTIN", "function", "getCurrentDate", "resultKey", "generateDate")
        );
    }

    private static final Set<String> PROTECTED_KEYS = Set.of(
        "studentId", "userId", "level", "province", "subjectType",
        "batch", "reportTitle", "gkInfoId", "templateCode",
        "schoolName", "subjectCombination");

    /**
     * 安全执行单个数据源适配器（做空检查防止NPE）
     */
    private void executeSingleAdapter(String type, Map<String, Object> config, Map<String, Object> context) {
        var adapter = adapterRegistry.resolve(type);
        log.info("[ReportGenerationService] 适配器解析: type={}, adapter={}", type, adapter);
        if (adapter == null) {
            log.warn("[ReportGenerationService] 适配器未找到: type={}", type);
            return;
        }
        try {
            Map<String, Object> innerConfig = config.containsKey("config") ? (java.util.Map<String, Object>) config.get("config") : config;
        Map<String, Object> result = adapter.fetch(innerConfig, context)
                .block(Duration.ofSeconds(5));
            if (result != null) {
                result.forEach((k, v) -> {
                    if (!PROTECTED_KEYS.contains(k) || context.get(k) == null) {
                        context.put(k, v);
                    }
                });
            }
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 适配器执行失败(降级跳过): type={}, error={}", type, e.getMessage());
        }
    }

    /**
     * 页脚免责声明防遮挡样式（注入渲染后 HTML）。
     * 宿主页（小程序 web-view / 报告详情页）底部常驻固定操作栏（下载PDF/转发邮箱），
     * 报告末尾的免责声明（footer-note）会被其遮挡，仅露出上半部分甚至完全不可见。
     * 此处为 body 预留底部空间，滚动到底时免责声明可完整露出。
     * 安全：仅 @media screen 生效；openhtmltopdf 以 print 媒介渲染，@media screen 整块跳过，
     *       PDF 输出零影响（与 V23 移动端适配层同一策略）。
     */
    private static final String FOOTER_CLEARANCE_CSS =
        "<style>\n"
        + "/* 报告页脚防遮挡：为宿主页底部固定操作栏（下载PDF/转发邮箱）预留空间，免责声明完整可见 */\n"
        + "@media screen {\n"
        + "  body { padding-bottom: 128px; }\n"
        + "}\n"
        + "</style>\n";

    /** 注入标记（幂等判断用）：已注入过的 HTML 不再重复注入 */
    private static final String FOOTER_CLEARANCE_MARKER = "报告页脚防遮挡";

    /** 注入标记（幂等判断用）：D1 界面优化样式已注入过则跳过 */
    private static final String D1_UI_FIX_MARKER = "报告界面优化";

    /**
     * D1 报告界面优化样式（注入渲染后 HTML）：
     * 1. 顶部导航（概览/结论/分析/解读/行动）等距分布，消除胶囊项与文字项间距不均；
     * 2. 隐藏卡片右上角"免费/已解锁"蓝色状态标签，保持卡片右上角干净；
     * 3. 底部免责声明字号略放大、颜色加深，解决文字偏小/偏淡的问题。
     * 安全：选择器均为 D1 模板独有（.nav-inner/.tag-info/.footer-note），对其它报告无副作用。
     */
    private static final String D1_UI_FIX_CSS =
        "<style>\n"
        + "/* 报告界面优化：顶部导航等距分布；隐藏卡片右上角状态标签；免责声明字号便于阅读 */\n"
        + ".nav-inner{justify-content:space-between;gap:10px;}\n"
        + ".tag-info{display:none;}\n"
        + ".footer-note{font-size:11px;color:#64748b;}\n"
        + "</style>\n";

    /** 渲染后注入页脚防遮挡样式（无 </head> 时降级到 </body> 前 / 文档末尾）；幂等：已注入则跳过 */
    private String injectFooterClearance(String html) {
        if (html == null || html.isEmpty()) {
            return html;
        }
        if (html.contains(FOOTER_CLEARANCE_MARKER)) {
            return html;
        }
        int headEnd = html.indexOf("</head>");
        if (headEnd >= 0) {
            return html.substring(0, headEnd) + FOOTER_CLEARANCE_CSS + html.substring(headEnd);
        }
        int bodyEnd = html.indexOf("</body>");
        if (bodyEnd >= 0) {
            return html.substring(0, bodyEnd) + FOOTER_CLEARANCE_CSS + html.substring(bodyEnd);
        }
        return html + FOOTER_CLEARANCE_CSS;
    }

    /** 注入 D1 界面优化样式（幂等）；无 </head> 时降级到 </body> 前 / 文档末尾 */
    private String injectD1UiFix(String html) {
        if (html == null || html.isEmpty()) {
            return html;
        }
        if (html.contains(D1_UI_FIX_MARKER)) {
            return html;
        }
        int headEnd = html.indexOf("</head>");
        if (headEnd >= 0) {
            return html.substring(0, headEnd) + D1_UI_FIX_CSS + html.substring(headEnd);
        }
        int bodyEnd = html.indexOf("</body>");
        if (bodyEnd >= 0) {
            return html.substring(0, bodyEnd) + D1_UI_FIX_CSS + html.substring(bodyEnd);
        }
        return html + D1_UI_FIX_CSS;
    }

    /**
     * FreeMarker渲染HTML
     */
    private String renderHtml(ReportTemplate template, Map<String, Object> dataContext) {
        // T3-2 ATB 模板：BuilderRenderService 渲染组件树（data=装配硬数据+context，ai=编排输出）
        if (isAtbTemplate(template)) {
            return renderAtbHtml(template, dataContext);
        }
        if (template.getHtmlContent() == null || template.getHtmlContent().isEmpty()) {
            return "";
        }
        try {
            String rendered = templateRenderer.render(
                template.getTemplateCode(), template.getHtmlContent(), dataContext);
            return injectD1UiFix(injectFooterClearance(rendered));
        } catch (Exception e) {
            log.warn("[ReportGenerationService] FreeMarker渲染失败: {}", e.getMessage());
            if (e.getCause() != null) {
                log.warn("[ReportGenerationService] FreeMarker cause: {}", e.getCause().toString());
            }
            // Log the root cause stack trace for debugging
            Throwable root = e;
            while (root.getCause() != null) root = root.getCause();
            log.error("[ReportGenerationService] FreeMarker root: {}", root.toString());
            return "<!DOCTYPE html><html><body><p>报告渲染失败，请检查数据完整性</p></body></html>";
        }
    }

    /**
     * T3-2：ATB 模板渲染 — 读 t_atb_template 组件树，BuilderRenderService.render(data + ai)。
     * data = dataContext（含 AtbDataAssembler 装配的 scoreRank/scoreWeightResult + context），
     * ai = dataContext.ai（编排输出，agent 绑定读）。
     */
    @SuppressWarnings("unchecked")
    private String renderAtbHtml(ReportTemplate template, Map<String, Object> dataContext) {
        if (builderRenderService == null || atbTemplateRepository == null) {
            log.warn("[ReportGenerationService] ATB 渲染依赖未注入，降级空 HTML: {}", template.getTemplateCode());
            return "<!DOCTYPE html><html><body></body></html>";
        }
        try {
            com.fkw.reportengine.entity.AtbTemplate atb =
                    atbTemplateRepository.findByTemplateCode(template.getTemplateCode()).orElse(null);
            if (atb == null || atb.getContent() == null || atb.getContent().isBlank()) {
                return "";
            }
            Map<String, Object> data = new LinkedHashMap<>(dataContext);
            Object aiObj = data.remove("ai");
            Map<String, Object> ai = aiObj instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
            com.fkw.reportengine.atb.render.BuilderRenderService.RenderResult result =
                    builderRenderService.render(atb.getContent(), new com.fkw.reportengine.atb.render.RenderContext(data, ai));
            // T6 数字回检：渲染后对 agent 输出做数字质检（防幻觉三铁律——数字可追溯/估算必标注）
            runNumberBackcheck(ai, data);
            return result.html();
        } catch (Exception e) {
            log.error("[ReportGenerationService] ATB 渲染失败: template={}, error={}", template.getTemplateCode(), e.getMessage());
            return "<!DOCTYPE html><html><body><p>报告渲染失败，请检查数据完整性</p></body></html>";
        }
    }

    /**
     * T6 数字回检（防幻觉三铁律）：渲染后对 agent 输出数字做质检。
     * <ul>
     *   <li>conversion.schoolPct（校内百分位）精确演算回检（校排/总数）；</li>
     *   <li>conversion.rank 与 context 校排跨源一致性；</li>
     *   <li>province.range/conversion.output 估算标注（AI 预估须声明）。</li>
     * </ul>
     * 最小试点：只记录日志不拦截（DEVIATION/估算标注打 WARN）；完整拦截在 T7 agent 重构后。
     */
    @SuppressWarnings("unchecked")
    private void runNumberBackcheck(Map<String, Object> ai, Map<String, Object> data) {
        if (reportNumberBackchecker == null || ai == null || ai.isEmpty()) {
            return;
        }
        Object report = ai.get("xqzd_d1_report");
        if (!(report instanceof Map<?, ?> reportMap)) {
            return; // 非 D1 报告或编排未产出，跳过
        }
        try {
            List<com.fkw.reportengine.reportcheck.BackcheckItem> items =
                    reportNumberBackchecker.check((Map<String, Object>) reportMap, data);
            if (items.isEmpty()) {
                return;
            }
            StringBuilder sb = new StringBuilder();
            for (com.fkw.reportengine.reportcheck.BackcheckItem item : items) {
                sb.append(item.field()).append('=').append(item.status()).append(';');
            }
            long bad = items.stream().filter(i -> i.status()
                    != com.fkw.reportengine.reportcheck.BackcheckItem.Status.PASS).count();
            if (bad > 0) {
                log.warn("[数字回检] 发现 {} 项非 PASS: {} | items={}", bad, sb, items);
            } else {
                log.info("[数字回检] 全部 PASS: {}", sb);
            }
        } catch (Exception e) {
            log.warn("[数字回检] 执行失败(非致命): {}", e.getMessage());
        }
    }

    /**
     * 生成PDF并上传到MinIO
     *
     * 降级链:
     *   L1: PDF生成成功 + MinIO上传成功 → 返回CDN URL
     *   L2: PDF生成成功 + MinIO失败 → 返回fallback标识（前端降级为HTML查看）
     *   L3: PDF生成失败 → 返回null（前端降级为HTML查看）
     */
    private String generatePdf(String taskId, String html, ReportTemplate template, Long studentId, String reportTitle) {
        try {
            // PDF 渲染引擎由模板配置驱动（t_report_template.pdf_engine；AGENTS.md 红线：禁 templateCode 字面量分支）
            PdfRenderer renderer = pdfRendererRegistry.resolve(template.getPdfEngine());
            // 页眉/页脚由模板配置驱动（pdf_header/pdf_footer，支持 {reportTitle}/{page}/{total} 占位符；仅 chromium 引擎渲染）
            PdfRenderOptions options = PdfRenderOptions.builder()
                .headerText(resolvePdfPlaceholder(template.getPdfHeader(), reportTitle))
                .footerText(resolvePdfPlaceholder(template.getPdfFooter(), reportTitle))
                .build();
            byte[] pdfBytes = renderer.render(html, options);
            // PDF 质量检测（非空/页数>0/上限/A4；失败抛异常 → 外层 catch 降级 HTML + 结构化日志，禁静默空 PDF）
            pdfQualityChecker.validate(pdfBytes, options,
                new PdfQualityChecker.QualityContext(taskId, template.getTemplateCode(), template.getVersion()));
            log.info("[ReportGenerationService] taskId={} PDF生成成功: {}KB, engine={}",
                taskId, pdfBytes.length / 1024, renderer.engineName());

            // 始终本地保存一份
            saveLocalFile(taskId, pdfBytes, ".pdf", "PDF");

            String pdfUrl;
            if (fileStorageService != null) {
                pdfUrl = fileStorageService.uploadPdfWithRetry(
                    pdfBytes, template.getTemplateCode(), studentId, true);
                if (pdfUrl.startsWith("/fallback/")) {
                    log.warn("[ReportGenerationService] taskId={} MinIO上传降级, 返回fallback URL", taskId);
                }
            } else {
                pdfUrl = desktopPath(taskId, ".pdf").toString();
                log.info("[ReportGenerationService] PDF已保存到桌面: {}", pdfUrl);
            }
            return pdfUrl;

        } catch (Exception e) {
            log.error("[ReportGenerationService] taskId={} PDF生成失败: {}", taskId, e.getMessage());
            return null;
        }
    }

    /**
     * 解析 PDF 页眉/页脚文本占位符（{reportTitle} → 报告标题；{page}/{total} 由渲染器替换）。
     * 空/空白返回 null（不渲染对应页眉/页脚）。
     */
    private String resolvePdfPlaceholder(String text, String reportTitle) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String resolved = text;
        if (reportTitle != null) {
            resolved = resolved.replace("{reportTitle}", reportTitle);
        }
        return resolved;
    }

    /**
     * 获取本地降级存储路径（MinIO不可用时保存到本地）
     */
    private java.nio.file.Path desktopPath(String taskId, String ext) {
        String fallbackDir = System.getProperty("diandian.report.fallback-dir", "/opt/diandian/fallback");
        try {
            java.nio.file.Files.createDirectories(java.nio.file.Path.of(fallbackDir));
        } catch (Exception e) {
            log.warn("[ReportGenerationService] fallback目录创建失败: {}", fallbackDir, e);
        }
        return java.nio.file.Path.of(fallbackDir, "report-" + taskId + ext);
    }

    /**
     * 保存文本内容到本地降级目录
     */
    private void saveLocalFile(String taskId, String content, String ext, String label) {
        try {
            java.nio.file.Files.writeString(desktopPath(taskId, ext), content);
            log.info("[ReportGenerationService] {}已保存到桌面: report-{}{}", label, taskId, ext);
        } catch (Exception e) {
            log.warn("[ReportGenerationService] {}保存失败: {}", label, e.getMessage());
        }
    }

    private void saveLocalFile(String taskId, byte[] bytes, String ext, String label) {
        try {
            java.nio.file.Files.write(desktopPath(taskId, ext), bytes);
            log.info("[ReportGenerationService] {}已保存到桌面: report-{}{}", label, taskId, ext);
        } catch (Exception e) {
            log.warn("[ReportGenerationService] {}保存失败: {}", label, e.getMessage());
        }
    }

    /**
     * 检查幂等性
     */
    private String checkIdempotency(String key) {
        try {
            return redisTemplate.opsForValue().get(key);
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 幂等校验Redis异常: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Hook链校验AI输出内容
     * Validation is now handled by AgentScope Middleware chain (FormatCheck/IncrementalFix).
     * This method provides a basic sanity check as a safety net.
     *
     * @return validated content, or null if basic validation fails
     */
    private String validateAiContent(Map<String, Object> dataContext, String aiContent) {
        try {
            if (aiContent == null || aiContent.isBlank()) return null;
            String trimmed = aiContent.trim();
            if (trimmed.startsWith("```")) {
                trimmed = trimmed.replaceAll("^```(?:json)?\\s*", "").replaceAll("\\s*```$", "").trim();
            }
            objectMapper.readTree(trimmed);
            return trimmed;
        } catch (Exception e) {
            log.warn("[ReportGenerationService] basic JSON validation failed (degraded): {}", e.getMessage());
            return aiContent; // shortcut: basic pass-through; AgentScope Middleware handles real validation
        }
    }

    // ========== 能量豆 ==========

    /**
     * 根据报告等级解析能量豆消耗
     */
    private static int resolveEnergyCost(Integer level) {
        return switch (level != null ? level : 1) {
            case 2 -> 50;
            case 3 -> 100;
            case 4 -> 200;
            default -> 30;
        };
    }

    /**
     * 预扣能量豆（强约束）
     *
     * - 余额不足 → 抛 INSUFFICIENT_ENERGY(10904)，拒绝生成
     * - 能量豆服务不可用/超时/熔断 → 抛 SERVICE_UNAVAILABLE，拒绝生成（不允许无扣点放行）
     * - 扣点失败时清理幂等键，避免 5 秒内重试命中幽灵 taskId
     */
    private void tryDeductEnergyOrThrow(ReportUserController.GenerateRequest request, int energyCost, String taskId) {
        if (energyCost <= 0) return;
        if (energyBeanClient == null) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE.getCode(), "能量豆服务未配置，无法生成报告");
        }
        try {
            Boolean ok = energyBeanClient.deduct(request.getUserId(), energyCost, taskId).block(Duration.ofSeconds(3));
            if (Boolean.TRUE.equals(ok)) {
                log.info("[ReportGenerationService] 能量豆预扣成功: userId={}, amount={}, taskId={}",
                        request.getUserId(), energyCost, taskId);
                return;
            }
            log.warn("[ReportGenerationService] 能量豆预扣失败(余额不足): userId={}, amount={}, taskId={}",
                    request.getUserId(), energyCost, taskId);
            cleanupIdempotencyKey(request);
            throw new ApiException(ErrorCode.INSUFFICIENT_ENERGY.getCode(), "能量豆不足，无法生成报告");
        } catch (ApiException ae) {
            throw ae;
        } catch (Exception e) {
            log.error("[ReportGenerationService] 能量豆预扣异常(拒绝生成): userId={}, taskId={}, error={}",
                    request.getUserId(), taskId, e.getMessage());
            cleanupIdempotencyKey(request);
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE.getCode(), "能量豆扣点失败，请稍后重试");
        }
    }

    /** 扣点失败后删除幂等键，允许用户立即重试（正常提交流程中该键为 5s TTL） */
    private void cleanupIdempotencyKey(ReportUserController.GenerateRequest request) {
        try {
            redisTemplate.delete(buildIdempotencyKey(request));
        } catch (Exception ex) {
            log.warn("[ReportGenerationService] 幂等键清理失败(非致命): {}", ex.getMessage());
        }
    }

    /**
     * 退还能量豆（异步，失败不阻断主流程）
     */
    private void tryRefundEnergy(Long userId, int amount, String taskId) {
        if (energyBeanClient == null || amount <= 0) return;
        try {
            energyBeanClient.refund(userId, amount, taskId).subscribe(
                ok -> log.info("[ReportGenerationService] 能量豆退点成功: userId={}, amount={}", userId, amount),
                e -> log.warn("[ReportGenerationService] 能量豆退点失败: {}", e.getMessage())
            );
        } catch (Exception e) {
            log.warn("[ReportGenerationService] 能量豆退点异常: {}", e.getMessage());
        }
    }
}
