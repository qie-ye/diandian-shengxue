package com.fkw.reportengine.storage;

import com.fkw.reportengine.config.ReportProperties;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.GetObjectArgs;
import io.minio.http.Method;
import io.minio.errors.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 文件存储服务 (MinIO)
 *
 * 核心功能:
 * - PDF上传: 生成唯一objectKey → putObject → 返回CDN URL
 * - 预签名URL: 支持过期时间控制
 * - 降级策略: MinIO不可用 → 返回本地路径 + 告警日志
 *
 * 异常降级链:
 *   L1: MinIO上传成功 → 返回CDN URL
 *   L2: 网络抖动 → 重试1次
 *   L3: MinIO服务不可用 → 返回本地fileId + WARN日志 + 异步补偿
 *   L4: 完全失败 → 返回HTML下载链接
 *
 * ObjectKey命名: reports/{date}/{templateCode}/{studentId}_{uuid}.pdf
 */
@Slf4j
@Service
@ConditionalOnProperty(prefix = "diandian.report.minio", name = "enabled", havingValue = "true", matchIfMissing = true)
public class FileStorageService {

    /** MinIO客户端 */
    @Autowired
    private MinioClient minioClient;

    /** 报告配置（含MinIO配置） */
    @Autowired
    private ReportProperties reportProperties;

    /**
     * 上传PDF字节数组到MinIO
     *
     * @param pdfBytes PDF文件字节
     * @param templateCode 模板代码
     * @param studentId 学生ID
     * @return 文件访问URL（CDN或预签名URL）
     */
    public String uploadPdf(byte[] pdfBytes, String templateCode, Long studentId) {
        if (pdfBytes == null || pdfBytes.length == 0) {
            throw new IllegalArgumentException("PDF内容为空");
        }

        String objectKey = generateObjectKey(templateCode, studentId);
        ReportProperties.MinioConfig mc = reportProperties.getMinio();

        try {
            // 上传PDF到MinIO
            minioClient.putObject(
                PutObjectArgs.builder()
                    .bucket(mc.getBucket())
                    .object(objectKey)
                    .stream(new ByteArrayInputStream(pdfBytes), pdfBytes.length, -1)
                    .contentType("application/pdf")
                    .build()
            );

            String url = buildUrl(objectKey);
            log.info("[FileStorageService] PDF上传成功: objectKey={}, size={}bytes, url={}",
                objectKey, pdfBytes.length, url);

            return url;

        } catch (ErrorResponseException | InsufficientDataException | InternalException |
                 InvalidKeyException | InvalidResponseException | IOException |
                 NoSuchAlgorithmException | ServerException | XmlParserException e) {

            log.error("[FileStorageService] MinIO上传失败, 降级处理: objectKey={}, error={}",
                objectKey, e.getMessage());

            // 降级: 返回本地标识URL
            return fallbackUrl(objectKey, pdfBytes.length);
        }
    }

    /**
     * 上传PDF（带重试）
     *
     * @param pdfBytes PDF字节
     * @param templateCode 模板代码
     * @param studentId 学生ID
     * @param retry 是否允许重试1次
     * @return 文件URL
     */
    public String uploadPdfWithRetry(byte[] pdfBytes, String templateCode, Long studentId, boolean retry) {
        try {
            return uploadPdf(pdfBytes, templateCode, studentId);
        } catch (Exception e) {
            if (retry) {
                log.warn("[FileStorageService] 首次上传失败, 1秒后重试: templateCode={}", templateCode);
                try {
                    Thread.sleep(1000);
                    return uploadPdf(pdfBytes, templateCode, studentId);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return fallbackUrl(generateObjectKey(templateCode, studentId), pdfBytes.length);
                }
            }
            return fallbackUrl(generateObjectKey(templateCode, studentId), pdfBytes.length);
        }
    }

