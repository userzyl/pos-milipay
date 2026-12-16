package com.pay.milipay.trade.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.adapters.spi.NotifyVerificationException;
import com.pay.milipay.adapters.wxpay.WxPayAdapter;
import com.pay.milipay.contracts.channel.ChannelAdapterProviderApi;
import com.pay.milipay.contracts.channel.ChannelCredentialApi;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.trade.controller.internal.CallbackController;
import com.pay.milipay.trade.service.TradeCallbackService;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

/**
 * M04：回调按号源凭证验签、商户一致性校验、失败落库与 401。
 */
class CallbackControllerTest {

    private ChannelAdapterProviderApi provider;
    private ChannelQueryApi channelQueryApi;
    private ChannelCredentialApi credentialApi;
    private TradeCallbackService callbackService;
    private CallbackController controller;

    @BeforeEach
    void setUp() {
        provider = mock(ChannelAdapterProviderApi.class);
        channelQueryApi = mock(ChannelQueryApi.class);
        credentialApi = mock(ChannelCredentialApi.class);
        callbackService = mock(TradeCallbackService.class);
        controller = new CallbackController(provider, channelQueryApi, credentialApi,
                callbackService);
        when(channelQueryApi.ownerTenantOf("S1")).thenReturn(Optional.of("SP1"));
        when(credentialApi.activeCredential("SP1", "S1")).thenReturn(Optional.of(snapshot()));
    }

    private static ChannelCredentialApi.CredentialSnapshot snapshot() {
        return new ChannelCredentialApi.CredentialSnapshot("SP1", "S1", "WXPAY", "VC1", true,
                "sp-mch", "sub-mch", "sp-app", "sub-app", "APP1", "token", "apiv3",
                "priv", "pub", null, null, "serial", LocalDateTime.now().plusYears(1),
                "PROD", null, "PUB_KEY");
    }

    private WxPayAdapter wxAdapter() {
        WxPayAdapter adapter = mock(WxPayAdapter.class);
        when(provider.resolve(eq("WXPAY"), eq("SP1"), eq("S1"))).thenReturn(adapter);
        return adapter;
    }

    private static Map<String, String> wxData(String state) {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("out_trade_no", "PAY1");
        data.put("transaction_id", "TX1");
        data.put("trade_state", state);
        data.put("sp_mchid", "sp-mch");
        data.put("sub_mchid", "sub-mch");
        data.put("sub_appid", "sub-app");
        data.put("amount_total", "1000");
        return data;
    }

    @Test
    void wxpaySignatureFailureReturns401AndRecordsFail() {
        WxPayAdapter adapter = wxAdapter();
        when(adapter.verifyNotify(any(), any()))
                .thenThrow(new NotifyVerificationException("bad sign"));

        ResponseEntity<String> response = controller.wxpay("S1",
                Map.of("Wechatpay-Nonce", "N1"), "{}");

        assertThat(response.getStatusCode().value()).isEqualTo(401);
        assertThat(response.getBody()).contains("SIGN_INVALID");
        verify(callbackService).recordVerificationFailure(eq("SP1"), eq("WXPAY"), any(),
                any(), eq("S1"));
    }

    @Test
    void wxpaySignatureFailureWritesSecurityEventAndInboundChannelLog() {
        // S09 / §15.6：验签失败写 security_event_log（VERIFY_FAIL）+ channel_api_log（INBOUND）；
        // 契约未装配时跳过（既有用例保持绿色），装配后两条都落。
        WxPayAdapter adapter = wxAdapter();
        when(adapter.verifyNotify(any(), any()))
                .thenThrow(new NotifyVerificationException("bad sign"));
        com.pay.milipay.contracts.govern.LogWriteApi logWriter =
                mock(com.pay.milipay.contracts.govern.LogWriteApi.class);
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<
                com.pay.milipay.contracts.govern.LogWriteApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(logWriter);
        org.springframework.test.util.ReflectionTestUtils.setField(controller,
                "logWriteApiProvider", provider);

        ResponseEntity<String> response = controller.wxpay("S1",
                Map.of("Wechatpay-Nonce", "N1"), "{}");

        assertThat(response.getStatusCode().value()).isEqualTo(401);
        org.mockito.ArgumentCaptor<com.pay.milipay.contracts.govern.LogWriteApi.SecurityEventLogEntry>
                security = org.mockito.ArgumentCaptor
                .forClass(com.pay.milipay.contracts.govern.LogWriteApi.SecurityEventLogEntry.class);
        verify(logWriter).appendSecurityEventLog(security.capture());
        assertThat(security.getValue().eventType()).isEqualTo("VERIFY_FAIL");
        assertThat(security.getValue().tenantId()).isEqualTo("SP1");

        org.mockito.ArgumentCaptor<com.pay.milipay.contracts.govern.LogWriteApi.ChannelApiLogEntry>
                channelLog = org.mockito.ArgumentCaptor
                .forClass(com.pay.milipay.contracts.govern.LogWriteApi.ChannelApiLogEntry.class);
        verify(logWriter).appendChannelApiLog(channelLog.capture());
        assertThat(channelLog.getValue().direction()).isEqualTo("INBOUND");
        assertThat(channelLog.getValue().success()).isFalse();
    }

