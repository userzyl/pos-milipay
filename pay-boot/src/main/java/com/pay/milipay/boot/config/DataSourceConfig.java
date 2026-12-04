package com.pay.milipay.boot.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * 五库数据源：platform（资金真相，可写）、tenant（租户业务，可写）、
 * summary/archive（只读）、sandbox（隔离）。
 *
 * <p>按域分池；交易池不跑大查询。Flyway 在 P1-08 基线与 P0 清零后接入，当前不执行迁移。</p>
 */
@Configuration
@ConditionalOnProperty(prefix = "pay.db", name = "enabled", havingValue = "true")
public class DataSourceConfig {

    @Bean(name = "platformDataSource", destroyMethod = "close")
    @Primary
    public DataSource platformDataSource(DbProperties properties) {
        return build("platform", properties.getPlatform(), false);
    }

    @Bean(name = "tenantDataSource", destroyMethod = "close")
    public DataSource tenantDataSource(DbProperties properties) {
        return build("tenant", properties.getTenant(), false);
    }

    @Bean(name = "summaryDataSource", destroyMethod = "close")
    public DataSource summaryDataSource(DbProperties properties) {
        return build("summary", properties.getSummary(), true);
    }

    @Bean(name = "archiveDataSource", destroyMethod = "close")
    public DataSource archiveDataSource(DbProperties properties) {
        return build("archive", properties.getArchive(), true);
    }

    @Bean(name = "sandboxDataSource", destroyMethod = "close")
    public DataSource sandboxDataSource(DbProperties properties) {
        return build("sandbox", properties.getSandbox(), false);
    }

    private DataSource build(String name, DbProperties.Endpoint endpoint, boolean defaultReadOnly) {
        if (endpoint.getUrl() == null || endpoint.getUrl().isBlank()) {
            throw new IllegalStateException("missing JDBC url for schema: " + name);
        }
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(endpoint.getUrl());
        config.setUsername(endpoint.getUsername());
        config.setPassword(endpoint.getPassword());
        config.setMaximumPoolSize(endpoint.getMaximumPoolSize());
        config.setReadOnly(defaultReadOnly || endpoint.isReadOnly());
        config.setPoolName(name + "-pool");
        config.setConnectionTimeout(3_000L);
        config.setValidationTimeout(2_000L);
        return new HikariDataSource(config);
    }
}
