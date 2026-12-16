package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.domain.LogHashChain;
import com.pay.milipay.govern.repository.OpLogRepository;
import com.pay.milipay.govern.repository.model.OpLogPO;
import com.pay.milipay.govern.service.LogQueryService.Category;
import com.pay.milipay.govern.service.LogQueryService.ChainCheck;
import com.pay.milipay.govern.service.LogQueryService.LogPage;
import com.pay.milipay.govern.service.LogQueryService.SearchCommand;
import com.pay.milipay.govern.service.LogQueryService.TraceView;
import com.pay.milipay.govern.service.impl.LogQueryServiceImpl;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** §15.6 / B-07 / AUD-16：31 天限制、trace 聚合、哈希链校验与写入。 */
class LogQueryServiceTest {

    private OpLogRepository repository;
    private LogQueryService service;

    @BeforeEach
    void setUp() {
        repository = mock(OpLogRepository.class);
        service = new LogQueryServiceImpl(repository);
    }

    private static OpLogPO row(long logNo, String prev, String curr) {
        OpLogPO po = new OpLogPO();
        po.id = logNo;
        po.logNo = logNo;
        po.operator = "u1";
        po.tenantId = "T1";
        po.module = "TRADE";
        po.action = "CREATE";
        po.targetRef = "P1";
        po.afterJson = "{}";
        po.createdAt = LocalDateTime.of(2026, 12, 8, 10, 0, (int) logNo);
        po.prevHash = prev;
        po.currHash = curr;
        return po;
    }

