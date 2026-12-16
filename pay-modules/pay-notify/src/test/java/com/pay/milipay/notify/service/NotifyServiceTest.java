package com.pay.milipay.notify.service;

import com.pay.milipay.notify.*;
import com.pay.milipay.notify.service.*;
import com.pay.milipay.notify.repository.*;
import com.pay.milipay.notify.repository.model.*;

import com.pay.milipay.notify.service.impl.NotifyServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.contracts.merchant.AppCredentialApi;
import com.pay.milipay.contracts.notify.WebhookEndpointApi;
import com.pay.milipay.notify.repository.model.OutboxMessagePO;
import com.pay.milipay.notify.repository.OutboxMessageRepository;
import com.pay.milipay.notify.service.NotifyService;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotifyServiceTest {

    @Mock private OutboxMessageRepository outboxMapper;
    @Mock private WebhookEndpointApi endpointApi;
    @Mock private AppCredentialApi credentialApi;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private NotifyService service(boolean allowHttp) {
        NotifyService service = new NotifyServiceImpl(outboxMapper, endpointApi, credentialApi, objectMapper);
        ReflectionTestUtils.setField(service, "allowHttp", allowHttp);
        return service;
    }

    private OutboxMessagePO message(int retry) {
        OutboxMessagePO po = new OutboxMessagePO();
        po.id = 1L;
        po.messageNo = "MSG1";
        po.tenantId = "T0001";
        po.aggregateType = "PAY_ORDER";
        po.aggregateId = "PAY1";
        po.eventType = "payment.success";
        po.payloadJson = "{\"pay_no\":\"PAY1\"}";
        po.status = "PENDING";
        po.retryCount = retry;
        po.nextRetryAt = LocalDateTime.now().minusSeconds(1);
        return po;
    }

    private void endpoint(String url) {
        when(endpointApi.activeForTenant("T0001", "payment.success")).thenReturn(List.of(
                new WebhookEndpointApi.Endpoint("EP1", "T0001", "APP1", url,
                        Set.of("payment.success"), "ACTIVE")));
        when(credentialApi.sign("APP1", "MSG1payment.success" + sha("{\"pay_no\":\"PAY1\"}")))
                .thenReturn(Optional.of(new AppCredentialApi.Signature("AS1", "sig")));
    }

    private static String sha(String text) {
        try {
            return java.util.HexFormat.of().formatHex(
                    java.security.MessageDigest.getInstance("SHA-256")
                            .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private HttpServer server(int status, String body) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/cb", exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        return server;
    }

    @Test
    void duplicate_event_is_ignored() {
        when(outboxMapper.insert(any(OutboxMessagePO.class)))
                .thenThrow(new DuplicateKeyException("dup"));

        String result = service(false).publish(new com.pay.milipay.contracts.notify.NotifyApi.NotifyEvent("T0001", "PAY_ORDER", "PAY1",
                "payment.success", "{\"a\":1}"));

        assertThat(result).isEqualTo("DUPLICATE");
    }

    @Test
    void successful_delivery_marks_success_and_records_delivery() throws Exception {
        HttpServer server = server(200, "{\"code\":\"0\"}");
        try {
            when(outboxMapper.selectList(any())).thenReturn(List.of(message(0)));
            endpoint("http://127.0.0.1:" + server.getAddress().getPort() + "/cb");

            int processed = service(true).dispatchDue(10);

            assertThat(processed).isEqualTo(1);
            ArgumentCaptor<WebhookEndpointApi.Delivery> captor =
                    ArgumentCaptor.forClass(WebhookEndpointApi.Delivery.class);
            verify(endpointApi).recordDelivery(captor.capture());
            assertThat(captor.getValue().status()).as("reason=" + captor.getValue().failReason()).isEqualTo("SUCCESS");
            assertThat(captor.getValue().httpStatus()).isEqualTo(200);
            verify(outboxMapper).update(any(), any());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void failure_schedules_backoff() throws Exception {
        HttpServer server = server(500, "err");
        try {
            when(outboxMapper.selectList(any())).thenReturn(List.of(message(0)));
            endpoint("http://127.0.0.1:" + server.getAddress().getPort() + "/cb");

            service(true).dispatchDue(10);

            ArgumentCaptor<WebhookEndpointApi.Delivery> captor =
                    ArgumentCaptor.forClass(WebhookEndpointApi.Delivery.class);
            verify(endpointApi).recordDelivery(captor.capture());
            assertThat(captor.getValue().status()).isEqualTo("FAILED");
            assertThat(captor.getValue().attempt()).isEqualTo(1);
            assertThat(captor.getValue().nextAt()).isNotNull();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void ninth_failure_becomes_dead_letter() throws Exception {
        HttpServer server = server(500, "err");
        try {
            when(outboxMapper.selectList(any())).thenReturn(List.of(message(8)));
            endpoint("http://127.0.0.1:" + server.getAddress().getPort() + "/cb");

            service(true).dispatchDue(10);

            ArgumentCaptor<WebhookEndpointApi.Delivery> captor =
                    ArgumentCaptor.forClass(WebhookEndpointApi.Delivery.class);
            verify(endpointApi).recordDelivery(captor.capture());
            assertThat(captor.getValue().attempt()).isEqualTo(9);
            verify(outboxMapper).update(any(), any());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void http_endpoint_is_rejected_by_default() {
        when(outboxMapper.selectList(any())).thenReturn(List.of(message(0)));
        endpoint("http://127.0.0.1:9/cb");

        service(false).dispatchDue(10);

        ArgumentCaptor<WebhookEndpointApi.Delivery> captor =
                ArgumentCaptor.forClass(WebhookEndpointApi.Delivery.class);
        verify(endpointApi).recordDelivery(captor.capture());
        assertThat(captor.getValue().status()).isEqualTo("FAILED");
        assertThat(captor.getValue().failReason()).isEqualTo("HTTP_NOT_ALLOWED");
    }

    @Test
    void resend_resets_dead_message() {
        when(outboxMapper.selectOne(any())).thenReturn(message(9));

        assertThat(service(false).resend("MSG1")).isEqualTo("MSG1");
        verify(outboxMapper).update(any(), any());
    }
}
