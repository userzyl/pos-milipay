package com.pay.milipay.adapters.wxpay;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** P1-9 / W18：敏感字段点路径写回——嵌套组（bank_account_info.*）加密后并入，不落明文。 */
class WxApplymentApiSensitiveFieldsTest {

    private static String encryptor(String plaintext) {
        return "enc(" + plaintext + ")";
    }

    @Test
    void dotPathWritesEncryptedValueIntoNestedGroup() {
        Map<String, Object> body = new LinkedHashMap<>();
        Map<String, Object> bank = new LinkedHashMap<>();
        bank.put("bank_account_type", "BANK_ACCOUNT_TYPE_CORPORATE");
        bank.put("account_bank", "工商银行");
        body.put("business_code", "AP1");
        body.put("bank_account_info", bank);

        WxApplymentApi.applySensitiveFields(body, Map.of(
                "bank_account_info.account_name", "商户1",
                "bank_account_info.account_number", "6222021234567890"),
                WxApplymentApiSensitiveFieldsTest::encryptor);

        Map<?, ?> nested = (Map<?, ?>) body.get("bank_account_info");
        // 敏感字段只以密文出现在嵌套组内
        assertThat(nested.get("account_name")).isEqualTo("enc(商户1)");
        assertThat(nested.get("account_number")).isEqualTo("enc(6222021234567890)");
        assertThat(nested.get("account_bank")).isEqualTo("工商银行");
        assertThat(body.values().stream().filter(v -> v instanceof String)
                .map(String::valueOf).noneMatch(v -> v.contains("商户1"))).isTrue();
    }

    @Test
    void dotPathCreatesMissingNestedGroup() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("business_code", "AP1");

        WxApplymentApi.applySensitiveFields(body, Map.of(
                "bank_account_info.account_name", "商户1"),
                WxApplymentApiSensitiveFieldsTest::encryptor);

        Map<?, ?> nested = (Map<?, ?>) body.get("bank_account_info");
        assertThat(nested.get("account_name")).isEqualTo("enc(商户1)");
    }

    @Test
    void flatKeyKeepsTopLevelBehaviour() {
        Map<String, Object> body = new LinkedHashMap<>();

        WxApplymentApi.applySensitiveFields(body, Map.of("contact_name", "张三"),
                WxApplymentApiSensitiveFieldsTest::encryptor);

        assertThat(body.get("contact_name")).isEqualTo("enc(张三)");
    }

    @Test
    void blankValueIsSkipped() {
        Map<String, Object> body = new LinkedHashMap<>();

        WxApplymentApi.applySensitiveFields(body, Map.of("contact_name", ""),
                WxApplymentApiSensitiveFieldsTest::encryptor);

        assertThat(body).doesNotContainKey("contact_name");
    }
}
