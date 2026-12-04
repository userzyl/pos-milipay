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
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 平台库与租户库的 MyBatis 会话工厂（按库分离，避免默认数据源写错 schema）。
 *
 * <p>platform 承载资金/渠道/风控规则等 P 类表；tenant 承载商户经营、处置记录等 T 类表。
 * 装配条件绑定 pay.db.enabled：不连库的 standalone/测试上下文不创建会话工厂。</p>
 */
@Configuration
@ConditionalOnProperty(prefix = "pay.db", name = "enabled", havingValue = "true")
public class MybatisSessionConfig {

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

    /**
     * 平台库事务管理器（主事务）。配额预占等需要 select-for-update + update 的原子段使用它；
     * 租户库写入目前无跨库事务需求，后续需要时再单独声明限定符事务管理器。
     */
    @Bean(name = "platformTransactionManager")
    @Primary
    public PlatformTransactionManager platformTransactionManager(
            @Qualifier("platformDataSource") DataSource platformDataSource) {
        return new DataSourceTransactionManager(platformDataSource);
    }
}
