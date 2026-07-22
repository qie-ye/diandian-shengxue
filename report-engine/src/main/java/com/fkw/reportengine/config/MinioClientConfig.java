package com.fkw.reportengine.config;

import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

@Slf4j
@Configuration
@ConditionalOnProperty(prefix = "diandian.report.minio", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MinioClientConfig {

    @Autowired
    private ReportProperties reportProperties;

    @Bean
    public MinioClient minioClient() {
        ReportProperties.MinioConfig mc = reportProperties.getMinio();

        OkHttpClient httpClient = new OkHttpClient.Builder()
            .connectTimeout(mc.getUploadTimeoutSeconds(), TimeUnit.SECONDS)
            .writeTimeout(mc.getUploadTimeoutSeconds(), TimeUnit.SECONDS)
            .readTimeout(mc.getUploadTimeoutSeconds(), TimeUnit.SECONDS)
            .build();

        MinioClient client = MinioClient.builder()
            .endpoint(mc.getEndpoint())
            .credentials(mc.getAccessKey(), mc.getSecretKey())
            .httpClient(httpClient)
            .build();

        log.info("[MinioConfig] MinIO客户端初始化: endpoint={}, bucket={}",
            mc.getEndpoint(), mc.getBucket());

        ensureBucket(client, mc.getBucket());
        return client;
    }

    private void ensureBucket(MinioClient client, String bucket) {
        if (client == null) return;
        try {
            boolean exists = client.bucketExists(
                BucketExistsArgs.builder().bucket(bucket).build());
            if (!exists) {
                client.makeBucket(
                    MakeBucketArgs.builder().bucket(bucket).build());
                log.info("[MinioConfig] Bucket 已自动创建: {}", bucket);
            }
        } catch (Exception e) {
            log.warn("[MinioConfig] Bucket 检查/创建失败(非致命): {}", e.getMessage());
        }
    }
}
