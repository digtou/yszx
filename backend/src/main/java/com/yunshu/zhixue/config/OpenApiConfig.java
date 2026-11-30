package com.yunshu.zhixue.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.Components;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 契约配置（02 D21：springdoc 导出的 openapi.json 是两端类型的唯一契约源）。
 *
 * <p>生成物不入库；前端用 openapi-typescript 生成 {@code src/types/generated/}。
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI yszxOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("云枢智学 API")
                        .description("学员端 /api/portal/v1，管理端 /api/admin/v1；"
                                + "统一响应 {code,message,data,fieldErrors,fileErrors}")
                        .version("v1"))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}