    @Test
    void wxpaySubMchMismatchIsRejected() {
        WxPayAdapter adapter = wxAdapter();
        Map<String, String> data = wxData("SUCCESS");
        data.put("sub_mchid", "other-sub");
        when(adapter.verifyNotify(any(), any())).thenReturn(new ChannelAdapter.NotifyEvent(
                "WXPAY", "TRANSACTION", data, "{}"));

        ResponseEntity<String> response = controller.wxpay("S1", Map.of(), "{}");

        assertThat(response.getStatusCode().value()).isEqualTo(401);
        assertThat(response.getBody()).contains("SUB_MCHID_MISMATCH");
        verify(callbackService, never()).apply(any(), any(), any(), any(), any(), anyLong(),
                any());
    }

    @Test
    void wxpaySuccessConvergesUnderOrderTenant() {
        WxPayAdapter adapter = wxAdapter();
        when(adapter.verifyNotify(any(), any())).thenReturn(new ChannelAdapter.NotifyEvent(
                "WXPAY", "TRANSACTION", wxData("SUCCESS"), "{}"));
        when(callbackService.tenantIdOfPayNo("PAY1")).thenReturn("T_MCH");
        when(callbackService.apply(eq("T_MCH"), eq("WXPAY"), any(), any(), eq("PAY1"),
                eq(1000L), eq("SUCCESS"))).thenReturn(true);

        ResponseEntity<String> response = controller.wxpay("S1", Map.of(), "{}");

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).contains("SUCCESS");
        verify(callbackService).apply(eq("T_MCH"), eq("WXPAY"), any(), any(), eq("PAY1"),
                eq(1000L), eq("SUCCESS"));
    }

    @Test
    void wxpayVerifierNotConfiguredReturns503() {
        WxPayAdapter adapter = wxAdapter();
        when(adapter.verifyNotify(any(), any()))
                .thenThrow(new IllegalStateException("no platform key"));

        ResponseEntity<String> response = controller.wxpay("S1", Map.of(), "{}");

        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getBody()).contains("ADAPTER_NOT_READY");
    }

    private ChannelAdapter alipayAdapter() {
        ChannelAdapter adapter = mock(ChannelAdapter.class);
        when(provider.resolve(eq("ALIPAY"), eq("SP1"), eq("S1"))).thenReturn(adapter);
        return adapter;
    }

    private static Map<String, String> alipayParams(String appId) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("app_id", appId);
        params.put("out_trade_no", "PAY1");
        params.put("trade_status", "TRADE_SUCCESS");
        params.put("total_amount", "10.00");
        params.put("notify_id", "N1");
        return params;
    }

    @Test
    void alipayAppIdMismatchIsRejected() {
        ChannelAdapter adapter = alipayAdapter();
        when(adapter.verifyNotifyForm(any())).thenReturn(new ChannelAdapter.NotifyEvent(
                "ALIPAY", "trade_status_sync", alipayParams("OTHER"), null));

        ResponseEntity<String> response = controller.alipay("S1", alipayParams("OTHER"));

        assertThat(response.getStatusCode().value()).isEqualTo(401);
        assertThat(response.getBody()).isEqualTo("fail");
        verify(callbackService).recordVerificationFailure(eq("SP1"), eq("ALIPAY"), any(),
                eq("APP_ID_MISMATCH"), eq("S1"));
    }

    @Test
    void alipaySuccessRespondsSuccess() {
        ChannelAdapter adapter = alipayAdapter();
        when(adapter.verifyNotifyForm(any())).thenAnswer(inv -> new ChannelAdapter.NotifyEvent(
                "ALIPAY", "trade_status_sync", inv.getArgument(0), null));
        when(callbackService.tenantIdOfPayNo("PAY1")).thenReturn("T_MCH");
        when(callbackService.apply(eq("T_MCH"), eq("ALIPAY"), any(), any(), eq("PAY1"),
                eq(1000L), eq("SUCCESS"))).thenReturn(true);

        ResponseEntity<String> response = controller.alipay("S1", alipayParams("APP1"));

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo("success");
    }

    @Test
    void alipaySignatureFailureRespondsFailWith401() {
        ChannelAdapter adapter = alipayAdapter();
        when(adapter.verifyNotifyForm(any()))
                .thenThrow(new NotifyVerificationException("bad sign"));

        ResponseEntity<String> response = controller.alipay("S1", alipayParams("APP1"));

        assertThat(response.getStatusCode().value()).isEqualTo(401);
        assertThat(response.getBody()).isEqualTo("fail");
    }

    // ------------------------------------------------------------------
    // M04 P2：支付宝 seller_id（收款 PID）与台账 channel_merchant_id 比对
    // ------------------------------------------------------------------

    private CallbackController controllerWithLedger(
            com.pay.milipay.contracts.channel.ChannelMerchantMappingApi mappingApi) {
        return new CallbackController(provider, channelQueryApi, credentialApi, callbackService,
                mappingApi);
    }

    private void stubLedger(String sellerId, String mchNo) {
        com.pay.milipay.contracts.channel.ChannelMerchantMappingApi mappingApi =
                mock(com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.class);
        when(mappingApi.findByChannelMerchantId(eq("ALIPAY"), eq(sellerId)))
                .thenReturn(Optional.of(new com.pay.milipay.contracts.channel.ChannelMerchantMappingApi
                        .MappingSnapshot("T_MCH", mchNo, "SP1", "ALIPAY", "S1", sellerId,
                        null, null, "ACTIVE", null, Set.of(), null, "VALID", null, null, null)));
        controller = controllerWithLedger(mappingApi);
    }

    private void stubAlipaySuccess() {
        ChannelAdapter adapter = alipayAdapter();
        when(adapter.verifyNotifyForm(any())).thenAnswer(inv ->
                new ChannelAdapter.NotifyEvent("ALIPAY", "trade_status_sync", inv.getArgument(0), null));
        when(callbackService.tenantIdOfPayNo("PAY1")).thenReturn("T_MCH");
        when(callbackService.apply(eq("T_MCH"), eq("ALIPAY"), any(), any(), eq("PAY1"),
                eq(1000L), eq("SUCCESS"))).thenReturn(true);
    }

    /** 台账登记了该 PID 且归属商户与订单租户一致 → 放行收敛。 */
    @Test
    void alipaySellerIdMatchingLedgerPasses() {
        stubLedger("PID1", "T_MCH");
        stubAlipaySuccess();
        Map<String, String> params = alipayParams("APP1");
        params.put("seller_id", "PID1");

        ResponseEntity<String> response = controller.alipay("S1", params);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo("success");
        verify(callbackService).apply(eq("T_MCH"), eq("ALIPAY"), any(), any(), eq("PAY1"),
                eq(1000L), eq("SUCCESS"));
    }

    /** 台账登记了该 PID 但归属商户 ≠ 订单租户 → 401 拒绝（防串单回调）。 */
    @Test
    void alipaySellerIdTenantMismatchIsRejected() {
        stubLedger("PID1", "M_OTHER");
        stubAlipaySuccess();
        Map<String, String> params = alipayParams("APP1");
        params.put("seller_id", "PID1");

        ResponseEntity<String> response = controller.alipay("S1", params);

        assertThat(response.getStatusCode().value()).isEqualTo(401);
        assertThat(response.getBody()).isEqualTo("fail");
        verify(callbackService).recordVerificationFailure(eq("SP1"), eq("ALIPAY"), any(),
                eq("SELLER_ID_TENANT_MISMATCH"), eq("S1"));
        verify(callbackService, never()).apply(any(), any(), any(), any(), any(), anyLong(),
                any());
    }

    /** 台账未登记该 PID（凭证也无 seller_id 可比）→ 跳过并 warn，不拒绝回调。 */
    @Test
    void alipaySellerIdNotInLedgerIsSkippedWithWarning() {
        com.pay.milipay.contracts.channel.ChannelMerchantMappingApi mappingApi =
                mock(com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.class);
        when(mappingApi.findByChannelMerchantId(eq("ALIPAY"), any())).thenReturn(Optional.empty());
        controller = controllerWithLedger(mappingApi);
        stubAlipaySuccess();
        Map<String, String> params = alipayParams("APP1");
        params.put("seller_id", "PID_UNKNOWN");

        ResponseEntity<String> response = controller.alipay("S1", params);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        verify(callbackService).apply(eq("T_MCH"), eq("ALIPAY"), any(), any(), eq("PAY1"),
                eq(1000L), eq("SUCCESS"));
    }

    /** 回调缺 seller_id 字段 → 无法比对，跳过（保持既有行为）。 */
    @Test
    void alipayMissingSellerIdIsSkipped() {
        stubLedger("PID1", "T_MCH");
        stubAlipaySuccess();

        ResponseEntity<String> response = controller.alipay("S1", alipayParams("APP1"));

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        verify(callbackService).apply(eq("T_MCH"), eq("ALIPAY"), any(), any(), eq("PAY1"),
                eq(1000L), eq("SUCCESS"));
    }
}
