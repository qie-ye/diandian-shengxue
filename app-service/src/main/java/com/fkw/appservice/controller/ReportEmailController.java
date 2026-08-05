package com.fkw.appservice.controller;

import com.fkw.common.ApiResponse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import jakarta.mail.internet.MimeMessage;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * 报表引擎报告（taskId）转发至邮箱。
 * 本地/直连场景：app-service 从 report-engine 拉取 PDF 后经 SMTP 发送。
 * 线上经 nginx 分流时，同一路径由 yudao 处理。
 */
@Slf4j
@RestController
@RequestMapping("/app-api/gk/report")
@RequiredArgsConstructor
public class ReportEmailController {

    private final JavaMailSender mailSender;

    /** 拉取 PDF 使用的 report-engine 地址（独立配置，便于本地测试直连线上模版引擎） */
    @Value("${fkw.services.report-engine.pdf-url:http://8.130.162.12:8081}")
    private String pdfBaseUrl;

    /** SMTP 发件人账号（必须与授权用户名一致，QQ 邮箱要求 from 等于授权用户） */
    @Value("${spring.mail.username:42650593@qq.com}")
    private String mailUsername;

    @PostMapping("/send-email-by-task")
    public Mono<ApiResponse<Void>> sendEmailByTask(@RequestBody SendByTaskReq req) {
        if (req.getTaskId() == null || req.getTaskId().isBlank()) {
            return Mono.just(ApiResponse.<Void>fail(10001, "taskId不能为空"));
        }
        if (req.getEmail() == null || req.getEmail().isBlank()) {
            return Mono.just(ApiResponse.<Void>fail(10001, "email不能为空"));
        }
        return downloadPdf(req.getTaskId())
            .flatMap(pdfBytes -> {
                if (pdfBytes == null || pdfBytes.length == 0) {
                    return Mono.just(ApiResponse.<Void>fail(10001, "未找到对应的报告PDF"));
                }
                try {
                    sendMail(req.getEmail(), req.getUserId(), pdfBytes);
                    return Mono.just(ApiResponse.<Void>success());
                } catch (Exception e) {
                    log.error("[ReportEmail] 发送失败: taskId={}, error={}", req.getTaskId(), e.getMessage());
                    return Mono.just(ApiResponse.<Void>fail(10001, "邮件发送失败: " + e.getMessage()));
                }
            })
            .onErrorResume(e -> {
                log.error("[ReportEmail] 拉取PDF失败: taskId={}, error={}", req.getTaskId(), e.getMessage());
                return Mono.just(ApiResponse.<Void>fail(10001, "报告PDF获取失败"));
            });
    }

    private Mono<byte[]> downloadPdf(String taskId) {
        return WebClient.builder()
            .baseUrl(pdfBaseUrl)
            // 增大内存缓冲上限：默认 256KB 无法承载报告 PDF（>256KB 会抛 Exceeded limit on max bytes to buffer）
            .codecs(configurer -> configurer.defaultCodecs().maxInMemorySize(64 * 1024 * 1024))
            .build()
            .get()
            .uri("/api/report/download/{taskId}", taskId)
            .exchangeToMono(response -> {
                if (response.statusCode().is2xxSuccessful()) {
                    return response.bodyToMono(byte[].class);
                } else {
                    return response.bodyToMono(String.class)
                        .flatMap(body -> Mono.error(new RuntimeException("PDF download failed: " + body)));
                }
            })
            .timeout(Duration.ofSeconds(30))
            .doOnError(e -> log.error("[ReportEmail] 从report-engine下载PDF失败: taskId={}, url={}, error={}",
                taskId, pdfBaseUrl, e.getMessage()));
    }

    private void sendMail(String toEmail, Long userId, byte[] pdfBytes) throws Exception {
        File pdfFile = File.createTempFile("zy_report_", ".pdf");
        pdfFile.deleteOnExit();
        java.nio.file.Files.write(pdfFile.toPath(), pdfBytes);

        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
        helper.setFrom(mailUsername);
        helper.setTo(toEmail);
        helper.setSubject("高考志愿分析报告 " + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd")));
        helper.setText("尊敬的考生：\n\n您的志愿分析报告已生成，详见附件 PDF。\n\n—— 点点升学", false);
        helper.addAttachment("志愿分析报告.pdf", pdfFile);
        mailSender.send(message);
        log.info("[ReportEmail] 邮件已发送: to={}, userId={}", toEmail, userId);
    }

    @Data
    public static class SendByTaskReq {
        private Long userId;
        @NotNull
        private String email;
        @NotBlank
        private String taskId;
    }
}
