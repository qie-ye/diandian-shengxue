package com.fkw.reportengine;

import com.fkw.reportengine.config.ReportProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = {"com.fkw.common", "com.fkw.reportengine"})
@EnableAsync
@EnableScheduling
@EnableConfigurationProperties(ReportProperties.class)
public class ReportEngineApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReportEngineApplication.class, args);
    }
}