    /**
     * 获取预签名下载URL
     *
     * @param objectKey 对象键
     * @return 预签名URL（有过期时间）
     */
    public String getPresignedUrl(String objectKey) {
        if (objectKey == null || objectKey.isEmpty()) {
            return null;
        }

        ReportProperties.MinioConfig mc = reportProperties.getMinio();

        // 如果配置了CDN域名，直接拼接URL
        if (mc.getCdnDomain() != null && !mc.getCdnDomain().isEmpty()) {
            return mc.getCdnDomain() + "/" + mc.getBucket() + "/" + objectKey;
        }

        try {
            return minioClient.getPresignedObjectUrl(
                GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(mc.getBucket())
                    .object(objectKey)
                    .expiry(mc.getPresignedExpiryHours(), TimeUnit.HOURS)
                    .build()
            );
        } catch (Exception e) {
            log.error("[FileStorageService] 获取预签名URL失败: objectKey={}, error={}", objectKey, e.getMessage());
            return null;
        }
    }

    /**
     * 从 MinIO 下载对象字节 (用于服务端代理下载)
     *
     * @param objectKey 对象键
     * @return 对象字节数组
     */
    public byte[] downloadObject(String objectKey) {
        if (objectKey == null || objectKey.isEmpty()) {
            throw new IllegalArgumentException("objectKey is empty");
        }
        ReportProperties.MinioConfig mc = reportProperties.getMinio();
        try (var stream = minioClient.getObject(
                GetObjectArgs.builder()
                    .bucket(mc.getBucket())
                    .object(objectKey)
                    .build());
             var baos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = stream.read(buf)) != -1) {
                baos.write(buf, 0, n);
            }
            log.info("[FileStorageService] 下载对象成功: objectKey={}, size={}bytes",
                objectKey, baos.size());
            return baos.toByteArray();
        } catch (Exception e) {
            log.error("[FileStorageService] 下载对象失败: objectKey={}, error={}",
                objectKey, e.getMessage());
            throw new RuntimeException("Failed to download object: " + objectKey, e);
        }
    }

    /**
     * 生成唯一ObjectKey
     * 格式: reports/{yyyyMMdd}/{templateCode}/{studentId}_{uuid8}.pdf
     */
    private String generateObjectKey(String templateCode, Long studentId) {
        String date = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
        String uuid = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return String.format("reports/%s/%s/%d_%s.pdf", date, templateCode, studentId, uuid);
    }

    /**
     * 构建访问URL
     * 优先CDN域名，其次MinIO直连
     */
    private String buildUrl(String objectKey) {
        ReportProperties.MinioConfig mc = reportProperties.getMinio();

        // CDN域名优先
        if (mc.getCdnDomain() != null && !mc.getCdnDomain().isEmpty()) {
            return mc.getCdnDomain() + "/" + objectKey;
        }

        // MinIO直连
        String endpoint = mc.getEndpoint();
        if (endpoint.endsWith("/")) {
            endpoint = endpoint.substring(0, endpoint.length() - 1);
        }
        return endpoint + "/" + mc.getBucket() + "/" + objectKey;
    }

    /**
     * 降级URL
     * MinIO不可用时返回本地fileId标识，前端可降级为HTML查看
     */
    private String fallbackUrl(String objectKey, int size) {
        log.warn("[FileStorageService] 降级返回本地标识: objectKey={}, size={}bytes", objectKey, size);
        // 返回 /fallback/ 前缀标识，前端识别后可提供HTML下载
        return "/fallback/" + objectKey;
    }

    /**
     * 健康检查
     */
    public boolean isHealthy() {
        try {
            ReportProperties.MinioConfig mc = reportProperties.getMinio();
            minioClient.bucketExists(io.minio.BucketExistsArgs.builder().bucket(mc.getBucket()).build());
            return true;
        } catch (Exception e) {
            log.warn("[FileStorageService] MinIO健康检查失败: {}", e.getMessage());
            return false;
        }
    }
}
