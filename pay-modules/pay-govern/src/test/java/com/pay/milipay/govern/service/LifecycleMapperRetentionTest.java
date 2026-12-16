package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * OPS-03 回归：生命周期销毁只允许删除 outbox，交易/资金/对账主表与流水必须保留。
 * 防止后续有人把 DELETE 语句加回 mapper。
 */
class LifecycleMapperRetentionTest {

    @Test
    void lifecycle_mapper_only_deletes_outbox() throws Exception {
        String xml = Files.readString(Path.of(
                "src/main/resources/mapper/govern/LifecycleBusinessMapper.xml"),
                StandardCharsets.UTF_8);

        assertThat(xml).doesNotContain("DELETE FROM pay_order");
        assertThat(xml).doesNotContain("DELETE FROM refund_order");
        assertThat(xml).doesNotContain("DELETE FROM settle_order");
        assertThat(xml).doesNotContain("DELETE FROM voucher");
        assertThat(xml).doesNotContain("DELETE FROM entry");
        assertThat(xml).doesNotContain("DELETE FROM account_flow");
        assertThat(xml).doesNotContain("DELETE FROM recon_");
        assertThat(xml).doesNotContain("DELETE FROM guarantee_flow");
        assertThat(xml.lines().filter(line -> line.contains("DELETE FROM")).count()).isEqualTo(2);
        assertThat(xml).contains("DELETE FROM outbox_message");
    }
}
