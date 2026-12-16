package com.pay.milipay.recon.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.recon.repository.ReconBatchRepository;
import com.pay.milipay.recon.repository.ReconReadinessRepository;
import com.pay.milipay.recon.repository.model.ReconBatchPO;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * §11.1（第 2823 行）B-23 对账单回执 25 小时告警。
 *
 * <p>文档原文："24h 是完成目标，25h 是告警阈值，<b>不得写成 24h 告警</b>。"
 * 所以核心断言是：超过 24h 但未到 25h 时<b>不</b>告警，超过 25h 才告警。</p>
 *
 * <p>计日推算（口径见 {@code ReceiptOverdueAlertService}）：出账时刻 = 结算日次日 00:00，
 * 告警线 = 出账 + 25h = <b>结算日 + 2 天 01:00</b>。</p>
 */
class ReceiptOverdueAlertServiceTest {

    private ReconBatchRepository batchRepository;
    private ReconReadinessRepository readinessRepository;
    private AlertApi alertApi;
    private ReceiptOverdueAlertService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        batchRepository = mock(ReconBatchRepository.class);
        readinessRepository = mock(ReconReadinessRepository.class);
        alertApi = mock(AlertApi.class);
        ObjectProvider<AlertApi> alertProvider = mock(ObjectProvider.class);
        when(alertProvider.getIfAvailable()).thenReturn(alertApi);
        when(readinessRepository.findOnlineChannels()).thenReturn(List.of("WX"));
        when(alertApi.existsOpen(anyString(), anyString())).thenReturn(false);
        when(alertApi.raise(anyString(), anyString(), anyString()))
                .thenAnswer(inv -> new AlertApi.Alert("AL1", inv.getArgument(0),
                        inv.getArgument(1), inv.getArgument(2)));
        when(batchRepository.selectList(any())).thenReturn(List.of());
        service = new ReceiptOverdueAlertService(batchRepository, readinessRepository,
                alertProvider);
    }

    private static ReconBatchPO finished(String channel, LocalDate settleDate) {
        ReconBatchPO batch = new ReconBatchPO();
        batch.channelCode = channel;
        batch.settleDate = settleDate;
        batch.finishedAt = settleDate.atTime(23, 0);
        return batch;
    }

    @Test
    void billIssuedNextDayMidnight() {
        // 计日起点必须显式：出账时刻 = 结算日次日 00:00
        assertThat(ReceiptOverdueAlertService.billIssuedAt(LocalDate.of(2026, 12, 1)))
                .isEqualTo(LocalDateTime.of(2026, 12, 2, 0, 0));
    }

    @Test
    void alertDeadlineIs25HoursNot24() {
        // 第 2823 行：25h 才是告警线 → 12-01 结算的告警线是 12-03 01:00
        assertThat(ReceiptOverdueAlertService.alertDeadline(LocalDate.of(2026, 12, 1)))
                .isEqualTo(LocalDateTime.of(2026, 12, 3, 1, 0));
        assertThat(ReceiptOverdueAlertService.ALERT_THRESHOLD_HOURS).isEqualTo(25);
        assertThat(ReceiptOverdueAlertService.FIRST_ROUND_HOURS).isEqualTo(24);
    }

    @Test
    void noAlertAfter24HoursButBefore25Hours() {
        // 12-05 结算 → 出账 12-06 00:00，24h 点 = 12-07 00:00，25h 点 = 12-07 01:00。
        // 现在 12-07 00:30：已过 24h 但未到 25h → 不得告警（"不得写成 24h 告警"的断言点）
        // 回溯窗口取 2 天，把 12-04（早已过线）排除在外，只观察 12-05 这一笔
        List<AlertApi.Alert> raised = service.scan(
                LocalDateTime.of(2026, 12, 7, 0, 30), 2);

        assertThat(raised).isEmpty();
        verify(alertApi, never()).raise(anyString(), anyString(), anyString());
    }

    @Test
    void alertsAfter25Hours() {
        // 12-07 02:00 已过线 → 回溯 3 天里的 12-04、12-05 都应告警（12-06 的线在 12-08 01:00）
        List<AlertApi.Alert> raised = service.scan(
                LocalDateTime.of(2026, 12, 7, 2, 0), 3);

        assertThat(raised).isNotEmpty();
        assertThat(raised).extracting(AlertApi.Alert::ruleCode)
                .containsOnly(ReceiptOverdueAlertService.RULE_CODE);
        assertThat(raised).extracting(AlertApi.Alert::level)
                .containsOnly(AlertApi.LEVEL_P1);
        assertThat(raised).extracting(AlertApi.Alert::objectRef)
                .containsExactlyInAnyOrder("WX@2026-12-04", "WX@2026-12-05");
    }

    @Test
    void noAlertWhenBatchFinished() {
        when(batchRepository.selectList(any())).thenReturn(List.of(
                finished("WX", LocalDate.of(2026, 12, 4)),
                finished("WX", LocalDate.of(2026, 12, 5))));

        List<AlertApi.Alert> raised = service.scan(
                LocalDateTime.of(2026, 12, 7, 2, 0), 3);

        assertThat(raised).isEmpty();
    }

    @Test
    void duplicateAlertSuppressed() {
        // 已存在同规则同对象未恢复告警时不重复上报，避免刷屏把真告警淹掉
        when(alertApi.existsOpen(anyString(), anyString())).thenReturn(true);

        List<AlertApi.Alert> raised = service.scan(
                LocalDateTime.of(2026, 12, 7, 2, 0), 3);

        assertThat(raised).isEmpty();
        verify(alertApi, never()).raise(anyString(), anyString(), anyString());
    }

    @Test
    void alertApiUnavailableDoesNotFakeSuccess() {
        // 治理域不可用时不伪造成功，返回空并只记日志
        @SuppressWarnings("unchecked")
        ObjectProvider<AlertApi> empty = mock(ObjectProvider.class);
        when(empty.getIfAvailable()).thenReturn(null);
        ReceiptOverdueAlertService noAlert = new ReceiptOverdueAlertService(
                batchRepository, readinessRepository, empty);

        assertThat(noAlert.scan(LocalDateTime.of(2026, 12, 7, 2, 0), 3)).isEmpty();
    }

    @Test
    void invalidArgumentsReturnEmpty() {
        assertThat(service.scan(null, 3)).isEmpty();
        assertThat(service.scan(LocalDateTime.of(2026, 12, 7, 2, 0), 0)).isEmpty();
    }

    @Test
    void scansBatchRepository() {
        service.scan(LocalDateTime.of(2026, 12, 7, 2, 0), 3);

        verify(batchRepository).selectList(any());
    }
}
