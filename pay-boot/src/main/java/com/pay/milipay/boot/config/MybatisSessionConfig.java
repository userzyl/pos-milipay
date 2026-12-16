package com.pay.milipay.boot.config;

import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.pay.milipay.isolation.mybatis.TenantLineGuardInterceptor;
import com.pay.milipay.isolation.table.TableRegistry;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

import jakarta.annotation.PostConstruct;

/**
 * 平台库与租户库的 MyBatis 会话工厂（按库分离，避免默认数据源写错 schema）。
 *
 * <p>platform 承载资金/渠道/风控规则等 P 类表；tenant 承载商户经营、处置记录等 T 类表。
 * 装配条件绑定 pay.db.enabled：不连库的 standalone/测试上下文不创建会话工厂。</p>
 */
@Configuration
@ConditionalOnProperty(prefix = "pay.db", name = "enabled", havingValue = "true")
public class MybatisSessionConfig {

    private static final Logger log = LoggerFactory.getLogger(MybatisSessionConfig.class);

    /** 闸四开关：默认强制；缺配置不再静默降级为不校验。 */
    @Value("${pay.isolation.enforce:true}")
    private boolean isolationEnforce;

    /** 表登记覆盖率基线；新增表必须同步 TableRegistry，否则启动失败。 */
    @Value("${pay.isolation.expected-tables:159}")
    private int expectedTables;

    @PostConstruct
    void auditIsolationWiring() {
        int registered = TableRegistry.size();
        log.info("闸四装配: enforce={} registeredTables={} expected={}",
                isolationEnforce, registered, expectedTables);
        if (registered < expectedTables) {
            throw new IllegalStateException(
                    "TableRegistry 覆盖率不足: registered=" + registered
                            + " expected=" + expectedTables + "；未登记表会 fail-closed");
        }
        if (!isolationEnforce) {
            log.warn("闸四未强制生效（pay.isolation.enforce=false）：缺租户谓词的 SQL 不会被拦截");
        }
    }

    @Bean(name = "platformSqlSessionFactory")
    @Primary
    public SqlSessionFactory platformSqlSessionFactory(
            @Qualifier("platformDataSource") DataSource platformDataSource) throws Exception {
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(platformDataSource);
        factory.setPlugins(new TenantLineGuardInterceptor(isolationEnforce));
        // 显式手建工厂不会自动扫描 mapper XML；不设 mapperLocations 会报 Invalid bound statement。
        factory.setMapperLocations(resources(
                "classpath*:mapper/identity/**/*.xml",
                "classpath*:mapper/recon/**/*.xml",
                "classpath*:mapper/govern/LifecycleBusinessMapper.xml",
                "classpath*:mapper/govern/LifecycleScopeMapper.xml",
                "classpath*:mapper/govern/AnnouncementMapper.xml",
                "classpath*:mapper/govern/OpsQueryMapper.xml",
                "classpath*:mapper/notify/**/*.xml",
                "classpath*:mapper/risk/**/*.xml",
                "classpath*:mapper/settle/**/*.xml",
                "classpath*:mapper/channel/**/*.xml",
                "classpath*:mapper/trade/**/*.xml"));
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
        factory.setPlugins(new TenantLineGuardInterceptor(isolationEnforce));
        factory.setMapperLocations(resources(
                "classpath*:mapper/govern/LifecycleScopeTenantMapper.xml",
                "classpath*:mapper/merchant/**/*.xml"));
        return factory.getObject();
    }

    private static Resource[] resources(String... locations) throws java.io.IOException {
        java.util.List<Resource> all = new java.util.ArrayList<>();
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        for (String location : locations) {
            all.addAll(java.util.Arrays.asList(resolver.getResources(location)));
        }
        return all.toArray(Resource[]::new);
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

    /** 租户库事务管理器：商户实体 FOR UPDATE / 原子写必须绑定它，不能落 primary 平台库。 */
    @Bean(name = "tenantTransactionManager")
    public PlatformTransactionManager tenantTransactionManager(
            @Qualifier("tenantDataSource") DataSource tenantDataSource) {
        return new DataSourceTransactionManager(tenantDataSource);
    }
}
