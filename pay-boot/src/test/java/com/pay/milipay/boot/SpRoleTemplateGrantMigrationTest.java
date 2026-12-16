package com.pay.milipay.boot;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** GV-31 遗留：V45 补 SP_ADMIN 模板与存量 ACTIVE 服务商管理员授权（无手工 VALUES）。 */
class SpRoleTemplateGrantMigrationTest {

    private static final String V45 = "V20261206150000__v45_sp_role_template_grants.sql";

    @Test
    void v45CreatesTemplateAndGrantsBySelectOnly() throws IOException {
        String sql = read(V45);
        assertThat(sql).contains("('SP_ADMIN'")
                .contains("r.tenant_id = '0'")
                .contains("r.role_code = 'SP_ADMIN'")
                .contains("r.owner_type = 'SP'")
                .contains("r.tenant_id <> '0'")
                .contains("r.status = 'ACTIVE'")
                .contains("p.perm_code LIKE 'sp.%'")
                .contains("ON DUPLICATE KEY UPDATE status='ACTIVE'");

        int index = sql.indexOf("role_permission");
        while (index >= 0) {
            int start = sql.lastIndexOf("INSERT", index);
            int end = sql.indexOf(';', index);
            String block = sql.substring(start, end < 0 ? sql.length() : end);
            assertThat(block).contains("SELECT");
            assertThat(block).doesNotContain("VALUES");
            index = sql.indexOf("role_permission", index + 1);
        }
        assertThat(sql.toUpperCase()).doesNotContain("CREATE TABLE")
                .doesNotContain("ALTER TABLE").doesNotContain("DROP TABLE");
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
