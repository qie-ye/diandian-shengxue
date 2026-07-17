package com.fkw.reportengine.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * SpringDoc OpenAPI 配置
 *
 * 访问地址: http://localhost:8082/swagger-ui.html
 * API文档JSON: http://localhost:8082/v3/api-docs
 */
@Configuration
public class OpenApiConfig {

    @Value("server.port:8082")
    private String serverPort;

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
            .info(new Info()
                .title("点点升学 · 报告模板引擎 API")
                .description("报告模板管理、渲染、PDF生成、AI可信管道")
                .version("1.0.0-SNAPSHOT")
                .contact(new Contact()
                    .name("点点升学技术团队")
                    .email("tech@diandian.com"))
                .license(new License()
                    .name("Proprietary")
                    .url("https://diandian.com")))
            .servers(List.of(
                new Server().url("http://localhost:" + serverPort).description("本地开发环境"),
                new Server().url("https://api.diandian.com").description("生产环境")
            ));
    }
}
