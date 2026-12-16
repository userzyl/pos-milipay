package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.pay.milipay.contracts.govern.LogWriteApi;
import com.pay.milipay.govern.repository.ChannelApiLogRepository;
import com.pay.milipay.govern.repository.SecurityEventLogRepository;
import com.pay.milipay.govern.repository.model.ChannelApiLogPO;
import com.pay.milipay.govern.repository.model.SecurityEventLogPO;
import com.pay.milipay.govern.service.impl.LogWriteServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/** S09 / §15.6：日志写入入口——渠道交互与安全事件；写失败不阻断业务主链路。 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LogWriteServiceTest {

    @Mock private ChannelApiLogRepository channelApiLogRepository;
    @Mock private SecurityEventLogRepository securityEventLogRepository;

    private LogWriteApi service() {
        return new LogWriteServiceImpl(channelApiLogRepository, securityEventLogRepository);
    }

    @Test
    void channel_api_log_entry_is_persisted_with_success_flag() {
        service().appendChannelApiLog(new LogWriteApi.ChannelApiLogEntry(
                "WXPAY", "OUTBOUND", "pay_transactions", 120, false, "SYSTEM_ERROR",
                "P1", "{\"body\":\"***\"}", "tr1"));

        ArgumentCaptor<ChannelApiLogPO> captor = ArgumentCaptor.forClass(ChannelApiLogPO.class);
        verify(channelApiLogRepository).insert(captor.capture());
        ChannelApiLogPO po = captor.getValue();
        assertThat(po.channelCode).isEqualTo("WXPAY");
        assertThat(po.direction).isEqualTo("OUTBOUND");
        assertThat(po.success).isZero();
        assertThat(po.refNo).isEqualTo("P1");
        assertThat(po.createdAt).isNotNull();
    }

    @Test
    void null_success_defaults_to_success_and_blank_entry_rejected() {
        service().appendChannelApiLog(new LogWriteApi.ChannelApiLogEntry(
                "WXPAY", "INBOUND", "refund", null, null, "OK", null, null, null));
        ArgumentCaptor<ChannelApiLogPO> captor = ArgumentCaptor.forClass(ChannelApiLogPO.class);
        verify(channelApiLogRepository).insert(captor.capture());
        assertThat(captor.getValue().success).isEqualTo(1);

        // 缺关键字段 → 不写库（参数校验失败被兜底，不抛出）
        service().appendChannelApiLog(new LogWriteApi.ChannelApiLogEntry(
                null, "OUTBOUND", "api", null, true, null, null, null, null));
        verify(channelApiLogRepository, org.mockito.Mockito.times(1)).insert(any());
    }

    @Test
    void security_event_log_entry_is_persisted_with_default_level() {
        service().appendSecurityEventLog(new LogWriteApi.SecurityEventLogEntry(
                "VERIFY_FAIL", null, "U1", "T1", "回调验签失败", "tr2"));

        ArgumentCaptor<SecurityEventLogPO> captor = ArgumentCaptor.forClass(SecurityEventLogPO.class);
        verify(securityEventLogRepository).insert(captor.capture());
        SecurityEventLogPO po = captor.getValue();
        assertThat(po.eventType).isEqualTo("VERIFY_FAIL");
        assertThat(po.level).isEqualTo("P2");
        assertThat(po.subject).isEqualTo("U1");
        assertThat(po.summary).isEqualTo("回调验签失败");
    }

    @Test
    void write_failure_is_swallowed_not_propagated() {
        // 审计写失败不得让业务主链路失败（§15.6.4：日志只增不改，失败降级留痕）
        doThrow(new IllegalStateException("db down")).when(channelApiLogRepository).insert(any());
        doThrow(new IllegalStateException("db down")).when(securityEventLogRepository).insert(any());

        service().appendChannelApiLog(new LogWriteApi.ChannelApiLogEntry(
                "WXPAY", "OUTBOUND", "pay", 1, true, "OK", null, null, null));
        service().appendSecurityEventLog(new LogWriteApi.SecurityEventLogEntry(
                "FORBIDDEN", "P0", "U1", "T1", "越权访问被拒", null));
        // 无异常抛出即通过
        assertThat(service()).isNotNull();
    }

    @Test
    void op_log_delegates_to_hash_chain_entry() {
        // S09 接线批：appendOpLog 复用治理域哈希链公共入口（LogQueryService.appendOpLog）
        LogWriteServiceImpl impl = (LogWriteServiceImpl) service();
        com.pay.milipay.govern.service.LogQueryService logQueryService =
                org.mockito.Mockito.mock(com.pay.milipay.govern.service.LogQueryService.class);
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<
                com.pay.milipay.govern.service.LogQueryService> provider =
                org.mockito.Mockito.mock(org.springframework.beans.factory.ObjectProvider.class);
        org.mockito.Mockito.when(provider.getIfAvailable()).thenReturn(logQueryService);
        org.springframework.test.util.ReflectionTestUtils.setField(impl,
                "logQueryServiceProvider", provider);

        impl.appendOpLog(new LogWriteApi.OpLogEntry("T1", "U1", "GUARANTEE", "DEDUCT",
                "GF1", null, "保证金抵扣", "tr9"));

        org.mockito.Mockito.verify(logQueryService).appendOpLog("T1", "U1", "GUARANTEE",
                "DEDUCT", "GF1", null, "保证金抵扣", "tr9");
    }

    @Test
    void op_log_degrades_when_hash_chain_service_missing_or_fails() {
        LogWriteServiceImpl impl = (LogWriteServiceImpl) service();
        // 未装配 → 降级不抛出
        impl.appendOpLog(new LogWriteApi.OpLogEntry("T1", "U1", "GUARANTEE", "DEDUCT",
                "GF1", null, "摘要", null));

        // 装配但写失败 → 降级不抛出（审计失败由告警兜底）
        com.pay.milipay.govern.service.LogQueryService logQueryService =
                org.mockito.Mockito.mock(com.pay.milipay.govern.service.LogQueryService.class);
        org.mockito.Mockito.doThrow(new IllegalStateException("db down"))
                .when(logQueryService).appendOpLog(
                        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<
                com.pay.milipay.govern.service.LogQueryService> provider =
                org.mockito.Mockito.mock(org.springframework.beans.factory.ObjectProvider.class);
        org.mockito.Mockito.when(provider.getIfAvailable()).thenReturn(logQueryService);
        org.springframework.test.util.ReflectionTestUtils.setField(impl,
                "logQueryServiceProvider", provider);
        impl.appendOpLog(new LogWriteApi.OpLogEntry("T1", "U1", "GUARANTEE", "DEDUCT",
                "GF1", null, "摘要", null));
    }

    @Test
    void outbound_bridge_maps_to_channel_api_log_with_inbound_direction_constant() {
        // S09：适配器出站日志桥——注册后出站写 channel_api_log（OUTBOUND），销毁后注销
        LogWriteServiceImpl impl = (LogWriteServiceImpl) service();
        impl.registerBridge();
        try {
            com.pay.milipay.adapters.spi.ChannelApiLogBridge.post("WXPAY", "PAY/JSAPI",
                    88, true, "PROCESSING", "P1", "{\"scene\":\"JSAPI\"}");
            ArgumentCaptor<ChannelApiLogPO> captor = ArgumentCaptor.forClass(ChannelApiLogPO.class);
            verify(channelApiLogRepository).insert(captor.capture());
            assertThat(captor.getValue().direction).isEqualTo("OUTBOUND");
            assertThat(captor.getValue().api).isEqualTo("PAY/JSAPI");
            assertThat(captor.getValue().refNo).isEqualTo("P1");
        } finally {
            impl.unregisterBridge();
        }
        com.pay.milipay.adapters.spi.ChannelApiLogBridge.post("WXPAY", "QUERY",
                1, true, "OK", "P1", null);
        // 注销后不再投递
        verify(channelApiLogRepository, org.mockito.Mockito.times(1)).insert(any());
    }
}
