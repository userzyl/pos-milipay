package com.pay.milipay.merchant.domain.policy;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import org.junit.jupiter.api.Test;

/** F10：禁入类目/未启用类目拒绝进件与建户。 */
class CategoryPolicyTest {

    @Test
    void forbiddenCategoryIsRejected() {
        assertThatThrownBy(() -> CategoryPolicy.assertUsable(
                new CategoryPolicy.Category("C1", true, "ACTIVE"), "C1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("禁入类目");
    }

    @Test
    void disabledCategoryIsRejected() {
        assertThatThrownBy(() -> CategoryPolicy.assertUsable(
                new CategoryPolicy.Category("C1", false, "DISABLED"), "C1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未启用");
    }

    @Test
    void missingCategoryIsRejected() {
        assertThatThrownBy(() -> CategoryPolicy.assertUsable(null, "C1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不存在");
    }

    @Test
    void activeAllowedCategoryPasses() {
        assertThatCode(() -> CategoryPolicy.assertUsable(
                new CategoryPolicy.Category("C1", false, "ACTIVE"), "C1"))
                .doesNotThrowAnyException();
    }
}
