package com.pay.milipay.access.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PathFamilyTest {

    @Test
    void classifies_registered_families() {
        assertThat(PathFamily.classify("/v1/pay/unified")).isEqualTo(PathFamily.Family.TRADE);
        assertThat(PathFamily.classify("/v1/refund/apply")).isEqualTo(PathFamily.Family.TRADE);
        assertThat(PathFamily.classify("/v1/split/apply")).isEqualTo(PathFamily.Family.TRADE);
        assertThat(PathFamily.classify("/v1/trade/list")).isEqualTo(PathFamily.Family.QUERY);
        assertThat(PathFamily.classify("/v1/pay/query")).isEqualTo(PathFamily.Family.TRADE);
        assertThat(PathFamily.classify("/v1/ext/webhook")).isEqualTo(PathFamily.Family.EXT);
        assertThat(PathFamily.classify("/v1/helper/fee/estimate")).isEqualTo(PathFamily.Family.ASSIST);
        assertThat(PathFamily.classify("/v1/auth/login")).isEqualTo(PathFamily.Family.IDENTITY);
        assertThat(PathFamily.classify("/v1/admin/risk/rule")).isEqualTo(PathFamily.Family.BACKEND);
        assertThat(PathFamily.classify("/v1/mch/apply")).isEqualTo(PathFamily.Family.BACKEND);
    }

    @Test
    void unregistered_prefix_is_not_allowlisted() {
        assertThat(PathFamily.classify("/v1/inner/secret")).isEqualTo(PathFamily.Family.UNREGISTERED);
        assertThat(PathFamily.classify("/v1/pay/unified/extra")).isEqualTo(PathFamily.Family.TRADE);
        assertThat(PathFamily.classify("/v1/foo/bar")).isEqualTo(PathFamily.Family.UNREGISTERED);
        assertThat(PathFamily.classify(null)).isEqualTo(PathFamily.Family.UNREGISTERED);
    }

    @Test
    void only_open_families_require_app_signature() {
        assertThat(PathFamily.requiresAppSignature("/v1/pay/unified")).isTrue();
        assertThat(PathFamily.requiresAppSignature("/v1/helper/fee/estimate")).isTrue();
        assertThat(PathFamily.requiresAppSignature("/v1/auth/login")).isFalse();
        assertThat(PathFamily.requiresAppSignature("/v1/admin/risk/rule")).isFalse();
    }

    @Test
    void get_ping_is_public_but_post_ping_is_signed() {
        assertThat(PathFamily.isPublic("GET", "/v1/helper/ping")).isTrue();
        assertThat(PathFamily.isPublic("POST", "/v1/helper/ping")).isFalse();
        assertThat(PathFamily.isPublic("POST", "/v1/auth/login")).isTrue();
    }

    @Test
    void sandbox_only_helpers_are_identified() {
        assertThat(PathFamily.sandboxOnlyHelper("/v1/helper/sign/verify")).isTrue();
        assertThat(PathFamily.sandboxOnlyHelper("/v1/helper/callback/test")).isTrue();
        assertThat(PathFamily.sandboxOnlyHelper("/v1/helper/fee/estimate")).isFalse();
    }
}
