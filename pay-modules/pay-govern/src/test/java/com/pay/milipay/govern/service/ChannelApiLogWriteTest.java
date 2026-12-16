package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.pay.milipay.contracts.govern.LogWriteApi;
import com.pay.milipay.govern.repository.ChannelApiLogRepository;
import com.pay.milipay.govern.repository.SecurityEventLogRepository;
import com.pay.milipay.govern.repository.model.ChannelApiLogPO;
import com.pay.milipay.govern.service.impl.LogWriteServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** §15.6.1 / §4.11.1：渠道交互日志资金字段落库与快照脱敏。 */
class ChannelApiLogWriteTest {

    @Test
    void fund_fields_and_masked_snapshot_are_persisted() {
        ChannelApiLogRepository repository = mock(ChannelApiLogRepository.class);
        LogWriteServiceImpl service = new LogWriteServiceImpl(repository,
                mock(SecurityEventLogRepository.class));

        service.appendChannelApiLog(new LogWriteApi.ChannelApiLogEntry(
                "WXPAY", "INBOUND", "NOTIFY", 12, true, "SUCCESS", "P1",
                "{\"amountFen\":1000,\"openid\":\"oAbCdEf1234567890\",\"mobile\":\"13812345678\"}",
                "tr1", "T1", "M1", "SP1", "OUT1", "RF1", "SO1", "S1", 1000L, true,
                "CALLBACK", "SUCCESS", "1.2.3.4", "{\"request\":\"sk_live_secret\"}",
                "{\"code\":\"SUCCESS\"}", "oss://raw/P1.enc"));

        ArgumentCaptor<ChannelApiLogPO> captor = ArgumentCaptor.forClass(ChannelApiLogPO.class);
        verify(repository).insert(captor.capture());
        ChannelApiLogPO po = captor.getValue();
        assertThat(po.tenantId).isEqualTo("T1");
        assertThat(po.bizNo).isEqualTo("P1");
        assertThat(po.outTradeNo).isEqualTo("OUT1");
        assertThat(po.refundNo).isEqualTo("RF1");
        assertThat(po.settleNo).isEqualTo("SO1");
        assertThat(po.sourceNo).isEqualTo("S1");
        assertThat(po.amount).isEqualTo(1000L);
        assertThat(po.fundAction).isEqualTo(1);
        assertThat(po.triggerType).isEqualTo("CALLBACK");
        assertThat(po.channelStatus).isEqualTo("SUCCESS");
        assertThat(po.payloadRef).isEqualTo("oss://raw/P1.enc");
        assertThat(po.snapshotJson).doesNotContain("oAbCdEf1234567890");
        assertThat(po.snapshotJson).doesNotContain("13812345678");
        assertThat(po.requestDigest).doesNotContain("sk_live_secret");
    }

    @Test
    void adapter_outbound_inherits_fund_context() {
        ChannelApiLogRepository repository = mock(ChannelApiLogRepository.class);
        LogWriteServiceImpl service = new LogWriteServiceImpl(repository,
                mock(SecurityEventLogRepository.class));
        service.registerBridge();
        try {
            com.pay.milipay.adapters.spi.ChannelApiLogContext.run(
                    new com.pay.milipay.adapters.spi.ChannelApiLogContext.Meta(
                            "T1", "M1", "SP1", "OUT1", null, null, "S1", 500L, "JOB"),
                    () -> com.pay.milipay.adapters.spi.ChannelApiLogBridge.post(
                            "WXPAY", "QUERY", 9, true, "SUCCESS", "P1",
                            "{\"amountFen\":500}"));
        } finally {
            service.unregisterBridge();
        }

        ArgumentCaptor<ChannelApiLogPO> captor = ArgumentCaptor.forClass(ChannelApiLogPO.class);
        verify(repository).insert(captor.capture());
        ChannelApiLogPO po = captor.getValue();
        assertThat(po.direction).isEqualTo("OUTBOUND");
        assertThat(po.tenantId).isEqualTo("T1");
        assertThat(po.amount).isEqualTo(500L);
        assertThat(po.triggerType).isEqualTo("JOB");
        assertThat(po.channelStatus).isEqualTo("SUCCESS");
        assertThat(po.bizNo).isEqualTo("P1");
    }
}
