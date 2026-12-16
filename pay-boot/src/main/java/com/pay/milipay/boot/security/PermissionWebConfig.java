package com.pay.milipay.boot.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.contracts.govern.LogWriteApi;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 注册权限码拦截器：覆盖 admin / partner / mch / dm 四族后台接口。
 */
@Configuration
public class PermissionWebConfig implements WebMvcConfigurer {

    private final ObjectMapper objectMapper;
    private final ObjectProvider<LogWriteApi> logWriteApiProvider;

    public PermissionWebConfig(ObjectMapper objectMapper,
                               ObjectProvider<LogWriteApi> logWriteApiProvider) {
        this.objectMapper = objectMapper;
        this.logWriteApiProvider = logWriteApiProvider;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        LogWriteApi logWriteApi = Optional.ofNullable(logWriteApiProvider)
                .map(p -> p.getIfAvailable()).orElse(null);
        registry.addInterceptor(new PermissionInterceptor(objectMapper, logWriteApi))
                .addPathPatterns("/v1/admin/**", "/v1/partner/**", "/v1/mch/**", "/v1/dm/**");
    }
}
