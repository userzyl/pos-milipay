package com.pay.milipay.boot.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 由 springdoc 扫描注解生成，不维护手写 YAML。
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI payOpenApi() {
        return new OpenAPI().info(new Info()
                .title("POS-MiliPay API")
                .version("v1")
                .description("统一信封：code/message/request_id/data/trace_id；失败另带 retryable/action/doc_url"));
    }
}
