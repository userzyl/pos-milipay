package com.pay.milipay.adapters.wxpay.v2;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** S13 / V204：V2 XML、MD5/HMAC-SHA256 签名、应答验签与 XXE 防护。 */
class WxV2ClientTest {

    private static final String KEY = "0123456789abcdef0123456789abcdef";

    @Test
    void md5SignMatchesIndependentComputation() throws Exception {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("b", "2");
        params.put("a", "1");
        params.put("empty", "");

        String actual = WxV2Client.sign(params, KEY, "MD5");

        MessageDigest md5 = MessageDigest.getInstance("MD5");
        byte[] digest = md5.digest(("a=1&b=2&key=" + KEY).getBytes(StandardCharsets.UTF_8));
        StringBuilder expected = new StringBuilder();
        for (byte value : digest) {
            expected.append(String.format("%02X", value));
        }
        assertThat(actual).isEqualTo(expected.toString());
    }

    @Test
    void hmacSha256SignMatchesIndependentComputation() throws Exception {
        Map<String, String> params = Map.of("a", "1");

        String actual = WxV2Client.sign(params, KEY, "HMAC-SHA256");

        javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(KEY.getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"));
        byte[] digest = mac.doFinal(("a=1&key=" + KEY).getBytes(StandardCharsets.UTF_8));
        StringBuilder expected = new StringBuilder();
        for (byte value : digest) {
            expected.append(String.format("%02X", value));
        }
        assertThat(actual).isEqualTo(expected.toString());
    }

    @Test
    void xmlRoundTripEscapesSpecialCharacters() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("body", "门店-分店-x&y<z>");
        values.put("out_trade_no", "PAY1");

        Map<String, String> parsed = WxV2Client.parseXml(WxV2Client.toXml(values));

        assertThat(parsed).containsEntry("body", "门店-分店-x&y<z>")
                .containsEntry("out_trade_no", "PAY1");
    }

    @Test
    void xxeDeclarationIsRejected() {
        String xxe = "<?xml version=\"1.0\"?><!DOCTYPE foo ["
                + "<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]><xml><a>&xxe;</a></xml>";

        assertThat(WxV2Client.parseXml(xxe)).isEmpty();
    }

    @Test
    void verifyAcceptsExtraFieldsAndRejectsTampering() {
        WxV2Client client = new WxV2Client(new WxV2Client.Config("http://127.0.0.1", KEY,
                null, "key", "cert"));
        Map<String, String> response = new LinkedHashMap<>();
        response.put("return_code", "SUCCESS");
        response.put("new_field_added_by_channel", "x");
        Map<String, String> signed = client.signedParams(response);

        assertThat(client.verify(signed)).isTrue();

        signed.put("return_code", "FAIL");
        assertThat(client.verify(signed)).isFalse();
    }
}
