package com.pay.milipay.settle.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.settle.mapper.SettleDerivationMapper;
import com.pay.milipay.settle.repository.SettleOrderRepository;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.service.impl.SettleDerivationServiceImpl;
import com.pay.milipay.settle.service.impl.SettleServiceImpl;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * B-23 §10.3：结算时点接入 {@code SettleServiceImpl}。
 *
 * <p>只验时点编排这一段；{@code settlementReadiness} 的其它前置在 {@code SettleCoreTest} 覆盖。</p>
 */
class SettleTimingIntegrationTest {

    private SettleOrderRepository settleMapper;
    private SettleDerivationMapper derivationMapper;
    private ObjectProvider<com.pay.milipay.contracts.recon.ReconApi> reconProvider;
    private com.pay.milipay.contracts.recon.ReconApi recon;
    private SettleServiceImpl service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        settleMapper = mock(SettleOrderRepository.class);
        derivationMapper = mock(SettleDerivationMapper.class);
        recon = mock(com.pay.milipay.contracts.recon.ReconApi.class);
        reconProvider = mock(ObjectProvider.class);
        when(reconProvider.getIfAvailable()).thenReturn(recon);
        when(recon.settlementReadiness(any(), any(), any()))
                .thenReturn(new com.pay.milipay.contracts.recon.ReconApi.SettlementReadiness(0, 0, true));

        SettleDerivationServiceImpl derivation = new SettleDerivationServiceImpl(derivationMapper);
        when(derivationMapper.sumByBizTypeMch(any(), any(), any(), any())).thenReturn(List.of(
                row("PAY_IN", "1101", 100_000, 0),
                row("PAY_IN", "4001", 0, 600)));

        service = new SettleServiceImpl(settleMapper, mock(LedgerService.class),
                riskProvider(), reconProvider, freezeProvider(), null);
        // derivationService 是 @Autowired(required=false) 字段，单测里手动注入
        try {
            var field = SettleServiceImpl.class
                    .getDeclaredField("derivationService");
            field.setAccessible(true);
            field.set(service, derivation);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void reconIncompleteBlocksSettlement() {
        // 对账未完成（T 为空）→ 即便金额已可派生也拒绝
        when(recon.reconCompletedDate(any(), any(), any())).thenReturn(null);

        assertThatThrownBy(() -> service.deriveAndCalculateByTiming("T1", "202612", "D1",
                "M1", "WX", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("渠道对账未完成");
    }

    @Test
    void reconDelayPushesEffectiveDateOut() {
        // T = 12-05，T+1 = 12-06；今天 12-03 未到，拒绝
        when(recon.reconCompletedDate(any(), any(), any())).thenReturn(LocalDate.of(2026, 12, 5));

        assertThatThrownBy(() -> service.deriveAndCalculateByTiming("T1", "202612", "D1",
                "M1", "WX", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未到生效结算日");
    }

    @Test
    void settlementProceedsOnEffectiveDate() {
        when(recon.reconCompletedDate(any(), any(), any())).thenReturn(LocalDate.of(2026, 12, 5));
        when(settleMapper.selectOne(any())).thenReturn(null);

        SettleOrderPO po = service.deriveAndCalculateByTiming("T1", "202612", "D1",
                "M1", "WX", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 6));

        assertThat(po).isNotNull();
        assertThat(po.gross).isEqualTo(100_000);
    }

    @Test
    void reconApiUnavailableBlocksSettlement() {
        @SuppressWarnings("unchecked")
        ObjectProvider<com.pay.milipay.contracts.recon.ReconApi> empty = mock(ObjectProvider.class);
        when(empty.getIfAvailable()).thenReturn(null);
        SettleServiceImpl noRecon = new SettleServiceImpl(settleMapper, mock(LedgerService.class),
                riskProvider(), empty, freezeProvider(), null);

        assertThatThrownBy(() -> noRecon.deriveAndCalculateByTiming("T1", "202612", "D1",
                "M1", "WX", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("对账服务不可用");
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<com.pay.milipay.contracts.risk.RiskApi> riskProvider() {
        com.pay.milipay.contracts.risk.RiskApi risk = mock(com.pay.milipay.contracts.risk.RiskApi.class);
        when(risk.underLegalHold(any())).thenReturn(false);
        ObjectProvider<com.pay.milipay.contracts.risk.RiskApi> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(risk);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<com.pay.milipay.contracts.settle.AccountFreezeApi> freezeProvider() {
        ObjectProvider<com.pay.milipay.contracts.settle.AccountFreezeApi> provider =
                mock(ObjectProvider.class);
        when(provider.getIfAvailable())
                .thenReturn(mock(com.pay.milipay.contracts.settle.AccountFreezeApi.class));
        return provider;
    }

    private static Map<String, Object> row(String bizType, String accountCode, long debit, long credit) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("bizType", bizType);
        row.put("accountCode", accountCode);
        row.put("debitSum", debit);
        row.put("creditSum", credit);
        return row;
    }
}
