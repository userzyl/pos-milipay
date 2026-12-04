package com.pay.milipay.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.util.List;
import org.junit.jupiter.api.Test;

class ResultTest {

    @Test
    void success_envelope_is_fixed() {
        Result<String> result = Result.ok("data", "req_1", "tr_1");
        assertThat(result.code()).isEqualTo("0");
        assertThat(result.message()).isEqualTo("OK");
        assertThat(result.requestId()).isEqualTo("req_1");
        assertThat(result.traceId()).isEqualTo("tr_1");
        assertThat(result.success()).isTrue();
    }

    @Test
    void page_result_copies_list_and_rejects_bad_size() {
        PageResult<String> page = new PageResult<>(List.of("a"), 1, false);
        assertThat(page.list()).containsExactly("a");
        assertThatThrownBy(() -> PageResult.validatePageSize(0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PageResult.validatePageSize(101))
                .isInstanceOf(IllegalArgumentException.class);
        PageResult.validatePageSize(1);
        PageResult.validatePageSize(100);
    }

    @Test
    void business_exception_carries_registered_code() {
        BizException exception = new BizException(CommonErrorCode.AMOUNT_INVALID);
        assertThat(exception.errorCode().code()).isEqualTo("10100002");
        assertThat(exception.errorCode().httpStatus()).isEqualTo(400);
        assertThat(exception.getStackTrace()).isEmpty();
    }
}
