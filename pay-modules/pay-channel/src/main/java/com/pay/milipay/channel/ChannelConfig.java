package com.pay.milipay.channel;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

/**
 * 渠道模块持久层装配。只有 pay.channel.enabled=true（local/staging/prod）时扫描 Mapper，
 * 默认测试上下文保持无数据库依赖。
 */
@Configuration
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
@MapperScan("com.pay.milipay.channel.mapper")
public class ChannelConfig {
}
