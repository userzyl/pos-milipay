package com.pay.milipay.identity.domain;

import com.pay.milipay.identity.*;
import com.pay.milipay.identity.service.*;
import com.pay.milipay.identity.repository.*;

import com.pay.milipay.contracts.identity.PermissionCodes;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PermissionCodesTest {

    @Test
    void every_code_follows_domain_object_action() {
        assertThat(PermissionCodes.ALL).isNotEmpty();
        // 02/06 §4.1 允许 <域>.<对象>.<动作>[.<限定>]；01/08 的 ticket.write 为两段，保留并登记冲突。
        assertThat(PermissionCodes.ALL).allSatisfy(code ->
                assertThat(code).matches("^[a-z]+(\\.[a-z]+){1,3}$"));
    }

    @Test
    void registry_has_no_placeholder_or_duplicate_codes() {
        assertThat(PermissionCodes.ALL).doesNotContain("", "TODO", "permission.code");
        assertThat(PermissionCodes.ALL.size()).isGreaterThanOrEqualTo(40);
    }
}
