package com.pay.milipay.govern.repository;

import com.pay.milipay.govern.*;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.govern.repository.*;
import com.pay.milipay.govern.repository.model.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * N6-P1-3：真实 MySQL + 真实 TransactionTemplate 的回滚验证。
 *
 * <p>用与生命周期销毁相同的“删除 → 写证明”顺序：证明写入失败时删除必须回滚。
 * 未设置 PAY_IT_MYSQL_URL 时跳过（CI 无 DB 环境不误报）。</p>
 */
class DataLifecycleTransactionRealDbTest {

    private JdbcTemplate jdbc;
    private TransactionTemplate transaction;

    @BeforeEach
    void setUp() {
        String url = System.getenv("PAY_IT_MYSQL_URL");
        Assumptions.assumeTrue(url != null && !url.isBlank(),
                "PAY_IT_MYSQL_URL not set; skip real MySQL transaction test");
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setUrl(url);
        ds.setUsername(env("PAY_IT_MYSQL_USER", "root"));
        ds.setPassword(env("PAY_IT_MYSQL_PASSWORD", ""));
        jdbc = new JdbcTemplate(ds);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(ds));
        jdbc.execute("DROP TABLE IF EXISTS lifecycle_it_proof");
        jdbc.execute("DROP TABLE IF EXISTS lifecycle_it_row");
        jdbc.execute("CREATE TABLE lifecycle_it_row (id INT PRIMARY KEY, tenant_id VARCHAR(32))");
        jdbc.execute("CREATE TABLE lifecycle_it_proof (id INT PRIMARY KEY)");
        jdbc.update("INSERT INTO lifecycle_it_row VALUES (1,'T1'),(2,'T1')");
    }

    @Test
    void proof_failure_rolls_back_deletions() {
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            jdbc.update("DELETE FROM lifecycle_it_row WHERE tenant_id='T1'");
            jdbc.update("INSERT INTO lifecycle_it_proof VALUES (1)");
            throw new IllegalStateException("simulated proof failure");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(count("lifecycle_it_row")).isEqualTo(2);
        assertThat(count("lifecycle_it_proof")).isZero();
    }

    @Test
    void commit_deletes_rows_and_keeps_proof() {
        transaction.executeWithoutResult(status -> {
            jdbc.update("DELETE FROM lifecycle_it_row WHERE tenant_id='T1'");
            jdbc.update("INSERT INTO lifecycle_it_proof VALUES (1)");
        });

        assertThat(count("lifecycle_it_row")).isZero();
        assertThat(count("lifecycle_it_proof")).isEqualTo(1);
    }

    private int count(String table) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        return n == null ? 0 : n;
    }

    private static String env(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }
}
