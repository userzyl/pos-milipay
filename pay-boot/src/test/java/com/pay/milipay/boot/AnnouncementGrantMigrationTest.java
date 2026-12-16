package com.pay.milipay.boot;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * GV-31：V44 注册公告 7 码（管理端 5 + 端侧 2），并按 V26/V36/V38/V43 既有模式授权：
 * gov.* 与 sp.* 授 tenant=0 ADMIN，mch.announcement.read 授 MCH_ADMIN 模板及既有 ACTIVE 租户管理员。
 * 纯文本校验，无数据库也能拦住"只注册不授权/恢复手工插码/顺手改表"。
 */
class AnnouncementGrantMigrationTest {

    private static final String V44 = "V20261206140000__v44_announcement_gv31_permission_codes.sql";
    private static final Map<String, Integer> EXPECTED = Map.of(
            "gov.announcement.page", 2,
            "gov.announcement.detail", 2,
            "gov.announcement.write", 2,
            "gov.announcement.publish", 2,
            "gov.announcement.offline", 2,
            "mch.announcement.read", 3,
            "sp.announcement.read", 2);

    @Test
    void v44RegistersSevenCodesWithPageAndApiRefs() throws IOException {
        String v44 = read(V44);
        verify(v44);
    }

    @Test
    void v44GrantsTemplatesAndActiveMerchantAdminsWithoutManualValues() throws IOException {
        String v44 = read(V44);
        assertThat(v44).contains("r.tenant_id = '0'")
                .contains("r.role_code = 'MCH_ADMIN'")
                .contains("r.role_code = 'ADMIN'");
        assertThat(v44).contains("r.owner_type = 'MCH'")
                .contains("r.tenant_id <> '0'")
                .contains("r.status = 'ACTIVE'");
        assertThat(v44).contains("ON DUPLICATE KEY UPDATE status='ACTIVE'");

        int index = v44.indexOf("role_permission");
        while (index >= 0) {
            int start = v44.lastIndexOf("INSERT", index);
            int end = v44.indexOf(';', index);
            String block = v44.substring(start, end < 0 ? v44.length() : end);
            assertThat(block).as("role_permission 授权必须 SELECT 派生").contains("SELECT");
            assertThat(block).as("role_permission 授权不得使用 VALUES").doesNotContain("VALUES");
            index = v44.indexOf("role_permission", index + 1);
        }
    }

    @Test
    void v44DoesNotChangeAnnouncementTableStructure() throws IOException {
        String v44 = read(V44);
        // T-116 表在 V6 已建，公告收口只登记权限码与授权，不得顺手改表。
        assertThat(v44.toUpperCase()).doesNotContain("CREATE TABLE")
                .doesNotContain("ALTER TABLE").doesNotContain("DROP TABLE");
    }

    private static void verify(String v44) {
        for (Map.Entry<String, Integer> entry : EXPECTED.entrySet()) {
            assertThat(v44).as("V44 必须注册 " + entry.getKey())
                    .contains("('" + entry.getKey() + "'");
            assertThat(count(v44, "'" + entry.getKey() + "'"))
                    .as(entry.getKey() + " 出现次数（注册 + 授权）")
                    .isEqualTo(entry.getValue());
        }
        assertThat(v44).contains("'P-OP-11'").contains("'P-MC-11'").contains("'P-SP-09'")
                .contains("'/v1/admin/govern/announcements'")
                .contains("'/v1/admin/govern/announcements/detail'")
                .contains("'/v1/admin/govern/announcements/publish'")
                .contains("'/v1/admin/govern/announcements/offline'")
                .contains("'/v1/mch/announcements'")
                .contains("'/v1/partner/announcements'");

        Set<String> codes = new TreeSet<>();
        Matcher matcher = Pattern.compile("'((?:gov|mch|sp)\\.[a-z._]+)'").matcher(v44);
        while (matcher.find()) {
            codes.add(matcher.group(1));
        }
        assertThat(codes).containsExactlyInAnyOrderElementsOf(EXPECTED.keySet());
    }

    private static int count(String text, String needle) {
        int count = 0;
        int index = text.indexOf(needle);
        while (index >= 0) {
            count++;
            index = text.indexOf(needle, index + 1);
        }
        return count;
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
        if (current == null) {
            throw new IllegalStateException("无法定位项目根目录（db/flyway/platform）");
        }
        return current;
    }
}
