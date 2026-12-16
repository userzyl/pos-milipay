package com.pay.milipay.adapters;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.adapters.wxpay.ClientIpRules;
import org.junit.jupiter.api.Test;

/** §4.11.2 / 红线 13：H5 的 payer_client_ip 禁回环/内网/出口 IP。 */
class ClientIpRulesTest {

    @Test
    void acceptsPublicIpv4() {
        assertThat(ClientIpRules.isAcceptable("8.8.8.8")).isTrue();
        assertThat(ClientIpRules.isAcceptable("203.119.1.1")).isTrue();
        assertThat(ClientIpRules.reason("8.8.8.8")).isNull();
    }

    @Test
    void rejectsLoopback() {
        assertThat(ClientIpRules.isAcceptable("127.0.0.1")).isFalse();
        assertThat(ClientIpRules.reason("127.0.0.1")).isEqualTo("LOOPBACK");
        assertThat(ClientIpRules.isAcceptable("127.1.2.3")).isFalse();
        assertThat(ClientIpRules.isAcceptable("::1")).isFalse();
    }

    @Test
    void rejectsPrivateRanges() {
        assertThat(ClientIpRules.reason("10.0.0.1")).isEqualTo("PRIVATE");
        assertThat(ClientIpRules.reason("192.168.1.1")).isEqualTo("PRIVATE");
        assertThat(ClientIpRules.reason("172.16.0.1")).isEqualTo("PRIVATE");
        assertThat(ClientIpRules.isInternal("172.20.1.1")).isTrue();
    }

    @Test
    void rejectsUnspecifiedAndLinkLocal() {
        assertThat(ClientIpRules.reason("0.0.0.0")).isEqualTo("UNSPECIFIED");
        assertThat(ClientIpRules.reason("169.254.169.254")).isEqualTo("LINK_LOCAL");
    }

    @Test
    void rejectsNullBlankAndXffChains() {
        assertThat(ClientIpRules.reason(null)).isEqualTo("NULL");
        assertThat(ClientIpRules.reason(" ")).isEqualTo("NULL");
        // 未还原的首跳链直接拒绝：猜测首跳等于放行伪造
        assertThat(ClientIpRules.reason("8.8.8.8, 10.0.0.1")).isEqualTo("MALFORMED");
        assertThat(ClientIpRules.reason("8.8.8.8:1234")).isEqualTo("MALFORMED");
        assertThat(ClientIpRules.reason("not-an-ip")).isEqualTo("MALFORMED");
    }
}
