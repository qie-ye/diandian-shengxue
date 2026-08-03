package com.fkw.reportengine.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.reportengine.config.ReportProperties;
import com.fkw.reportengine.entity.ReportGenerationLog;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import javax.imageio.ImageIO;

/**
 * 分享海报生成服务
 *
 * 基于 Java AWT 在服务端无头渲染分享海报图片（PNG格式），
 * 用于报告分享场景（微信/朋友圈等）。
 *
 * 限制: 当前为存根实现，生成简单的占位海报，后续可替换为模板引擎渲染。
 */
@Slf4j
@Component
public class SharePosterService {

    private final ReportProperties reportProperties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public SharePosterService(ReportProperties reportProperties) {
        this.reportProperties = reportProperties;
    }

    /**
     * 生成分享海报PNG
     *
     * 当前为占位实现（蓝底白字 + 基本信息），后续可升级为模板化海报。
     *
     * @param taskId         任务ID
     * @param generationLog  报告生成日志（可为null）
     * @return PNG字节数组，生成失败返回null
     */
    public byte[] generatePoster(String taskId, ReportGenerationLog generationLog) {
        try {
            // 画布: 800×1200, RGB白底
            BufferedImage image = new BufferedImage(800, 1200, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, 800, 1200);

            // 顶部蓝色条
            g.setColor(new Color(37, 99, 235));
            g.fillRect(0, 0, 800, 80);
            g.setColor(Color.WHITE);
            g.setFont(new Font("Microsoft YaHei", Font.BOLD, 28));
            g.drawString("Report Share", 200, 50);

            // 模板信息
            g.setColor(Color.BLACK);
            g.setFont(new Font("Microsoft YaHei", Font.PLAIN, 20));
            g.drawString("Template: " + (generationLog != null ? generationLog.getTemplateCode() : taskId), 50, 150);
            g.drawString("Timestamp: " + LocalDateTime.now(), 50, 200);

            // 底部提示
            g.setColor(Color.GRAY);
            g.setFont(new Font("Microsoft YaHei", Font.PLAIN, 14));
            g.drawString("Scan to view full report", 320, 1150);

            g.dispose();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(image, "png", baos);
            return baos.toByteArray();
        } catch (Exception e) {
            log.error("[SharePoster] Failed to generate poster: {}", e.getMessage());
            return null;
        }
    }
}
