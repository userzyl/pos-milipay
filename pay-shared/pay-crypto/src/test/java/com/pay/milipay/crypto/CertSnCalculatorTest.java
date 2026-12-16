package com.pay.milipay.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * F16：支付宝证书 SN 计算（A06）。
 *
 * <p>期望值由 .NET 独立按 {@code MD5(RFC2253 签发者名 + 十进制序列号)} 计算后固化，
 * 用于防止实现漂移（N8 要求与 SDK 一致）。</p>
 */
class CertSnCalculatorTest {

    private static String certPem() throws Exception {
        try (InputStream in = CertSnCalculatorTest.class
                .getResourceAsStream("/alipay-test-cert.pem")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void certSnMatchesReferenceValue() throws Exception {
        // CN=Test Alipay Cert,O=Milipay + 序列号 15149787187853788947
        assertThat(CertSnCalculator.certSn(certPem()))
                .isEqualTo("f28dfe3c1b87539a83a032c72298b498");
    }

    @Test
    void rootCertSnOfSingleRsaCertEqualsCertSn() throws Exception {
        assertThat(CertSnCalculator.rootCertSn(certPem()))
                .isEqualTo("f28dfe3c1b87539a83a032c72298b498");
    }

    @Test
    void blankOrBrokenCertIsRejected() {
        assertThatThrownBy(() -> CertSnCalculator.certSn(""))
                .isInstanceOf(CryptoException.class);
        assertThatThrownBy(() -> CertSnCalculator.certSn("not-a-cert"))
                .isInstanceOf(CryptoException.class);
    }
}
