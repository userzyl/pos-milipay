package com.pay.milipay.boot;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * B6c-R2 P2-1：V42 注册 4 个 MCH 权限码，V43 按 V36/V38 模式把 4 码授予
 * tenant=0 的 MCH_ADMIN 模板与既有 tenant&lt;&gt;0 的 ACTIVE MCH_ADMIN 角色。
 * 纯文本校验，无数据库也能拦住"只注册不授权/恢复手工插码"。
 */
class B6cGrantMigrationTest {

    private static final String V42 = "V20261206120000__v42_merchant_b6c_permission_codes.sql";
    private static final String V43 = "V20261206130000__v43_mch_role_template_grants.sql";
    private static final Set<String> EXPECTED = Set.of(
            "mch.trade.export", "mch.settlement.download",
            "mch.export.task.read", "mch.export.task.download");

    @Test
    void v42RegistersFourCodesWithPageAndApiRefs() throws IOException {
        String v42 = read(V42);
        for (String code : EXPECTED) {
            assertThat(v42).as("V42 必须注册 " + code).contains("('" + code + "'");
        }
        assertThat(v42).contains("'P-MC-02'").contains("'P-MC-04'")
                .contains("'/v1/mch/trades/export'")
                .contains("'/v1/mch/settlements/{settleNo}/download'")
                .contains("'/v1/mch/export/{exportNo}'")
                .contains("'/v1/mch/export/{exportNo}/download'");
    }

    @Test
    void v43GrantsTemplateAndActiveTenantMchAdmin() throws IOException {
        String v43 = read(V43);
        // 模板兜底 + 模板授权：tenant=0 & MCH_ADMIN。
        assertThat(v43).contains("ON DUPLICATE KEY UPDATE status='ACTIVE'");
        assertThat(v43).contains("r.tenant_id = '0'").contains("r.role_code = 'MCH_ADMIN'");
        // 既有租户角色授权：与 V38 相同的四谓词。
        assertThat(v43).contains("r.owner_type = 'MCH'")
                .contains("r.tenant_id <> '0'")
                .contains("r.role_code = 'MCH_ADMIN'")
                .contains("r.status = 'ACTIVE'");
        assertThat(v43).contains("'v43'");
    }

    @Test
    void v43GrantsExactlyTheV42CodesTwiceAndWithoutManualValues() throws IOException {
        Set<String> v42Codes = codesIn(read(V42));
        assertThat(v42Codes).containsExactlyInAnyOrderElementsOf(EXPECTED);

        String v43 = read(V43);
        // 授予集合覆盖 V42 全部 4 码；模板与租户两条 SELECT 各出现一次。
        assertThat(codesIn(v43)).containsExactlyInAnyOrderElementsOf(EXPECTED);
        for (String code : EXPECTED) {
            assertThat(count(v43, "'" + code + "'"))
                    .as(code + " 应在模板与租户授权中各出现一次")
                    .isEqualTo(2);
        }
        // 禁止手工 VALUES 插授权：所有 role_permission 插入必须是 INSERT ... SELECT。
        int index = v43.indexOf("role_permission");
        while (index >= 0) {
            int start = v43.lastIndexOf("INSERT", index);
            int end = v43.indexOf(';', index);
            String block = v43.substring(start, end < 0 ? v43.length() : end);
            assertThat(block).as("role_permission 授权必须 SELECT 派生").contains("SELECT");
            assertThat(block).as("role_permission 授权不得使用 VALUES").doesNotContain("VALUES");
            index = v43.indexOf("role_permission", index + 1);
        }
    }

    private static Set<String> codesIn(String sql) {
        Set<String> codes = new TreeSet<>();
        Matcher matcher = Pattern.compile("'(mch\\.[a-z._]+)'").matcher(sql);
        while (matcher.find()) {
            codes.add(matcher.group(1));
        }
        return codes;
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
