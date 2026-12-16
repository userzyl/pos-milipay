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

    /**
     * 商户域的平台库表（guarantee_flow）单独扫到平台会话；
     * 放进 merchant.mapper 会被租户会话扫描，写入租户库必失败。
     */
    @Bean(name = "merchantPlatformMapperScanner")
    @ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
    public static MapperScannerConfigurer merchantPlatformMapperScanner() {
        return scanner("com.pay.milipay.merchant.platform.mapper", "platformSqlSessionTemplate");
    }

    /**
     * 风控 P 类表（规则/名单/命中/等级/巡检/AML/保全/取证/协查）在平台库。
     */
    @Bean(name = "riskMapperScanner")
    @ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
    public static MapperScannerConfigurer riskMapperScanner() {
        return scanner("com.pay.milipay.risk.mapper", "platformSqlSessionTemplate");
    }

    /**
     * 处置记录是 T 类表（tenant 库），必须单独扫描到 tenant 会话；
     * 与平台库扫描器分开，避免同一 Mapper 因默认数据源写错 schema。
     */
    @Bean(name = "riskTenantMapperScanner")
    @ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
    public static MapperScannerConfigurer riskTenantMapperScanner() {
        return scanner("com.pay.milipay.risk.tenantmapper", "tenantSqlSessionTemplate");
    }

    /** 开放接入 4 表（P 类）在平台库。 */
    @Bean(name = "accessMapperScanner")
    @ConditionalOnProperty(prefix = "pay.access", name = "enabled", havingValue = "true")
    public static MapperScannerConfigurer accessMapperScanner() {
        return scanner("com.pay.milipay.access.mapper", "platformSqlSessionTemplate");
    }

    /** 交易主链表（P 类）在平台库。 */
    @Bean(name = "tradeMapperScanner")
    @ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
    public static MapperScannerConfigurer tradeMapperScanner() {
        return scanner("com.pay.milipay.trade.mapper", "platformSqlSessionTemplate");
    }

    /** 退款/争议表（P 类）在平台库。 */
    @Bean(name = "reverseMapperScanner")
    @ConditionalOnProperty(prefix = "pay.reverse", name = "enabled", havingValue = "true")
    public static MapperScannerConfigurer reverseMapperScanner() {
        return scanner("com.pay.milipay.reverse.mapper", "platformSqlSessionTemplate");
    }

    /** 通知 Outbox（P 类）在平台库。 */
    @Bean(name = "notifyMapperScanner")
    @ConditionalOnProperty(prefix = "pay.notify", name = "enabled", havingValue = "true")
    public static MapperScannerConfigurer notifyMapperScanner() {
        return scanner("com.pay.milipay.notify.mapper", "platformSqlSessionTemplate");
    }

    /** 结算账户/流水/凭证/分录/结算/划付（P 类）在平台库。 */
    @Bean(name = "settleMapperScanner")
    @ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
    public static MapperScannerConfigurer settleMapperScanner() {
        return scanner("com.pay.milipay.settle.mapper", "platformSqlSessionTemplate");
    }

    /** 对账批次/明细/汇总/差异/文件/价税/调账（P 类）在平台库。 */
    @Bean(name = "reconMapperScanner")
    @ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
    public static MapperScannerConfigurer reconMapperScanner() {
        return scanner("com.pay.milipay.recon.mapper", "platformSqlSessionTemplate");
    }

    /** 审批/配置/能力位（P 类）在平台库。 */
    @Bean(name = "governMapperScanner")
    @ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
    public static MapperScannerConfigurer governMapperScanner() {
        return scanner("com.pay.milipay.govern.mapper", "platformSqlSessionTemplate");
    }

    /** SaaS 订阅/用量/账单是 T 类表，走 tenant 会话。 */
    @Bean(name = "governTenantMapperScanner")
    @ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
    public static MapperScannerConfigurer governTenantMapperScanner() {
        return scanner("com.pay.milipay.govern.tenantmapper", "tenantSqlSessionTemplate");
    }

    private static MapperScannerConfigurer scanner(String basePackage, String sqlSessionTemplate) {
        MapperScannerConfigurer configurer = new MapperScannerConfigurer();
        configurer.setBasePackage(basePackage);
        configurer.setSqlSessionTemplateBeanName(sqlSessionTemplate);
        return configurer;
    }
}
