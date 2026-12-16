package com.pay.milipay.settle.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.settle.repository.AccountBalanceRepository;
import com.pay.milipay.settle.repository.AccountFlowRepository;
import com.pay.milipay.settle.repository.PayoutOrderRepository;
import com.pay.milipay.settle.repository.SettleOrderRepository;
import com.pay.milipay.settle.repository.VoucherRepository;
import com.pay.milipay.settle.service.impl.SettleQueryServiceImpl;
import java.util.List;
import org.junit.jupiter.api.Test;

/** B3B-P3-7：结算列表 tenant 空即拒绝，禁止跨租户全量。 */
class SettleQueryServiceTest {

    private final SettleOrderRepository settleMapper = mock(SettleOrderRepository.class);
    private final SettleQueryService service = new SettleQueryServiceImpl(
            mock(AccountBalanceRepository.class), mock(AccountFlowRepository.class),
            mock(VoucherRepository.class), settleMapper, mock(PayoutOrderRepository.class));

    @Test
    void settlements_reject_blank_tenant() {
        assertThatThrownBy(() -> service.settlements(" "))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));
    }

    @Test
    void settlements_all_is_platform_only_list() {
        when(settleMapper.selectList(any())).thenReturn(List.of());
        assertThat(service.settlementsAll()).isEmpty();
    }
}
