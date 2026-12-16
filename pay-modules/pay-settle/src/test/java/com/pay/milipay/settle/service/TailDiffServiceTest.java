package com.pay.milipay.settle.service;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.settle.repository.EntryRepository;
import com.pay.milipay.settle.repository.model.EntryPO;
import com.pay.milipay.settle.service.impl.TailDiffServiceImpl;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * V105 / §10.5：尾差 5901 挂账 + 日终重分配（次日派生前冲销上一日 5901 凭证，幂等键按业务日期）。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TailDiffServiceTest {

    private static final String TENANT = "T0001";
    private static final String PERIOD = "20261212";

    @Mock private LedgerService ledger;
    @Mock private EntryRepository entryMapper;

    private TailDiffServiceImpl service;
    private final List<EntryPO> entries = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new TailDiffServiceImpl(ledger, entryMapper);
        // 过账后把 5901 腿写入 entry 内存账，使 parkedBalance 与真实落账一致。
        when(ledger.post(any())).thenAnswer(inv -> {
            LedgerService.PostCommand cmd = inv.getArgument(0);
            if (cmd == null) {
                return new LedgerService.PostResult("VC0", 0L);
            }
            for (LedgerService.Leg leg : cmd.legs()) {
                if (!"5901".equals(leg.accountCode())) {
                    continue;
                }
                EntryPO e = new EntryPO();
                e.tenantId = cmd.tenantId();
                e.bizType = cmd.bizType();
                e.refNo = cmd.refNo();
                e.accountCode = leg.accountCode();
                e.debit = leg.resolvedEntrySide() == LedgerService.EntrySide.DEBIT ? leg.amount() : 0L;
                e.credit = leg.resolvedEntrySide() == LedgerService.EntrySide.CREDIT ? leg.amount() : 0L;
                entries.add(e);
            }
            return new LedgerService.PostResult("VC1", cmd.legs().get(0).amount());
        });
        when(entryMapper.selectList(any())).thenReturn(entries);
    }

    private EntryPO tailEntry(long debit, long credit) {
        EntryPO e = new EntryPO();
        e.tenantId = TENANT;
        e.bizType = "TAIL_DIFF";
        e.accountCode = "5901";
        e.debit = debit;
        e.credit = credit;
        entries.add(e);
        return e;
    }

    /** 余额为 0 时不产生任何凭证（幂等/无挂账）。 */
    @Test
    void carryForward_noop_when_balance_zero() {
        tailEntry(0L, 0L);
        assertThat(service.parkedBalance(TENANT)).isZero();
        assertThat(service.carryForward(TENANT, PERIOD)).isNull();
        verify(ledger, never()).post(any());
    }

    /** 挂账：贷 5901 / 借 1001，幂等键 TAIL-PARK:{tenant}:{period}；余额变负。 */
    @Test
    void park_posts_tail_voucher() {
        service.park(TENANT, PERIOD, 400L, "SPLIT_TAIL");

        ArgumentCaptor<LedgerService.PostCommand> captor =
                ArgumentCaptor.forClass(LedgerService.PostCommand.class);
        verify(ledger).post(captor.capture());
        LedgerService.PostCommand cmd = captor.getValue();
        assertThat(cmd.bizType()).isEqualTo("TAIL_DIFF");
        assertThat(cmd.refNo()).isEqualTo("TAIL-PARK:" + TENANT + ":" + PERIOD);
        assertThat(cmd.legs()).hasSize(2);
        assertThat(service.parkedBalance(TENANT)).isEqualTo(-400L);
    }

    /** 日终重分配：冲销上一日贷方挂账（借 5901 / 贷 2001），冲销后余额归零。 */
    @Test
    void carryForward_reverses_previous_tail() {
        tailEntry(0L, 400L);

        LedgerService.PostResult result = service.carryForward(TENANT, PERIOD);

        assertThat(result).isNotNull();
        ArgumentCaptor<LedgerService.PostCommand> captor =
                ArgumentCaptor.forClass(LedgerService.PostCommand.class);
        verify(ledger).post(captor.capture());
        LedgerService.PostCommand cmd = captor.getValue();
        assertThat(cmd.refNo()).isEqualTo("TAIL-REV:" + TENANT + ":" + PERIOD);
        // 5901 借方冲回 + 2001 应付商户结算款贷方（重新分配）。
        assertThat(cmd.legs()).anySatisfy(leg -> {
            assertThat(leg.accountCode()).isEqualTo("5901");
            assertThat(leg.resolvedEntrySide()).isEqualTo(LedgerService.EntrySide.DEBIT);
            assertThat(leg.amount()).isEqualTo(400L);
        });
        assertThat(cmd.legs()).anySatisfy(leg -> {
            assertThat(leg.accountCode()).isEqualTo("2001");
            assertThat(leg.resolvedEntrySide()).isEqualTo(LedgerService.EntrySide.CREDIT);
        });
        assertThat(service.parkedBalance(TENANT)).isZero();

        // 再次执行：余额为 0 → 无新凭证（幂等）。
        service.carryForward(TENANT, PERIOD);
        verify(ledger).post(captor.getValue());
    }

    /** 不平即失败：冲销后 5901 余额仍不为零 → 抛异常，不允许告警后继续。 */
    @Test
    void carryForward_fails_when_not_rebalanced() {
        tailEntry(0L, 400L);
        // 过账不落 5901 腿 → 冲销后余额不变。
        entries.clear();
        tailEntry(0L, 400L);
        when(ledger.post(any())).thenReturn(new LedgerService.PostResult("VC2", 400L));

        assertThatThrownBy(() -> service.carryForward(TENANT, PERIOD))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不平即失败");
    }
}
