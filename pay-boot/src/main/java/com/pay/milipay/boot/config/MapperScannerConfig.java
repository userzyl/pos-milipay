package com.pay.milipay.boot.config;

import org.mybatis.spring.mapper.MapperScannerConfigurer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 显式 Mapper 扫描：identity/channel 走 platform 主会话，merchant 走 tenant 会话。
 * 不能在同一上下文用多个 @MapperScan——扫描器 Bean 会互相覆盖，导致表被路由到错误 schema。
 */
@Configuration
public class MapperScannerConfig {

    @Bean(name = "identityMapperScanner")
    @ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
    public static MapperScannerConfigurer identityMapperScanner() {
        return scanner("com.pay.milipay.identity.mapper", "platformSqlSessionTemplate");
    }

    @Bean(name = "channelMapperScanner")
    @ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
    public static MapperScannerConfigurer channelMapperScanner() {
        return scanner("com.pay.milipay.channel.mapper", "platformSqlSessionTemplate");
    }

    @Bean(name = "routeMapperScanner")
    @ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
    public static MapperScannerConfigurer routeMapperScanner() {
        return scanner("com.pay.milipay.route.mapper", "platformSqlSessionTemplate");
    }

    @Bean(name = "merchantMapperScanner")
    @ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
    public static MapperScannerConfigurer merchantMapperScanner() {
        return scanner("com.pay.milipay.merchant.mapper", "tenantSqlSessionTemplate");
    }

    private static MapperScannerConfigurer scanner(String basePackage, String sqlSessionTemplate) {
        MapperScannerConfigurer configurer = new MapperScannerConfigurer();
        configurer.setBasePackage(basePackage);
        configurer.setSqlSessionTemplateBeanName(sqlSessionTemplate);
        return configurer;
    }
}
