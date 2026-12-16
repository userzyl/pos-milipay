package com.pay.milipay.boot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * 真实 MySQL schema/约束集成测试（B8：数据库类改动的最低真实依赖验证）。
 *
 * <p>仅在设置 {@code MILIPAY_VERIFY_DB_URL} 时运行；未设置自动跳过，不破坏无 DB 的 CI。
 * 默认用 Docker 验证库：{@code jdbc:mysql://127.0.0.1:3307/mili_pay_verify}。</p>
 */
class DbSchemaIntegrationTest {

    private static final String ENV = "MILIPAY_VERIFY_DB_URL";

    private Connection connect() throws Exception {
        String url = System.getenv(ENV);
        Assumptions.assumeTrue(url != null && !url.isBlank(),
                "skip: " + ENV + " not set");
        return DriverManager.getConnection(url, "root", "");
    }

    @Test
    void newTablesAndColumnsExist() throws Exception {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            assertThat(exists(statement, "channel_merchant_mapping")).isTrue();
            assertThat(exists(statement, "channel_auth_request")).isTrue();
            assertThat(exists(statement, "payout_receipt")).isTrue();
            assertThat(columnExists(statement, "pay_order", "attempt_no")).isTrue();
            assertThat(columnExists(statement, "payout_order", "failure_type")).isTrue();
        }
    }

    @Test
    void merchantMappingUniqueKeysRejectDuplicates() throws Exception {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("DELETE FROM channel_merchant_mapping WHERE mch_no LIKE 'IT-%'");
            statement.executeUpdate("INSERT INTO channel_merchant_mapping "
                    + "(tenant_id,mch_no,sp_no,channel_code,source_no,channel_merchant_id_cipher,"
                    + "channel_merchant_id_hash,report_status,effective_from,status) VALUES "
                    + "('IT-M1','IT-M1','SP1','WXPAY','S1','enc1','hash-it-1','ACTIVE',NOW(3),'ACTIVE')");
            // uk_2(channel_code, hash) 冲突
            assertThatThrownBy(() -> statement.executeUpdate(
                    "INSERT INTO channel_merchant_mapping "
                            + "(tenant_id,mch_no,sp_no,channel_code,source_no,channel_merchant_id_cipher,"
                            + "channel_merchant_id_hash,report_status,effective_from,status) VALUES "
                            + "('IT-M2','IT-M2','SP1','WXPAY','S1','enc2','hash-it-1','ACTIVE',NOW(3),'ACTIVE')"))
                    .hasMessageContaining("Duplicate");
            // uk_1(tenant,channel,source,status) 冲突
            assertThatThrownBy(() -> statement.executeUpdate(
                    "INSERT INTO channel_merchant_mapping "
                            + "(tenant_id,mch_no,sp_no,channel_code,source_no,channel_merchant_id_cipher,"
                            + "channel_merchant_id_hash,report_status,effective_from,status) VALUES "
                            + "('IT-M1','IT-M1','SP1','WXPAY','S1','enc3','hash-it-2','ACTIVE',NOW(3),'ACTIVE')"))
                    .hasMessageContaining("Duplicate");
            statement.executeUpdate("DELETE FROM channel_merchant_mapping WHERE mch_no LIKE 'IT-%'");
        }
    }

    private static boolean exists(Statement statement, String table) throws Exception {
        try (ResultSet rs = statement.executeQuery(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()"
                        + " AND table_name = '" + table + "'")) {
            return rs.next() && rs.getInt(1) > 0;
        }
    }

    private static boolean columnExists(Statement statement, String table, String column)
            throws Exception {
        try (ResultSet rs = statement.executeQuery(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE()"
                        + " AND table_name = '" + table + "' AND column_name = '" + column + "'")) {
            return rs.next() && rs.getInt(1) > 0;
        }
    }
}
