package com.pay.milipay.boot.config;

import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * 租户库（tenant）独立 MyBatis 会话工厂。
 *
 * <p>platform 是资金/渠道主库，tenant 是商户经营库；商户 Mapper 必须走 tenant 数据源，
 * 不能因为默认 @Primary 数据源而误查 platform（否则报 applyment 表不存在/写错库）。
 * 该工厂只在 pay.merchant.enabled=true 时装配。</p>
 */
@Configuration
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class TenantMybatisConfig {

    @Bean(name = "platformSqlSessionFactory")
    @Primary
    public SqlSessionFactory platformSqlSessionFactory(
            @Qualifier("platformDataSource") DataSource platformDataSource) throws Exception {
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(platformDataSource);
        return factory.getObject();
    }

    @Bean(name = "platformSqlSessionTemplate")
    @Primary
    public SqlSessionTemplate platformSqlSessionTemplate(
            @Qualifier("platformSqlSessionFactory") SqlSessionFactory platformSqlSessionFactory) {
        return new SqlSessionTemplate(platformSqlSessionFactory);
    }

    @Bean(name = "tenantSqlSessionFactory")
    public SqlSessionFactory tenantSqlSessionFactory(
            @Qualifier("tenantDataSource") DataSource tenantDataSource) throws Exception {
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(tenantDataSource);
        return factory.getObject();
    }

    @Bean(name = "tenantSqlSessionTemplate")
    public SqlSessionTemplate tenantSqlSessionTemplate(
            @Qualifier("tenantSqlSessionFactory") SqlSessionFactory tenantSqlSessionFactory) {
        return new SqlSessionTemplate(tenantSqlSessionFactory);
    }
}
