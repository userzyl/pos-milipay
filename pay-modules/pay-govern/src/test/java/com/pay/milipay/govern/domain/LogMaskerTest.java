package com.pay.milipay.govern.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** §4.11.1 / §15.6.2：日志脱敏——密钥整体替换、PII 掩码、金额只从快照确定性提取。 */
class LogMaskerTest {

    @Test
    void masks_pii_and_credentials_but_keeps_structure() {
        String raw = "{\"mobile\":\"13812345678\",\"idCard\":\"110101199001011234\","
                + "\"bankCardNo\":\"6222021234567890123\",\"openid\":\"oAbCdEf1234567890\","
                + "\"apiKey\":\"sk_live_secret\",\"amountFen\":1000,\"channel\":\"WXPAY\"}";

        String masked = LogMasker.maskJson(raw);

        assertThat(masked).doesNotContain("13812345678");
        assertThat(masked).doesNotContain("110101199001011234");
        assertThat(masked).doesNotContain("6222021234567890123");
        assertThat(masked).doesNotContain("oAbCdEf1234567890");
        assertThat(masked).doesNotContain("sk_live_secret");
        assertThat(masked).contains("\"channel\":\"WXPAY\"");
        assertThat(masked).contains("\"amountFen\":1000");
    }

    @Test
    void masking_is_idempotent_and_null_safe() {
        assertThat(LogMasker.maskJson(null)).isNull();
        String once = LogMasker.maskJson("{\"phone\":\"13900001111\"}");
        assertThat(LogMasker.maskJson(once)).isEqualTo(once);
    }

    @Test
    void amount_is_read_from_snapshot_or_absent() {
        assertThat(LogMasker.amountFenOf("{\"amountFen\":1234}")).isEqualTo(1234L);
        assertThat(LogMasker.amountFenOf("{\"amount\":1}")).isNull();
        assertThat(LogMasker.amountFenOf(null)).isNull();
    }

    @Test
    void fund_api_classification_is_explicit() {
        assertThat(LogMasker.isFundApi("PAY/JSAPI")).isTrue();
        assertThat(LogMasker.isFundApi("REFUND_QUERY")).isTrue();
        assertThat(LogMasker.isFundApi("SPLIT")).isTrue();
        assertThat(LogMasker.isFundApi("QUERY")).isFalse();
        assertThat(LogMasker.isFundApi(null)).isFalse();
    }
}
