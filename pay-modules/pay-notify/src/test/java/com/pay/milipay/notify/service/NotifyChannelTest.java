package com.pay.milipay.notify.service;

import com.pay.milipay.notify.*;
import com.pay.milipay.notify.service.*;
import com.pay.milipay.notify.repository.*;
import com.pay.milipay.notify.repository.model.*;

import com.pay.milipay.notify.service.impl.NotifyServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.merchant.AppCredentialApi;
import com.pay.milipay.contracts.notify.WebhookEndpointApi;
import com.pay.milipay.notify.channel.TemplateRenderer;
import com.pay.milipay.notify.repository.model.OutboxMessagePO;
import com.pay.milipay.notify.repository.OutboxMessageRepository;
import com.pay.milipay.notify.service.NotifyService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotifyChannelTest {

    @Mock private OutboxMessageRepository outboxMapper;
    @Mock private WebhookEndpointApi endpointApi;
    @Mock private AppCredentialApi credentialApi;

    @Test
    void template_renders_and_rejects_missing_param() {
        assertThat(TemplateRenderer.render("Hi ${name}, amount ${amt}",
                Map.of("name", "A", "amt", "10"))).isEqualTo("Hi A, amount 10");
        assertThatThrownBy(() -> TemplateRenderer.render("Hi ${name}", Map.of()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("缺参");
    }

    @Test
    void email_without_credentials_is_dead_letter() {
        NotifyService service = new NotifyServiceImpl(outboxMapper, endpointApi, credentialApi,
                new ObjectMapper());

        service.sendEmail("T1", "a@b.com", "subject", "hello ${name}", Map.of("name", "A"));

        ArgumentCaptor<OutboxMessagePO> captor = ArgumentCaptor.forClass(OutboxMessagePO.class);
        verify(outboxMapper).insert(captor.capture());
        assertThat(captor.getValue().status).isEqualTo("DEAD");
        assertThat(captor.getValue().lastError).isEqualTo("CHANNEL_NOT_CONFIGURED");
    }

    @Test
    void sms_without_credentials_is_dead_letter() {
        NotifyService service = new NotifyServiceImpl(outboxMapper, endpointApi, credentialApi,
                new ObjectMapper());

        service.sendSms("T1", "13800000000", "code ${code}", Map.of("code", "1234"));

        ArgumentCaptor<OutboxMessagePO> captor = ArgumentCaptor.forClass(OutboxMessagePO.class);
        verify(outboxMapper).insert(captor.capture());
        assertThat(captor.getValue().aggregateType).isEqualTo("SMS");
        assertThat(captor.getValue().status).isEqualTo("DEAD");
    }
}
