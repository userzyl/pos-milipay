package com.pay.milipay.notify.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** T-24～T-27：通知类执行器真实计数，未配置通道不伪造成功。 */
class NotifyJobExecutorsTest {

    @Test
    void t24_reports_real_failure_count() {
        NotifyService service = mock(NotifyService.class);
        when(service.dispatchDueFor(null, true, 200))
                .thenReturn(new NotifyService.DispatchOutcome(2, 1, 1, 0));

        JobExecutor.Result result = new CallbackRedeliverJobExecutor(service).execute(0);

        assertThat(result.success()).isFalse();
        assertThat(result.total()).isEqualTo(2);
        assertThat(result.fail()).isEqualTo(1);
    }

    @Test
    void t25_returns_zero_when_no_inbox_backlog() {
        NotifyService service = mock(NotifyService.class);
        when(service.dispatchDueFor("INBOX", false, 200))
                .thenReturn(new NotifyService.DispatchOutcome(0, 0, 0, 0));

        JobExecutor.Result result = new MerchantInboxRedeliverJobExecutor(service).execute(0);

        assertThat(result.success()).isTrue();
        assertThat(result.total()).isZero();
        assertThat(result.message()).contains("no pending merchant inbox");
    }

    @Test
    void t26_fails_when_sms_channel_not_configured() {
        NotifyService service = mock(NotifyService.class);
        when(service.channelConfigured("SMS")).thenReturn(false);
        when(service.dispatchChannel("SMS", 1))
                .thenReturn(new NotifyService.DispatchOutcome(3, 0, 3, 0));

        JobExecutor.Result result = new SmsDispatchJobExecutor(service).execute(0);

        assertThat(result.success()).isFalse();
        assertThat(result.fail()).isEqualTo(3);
        assertThat(result.message()).contains("CHANNEL_NOT_CONFIGURED");
    }

    @Test
    void t26_sends_when_sms_channel_configured() {
        NotifyService service = mock(NotifyService.class);
        when(service.channelConfigured("SMS")).thenReturn(true);
        when(service.dispatchChannel("SMS", 200))
                .thenReturn(new NotifyService.DispatchOutcome(2, 2, 0, 0));

        JobExecutor.Result result = new SmsDispatchJobExecutor(service).execute(0);

        assertThat(result.success()).isTrue();
        assertThat(result.total()).isEqualTo(2);
    }

    @Test
    void t27_fails_when_push_channel_not_configured() {
        NotifyService service = mock(NotifyService.class);
        when(service.channelConfigured("PUSH")).thenReturn(false);
        when(service.dispatchChannel("PUSH", 1))
                .thenReturn(new NotifyService.DispatchOutcome(4, 0, 4, 0));

        JobExecutor.Result result = new PushDispatchJobExecutor(service).execute(0);

        assertThat(result.success()).isFalse();
        assertThat(result.fail()).isEqualTo(4);
        assertThat(result.message()).contains("PUSH CHANNEL_NOT_CONFIGURED");
    }

    @Test
    void t27_sends_when_push_channel_configured() {
        NotifyService service = mock(NotifyService.class);
        when(service.channelConfigured("PUSH")).thenReturn(true);
        when(service.dispatchChannel("PUSH", 200))
                .thenReturn(new NotifyService.DispatchOutcome(1, 1, 0, 0));

        JobExecutor.Result result = new PushDispatchJobExecutor(service).execute(0);

        assertThat(result.success()).isTrue();
        assertThat(result.total()).isEqualTo(1);
    }
}
