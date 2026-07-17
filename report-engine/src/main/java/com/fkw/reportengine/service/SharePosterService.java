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

@Slf4j
@Component
public class SharePosterService {

    private final ReportProperties reportProperties;
    private final ObjectMapper objectMapper;

    public SharePosterService(ReportProperties reportProperties, ObjectMapper objectMapper) {
        this.reportProperties = reportProperties;
        this.objectMapper = objectMapper;
    }

    public byte[] generatePoster(String taskId, ReportGenerationLog generationLog) {
        try {
            BufferedImage image = new BufferedImage(800, 1200, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, 800, 1200);

            g.setColor(new Color(37, 99, 235));
            g.fillRect(0, 0, 800, 80);
            g.setColor(Color.WHITE);
            g.setFont(new Font("Microsoft YaHei", Font.BOLD, 28));
            g.drawString("Report Share", 200, 50);

            g.setColor(Color.BLACK);
            g.setFont(new Font("Microsoft YaHei", Font.PLAIN, 20));
            g.drawString("Template: " + (generationLog != null ? generationLog.getTemplateCode() : taskId), 50, 150);
            g.drawString("Timestamp: " + LocalDateTime.now(), 50, 200);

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