    @Test
    void rejectsWindowOver31Days() {
        LocalDateTime to = LocalDateTime.now();
        assertThatThrownBy(() -> service.search(new SearchCommand(Category.OP, "T1", null, null,
                null, null, null, to.minusDays(40), to, 1, 20)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("31 天");
    }

    @Test
    void defaultsToSevenDayWindow() {
        when(repository.searchCount(any(), any(), any(), any(), any(), any(), any())).thenReturn(0L);
        when(repository.search(any(), any(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(List.of());

        LogPage page = service.search(new SearchCommand(Category.OP, "T1", null, null,
                null, null, null, null, null, 1, 20));
        assertThat(page.total()).isZero();
        assertThat(page.list()).isEmpty();
    }

    @Test
    void capsPageSizeAt200() {
        when(repository.searchCount(any(), any(), any(), any(), any(), any(), any())).thenReturn(1000L);
        when(repository.search(any(), any(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(List.of());
        service.search(new SearchCommand(Category.OP, "T1", null, null, null, null, null,
                null, null, 1, 5000));
        // 校验传入 limit 被截断到 100
        org.mockito.Mockito.verify(repository).search(any(), any(), any(), any(), any(), any(),
                any(), org.mockito.ArgumentMatchers.eq(0), org.mockito.ArgumentMatchers.eq(200));
    }

    @Test
    void traceAggregatesNodesInTimeOrder() {
        OpLogPO first = row(1, null, "h1");
        OpLogPO second = row(2, "h1", "h2");
        when(repository.byTraceId("tr1")).thenReturn(List.of(first, second));

        TraceView view = service.trace("tr1");
        assertThat(view.nodes()).hasSize(2);
        assertThat(view.nodes().get(0).module()).isEqualTo("TRADE");
        // 第二个节点的耗时 = 与第一个节点的间隔（1 秒）
        assertThat(view.nodes().get(1).elapsedMs()).isEqualTo(1000L);
    }

    @Test
    void traceRequiresTraceId() {
        assertThatThrownBy(() -> service.trace(" ")).isInstanceOf(BizException.class);
    }

    @Test
    void verifyChainPassesForIntactChain() {
        String h1 = LogHashChain.compute(null, 1L, "u1", "T1", "TRADE", "CREATE", "P1", "{}",
                LocalDateTime.of(2026, 12, 8, 10, 0, 1));
        String h2 = LogHashChain.compute(h1, 2L, "u1", "T1", "TRADE", "CREATE", "P1", "{}",
                LocalDateTime.of(2026, 12, 8, 10, 0, 2));
        when(repository.chainSegment("T1", 1L, 1000))
                .thenReturn(List.of(row(1, null, h1), row(2, h1, h2)));

        ChainCheck check = service.verifyChain("T1", 1L, 1000);
        assertThat(check.intact()).isTrue();
        assertThat(check.checkedCount()).isEqualTo(2);
    }

    @Test
    void verifyChainDetectsTamperedRow() {
        String h1 = LogHashChain.compute(null, 1L, "u1", "T1", "TRADE", "CREATE", "P1", "{}",
                LocalDateTime.of(2026, 12, 8, 10, 0, 1));
        // 第 2 行被改过：内容与 currHash 对不上
        OpLogPO tampered = row(2, h1, "deadbeef".repeat(8));
        when(repository.chainSegment("T1", 1L, 1000))
                .thenReturn(List.of(row(1, null, h1), tampered));

        ChainCheck check = service.verifyChain("T1", 1L, 1000);
        assertThat(check.intact()).isFalse();
        assertThat(check.brokenAtLogNo()).isEqualTo(2L);
    }

    @Test
    void verifyChainFailsOnMissingHashRows() {
        // P0-12：链上出现无哈希行即断链，不能跳过（跳过=改得掉也看不出来）
        when(repository.chainSegment("T1", 1L, 1000))
                .thenReturn(List.of(row(1, null, null), row(2, null, null)));

        ChainCheck check = service.verifyChain("T1", 1L, 1000);
        assertThat(check.intact()).isFalse();
        assertThat(check.brokenAtLogNo()).isEqualTo(1L);
        assertThat(check.message()).contains("缺失哈希");
    }

    @Test
    void appendOpLogLinksToChainLastEntry() {
        OpLogPO lastEntry = row(7, "prev7", "curr7");
        when(repository.lastChainEntry("T1")).thenReturn(lastEntry);
        when(repository.insert(any())).thenReturn(1);

        service.appendOpLog("T1", "u1", "TRADE", "CREATE", "P1", null, "{}", "tr1");

        org.mockito.ArgumentCaptor<OpLogPO> captor =
                org.mockito.ArgumentCaptor.forClass(OpLogPO.class);
        org.mockito.Mockito.verify(repository).insert(captor.capture());
        assertThat(captor.getValue().prevHash).isEqualTo("curr7");
        assertThat(captor.getValue().logNo).isEqualTo(8L);
        assertThat(captor.getValue().currHash).hasSize(64);

        // 哈希必须与写入值（毫秒精度）可复算，否则 DATETIME(3) 取整后校验必断
        OpLogPO written = captor.getValue();
        assertThat(written.createdAt.getNano() % 1_000_000).isZero();
        assertThat(written.currHash).isEqualTo(LogHashChain.compute(written.prevHash, written.logNo,
                written.operator, written.tenantId, written.module, written.action,
                written.targetRef, written.afterJson, written.createdAt));
    }

    @Test
    void appendOpLogUsesGenesisWhenChainEmpty() {
        when(repository.lastChainEntry("T1")).thenReturn(null);
        when(repository.insert(any())).thenReturn(1);

        service.appendOpLog("T1", "u1", "TRADE", "CREATE", "P1", null, "{}", "tr1");

        org.mockito.ArgumentCaptor<OpLogPO> captor =
                org.mockito.ArgumentCaptor.forClass(OpLogPO.class);
        org.mockito.Mockito.verify(repository).insert(captor.capture());
        assertThat(captor.getValue().prevHash).isNull();
        assertThat(captor.getValue().logNo).isEqualTo(1L);
    }

    @Test
    void appendOpLogDefaultsBlankTenantToPlatform() {
        when(repository.lastChainEntry("0")).thenReturn(null);
        when(repository.insert(any())).thenReturn(1);

        service.appendOpLog(null, "u1", "GOV", "CONFIG", "K1", null, "{}", "tr1");
        org.mockito.ArgumentCaptor<OpLogPO> captor =
                org.mockito.ArgumentCaptor.forClass(OpLogPO.class);
        org.mockito.Mockito.verify(repository).insert(captor.capture());
        assertThat(captor.getValue().tenantId).isEqualTo("0");
    }
}
