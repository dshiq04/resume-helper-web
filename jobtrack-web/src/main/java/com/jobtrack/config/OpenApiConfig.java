package com.jobtrack.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * springdoc-openapi 配置：自动为全部 REST 接口生成 OpenAPI 文档。
 *
 * <p>访问入口：{@code /swagger-ui.html}（页面）与 {@code /v3/api-docs}（元数据）。
 * 生产环境必须在 application-prod.yml 中同时关闭 api-docs 与 swagger-ui，
 * 只关 UI 不关 api-docs 仍会泄露全部接口元数据。</p>
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("履途 ResumeTrail API")
                        .description("多用户简历投递管理服务：投递台账、状态时间线、简历库、统计与分享。")
                        .version("v1.2.1"))
                .components(new Components()
                        // 登录后的 JWT：Swagger UI 右上角 Authorize 填入 Bearer Token。
                        .addSecuritySchemes("bearer-jwt", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
