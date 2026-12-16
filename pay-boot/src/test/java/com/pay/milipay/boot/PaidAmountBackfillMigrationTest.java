package com.pay.milipay.boot;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** V-15 配套：V46 只回填历史成功单 paid_amount，不做结构变更。 */
class PaidAmountBackfillMigrationTest {

    private static final String V46 = "V20261206160000__v46_pay_order_paid_amount_backfill.sql";

    @Test
    void v46BackfillsPaidAmountForSettledOrdersOnly() throws IOException {
        String sql = read(V46).toUpperCase();
        assertThat(sql).contains("UPDATE `PAY_ORDER`")
                .contains("SET `PAID_AMOUNT` = `AMOUNT`")
                .contains("`PAID_AMOUNT` IS NULL")
                .contains("'SUCCESS', 'PARTIAL_REFUNDED', 'REFUNDED'")
                .doesNotContain("CREATE TABLE")
                .doesNotContain("ALTER TABLE")
                .doesNotContain("DROP TABLE");
    }

    private static String read(String fileName) throws IOException {
        Path dir = projectRoot().resolve("db/flyway/platform");
        try (var files = Files.list(dir)) {
            Path file = files.filter(p -> p.getFileName().toString().equals(fileName))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("迁移不存在: " + fileName));
            return Files.readString(file);
        }
    }

    private static Path projectRoot() {
        Path current = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        while (current != null && !Files.isDirectory(current.resolve("db/flyway/platform"))) {
            current = current.getParent();
        }
        if (current == null) throw new IllegalStateException("无法定位项目根目录");
        return current;
    }
}
