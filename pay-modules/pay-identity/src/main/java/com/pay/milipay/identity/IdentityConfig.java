package com.pay.milipay.identity;

import com.pay.milipay.contracts.identity.TokenVersionStore;
import com.pay.milipay.contracts.identity.TenantLeaseStore;
import com.pay.milipay.contracts.identity.IdentityApi;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 仅在 pay.identity.enabled=true（local/staging/prod）时装配身份持久层；
 * 默认测试上下文不连库，保持 P1 快速冒烟。
 */
@Configuration
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
@MapperScan("com.pay.milipay.identity.mapper")
public class IdentityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    @Primary
    public TokenVersionStore dbTokenVersionStore(IdentityApi identityApi) {
        return identityApi::tokenVersion;
    }

    @Bean
    @Primary
    public TenantLeaseStore dbTenantLeaseStore(IdentityApi identityApi) {
        return identityApi::tenantActive;
    }
}
