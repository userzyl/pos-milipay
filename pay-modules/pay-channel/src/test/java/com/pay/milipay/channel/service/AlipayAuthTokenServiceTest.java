package com.pay.milipay.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.channel.repository.ChannelAuthRequestRepository;
import com.pay.milipay.channel.repository.ChannelMerchantMappingRepository;
import com.pay.milipay.channel.repository.model.ChannelAuthRequestPO;
import com.pay.milipay.channel.repository.model.ChannelMerchantMappingPO;
import com.pay.milipay.channel.service.impl.AlipayAuthTokenServiceImpl;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.crypto.SecretCipher;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.LocalDateTime;
import java.util.Base64;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** F15 阶段 2：令牌可用性、登记与失效；P1-24 ①：官方 alipay.open.auth.token.app 换取。 */
class AlipayAuthTokenServiceTest {

    private static final class FakeCipher implements SecretCipher {
        @Override
        public String encrypt(String tenantId, String plaintext) {
            return "enc(" + tenantId + ":" + plaintext + ")";
        }

        @Override
        public String decrypt(String tenantId, String ciphertext) {
            return ciphertext;
        }

        @Override
        public String keyId() {
            return "test";
        }
    }

    private ChannelAuthRequestRepository requestRepository;
    private ChannelMerchantMappingRepository mappingRepository;
    private ChannelMerchantMappingPO mapping;
    private AlipayAuthTokenServiceImpl service;
    private HttpServer server;

    @BeforeEach
    void setUp() {
        requestRepository = mock(ChannelAuthRequestRepository.class);
        mappingRepository = mock(ChannelMerchantMappingRepository.class);
        service = new AlipayAuthTokenServiceImpl(requestRepository, mappingRepository,
                new FakeCipher(), "https://openauth.alipay.com/oauth2/appToAppAuth.htm", "2026001",
                null, null, null, "PUBLIC_KEY", null, null, null, "SANDBOX");
        mapping = new ChannelMerchantMappingPO();
        mapping.id = 1L;
        mapping.tenantId = "M1";
        mapping.mchNo = "M1";
        mapping.sourceNo = "S1";
        mapping.channelCode = "ALIPAY";
        mapping.tokenStatus = "VALID";
        mapping.tokenReExpiresAt = LocalDateTime.now().plusDays(10);
        when(mappingRepository.selectActive("M1", "M1", "ALIPAY", "S1")).thenReturn(mapping);
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void usableTokenPasses() {
        service.assertUsable("M1", "M1", "ALIPAY", "S1");
        assertThat(service.status("M1", "M1", "ALIPAY", "S1").usable()).isTrue();
    }

    @Test
    void revokedTokenBlocksNewTrade() {
        mapping.tokenStatus = "REVOKED";

        assertThatThrownBy(() -> service.assertUsable("M1", "M1", "ALIPAY", "S1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("授权已失效");
    }

    @Test
    void completeRequestStoresTokenAsValid() {
        ChannelAuthRequestPO request = new ChannelAuthRequestPO();
        request.tenantId = "M1";
        request.mchNo = "M1";
        request.sourceNo = "S1";
        request.authRequestNo = "AR1";
        request.expireAt = LocalDateTime.now().plusHours(1);
        when(requestRepository.selectByRequestNo("M1", "AR1")).thenReturn(request);

        service.completeRequest("M1", "AR1", "token", "refresh", "2026001", 3600L);

        verify(mappingRepository).updateToken(any(), anyString(), any(), any(), anyString(),
                any(), any(), any());
        assertThat(request.status).isEqualTo("EXCHANGED");
    }

    // ---------- P1-24 ①：官方换取（alipay.open.auth.token.app） ----------

    private static KeyPair rsa() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static String pem(String type, byte[] der) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder().encodeToString(der)
                + "\n-----END " + type + "-----";
    }

    /** 假网关：对给定业务应答节点按支付宝私钥签名后返回（复用应答验签链路）。 */
    private String startGateway(String nodeJson, KeyPair alipay) throws Exception {
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(alipay.getPrivate());
        signer.update(nodeJson.getBytes(StandardCharsets.UTF_8));
        String sign = Base64.getEncoder().encodeToString(signer.sign());
        String body = "{\"alipay_open_auth_token_app_response\":" + nodeJson
                + ",\"sign\":\"" + sign + "\"}";
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/gateway.do", exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        http.start();
        this.server = http;
        return "http://127.0.0.1:" + http.getAddress().getPort() + "/gateway.do";
    }

    private AlipayAuthTokenServiceImpl exchangeService(String gateway, KeyPair platform,
                                                       KeyPair alipay) {
        return new AlipayAuthTokenServiceImpl(requestRepository, mappingRepository, new FakeCipher(),
                "https://openauth.alipay.com/oauth2/appToAppAuth.htm", "2026001", gateway,
                pem("PRIVATE KEY", platform.getPrivate().getEncoded()),
                pem("PUBLIC KEY", alipay.getPublic().getEncoded()),
                "PUBLIC_KEY", null, null, null, "SANDBOX");
    }

    private ChannelAuthRequestPO pendingRequest() {
        ChannelAuthRequestPO request = new ChannelAuthRequestPO();
        request.tenantId = "M1";
        request.mchNo = "M1";
        request.sourceNo = "S1";
        request.authRequestNo = "AR1";
        request.status = "PENDING";
        request.expireAt = LocalDateTime.now().plusHours(1);
        when(requestRepository.selectByRequestNo("M1", "AR1")).thenReturn(request);
        return request;
    }

    @Test
    void exchangeStoresEncryptedTokenAfterGatewaySuccess() throws Exception {
        KeyPair platform = rsa();
        KeyPair alipay = rsa();
        String gateway = startGateway("{\"code\":\"10000\",\"msg\":\"Success\","
                + "\"user_id\":\"2088102150527498\",\"auth_app_id\":\"2013121100055554\","
                + "\"app_auth_token\":\"tok-plain-abc\",\"app_refresh_token\":\"ref-plain-xyz\","
                + "\"re_expires_in\":\"31536000\"}", alipay);
        service = exchangeService(gateway, platform, alipay);
        ChannelAuthRequestPO request = pendingRequest();

        service.exchange("M1", "AR1", "auth-code-1");

        ArgumentCaptor<String> tokenCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> refreshCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<LocalDateTime> reExpiresCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(mappingRepository).updateToken(any(), anyString(), tokenCaptor.capture(),
                refreshCaptor.capture(), anyString(), any(), any(), reExpiresCaptor.capture());
        // 密文落库断言：台账里不得出现明文令牌
        assertThat(tokenCaptor.getValue())
                .isEqualTo("enc(M1:tok-plain-abc)")
                .isNotEqualTo("tok-plain-abc");
        assertThat(refreshCaptor.getValue()).isEqualTo("enc(M1:ref-plain-xyz)");
        assertThat(reExpiresCaptor.getValue()).isNotNull();
        assertThat(mapping.authAppId).isEqualTo("2013121100055554");
        assertThat(request.status).isEqualTo("EXCHANGED");
    }

    @Test
    void exchangeRejectsBlankAuthCode() {
        assertThatThrownBy(() -> service.exchange("M1", "AR1", "  "))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("app_auth_code 不能为空");
        verify(mappingRepository, never()).updateToken(any(), anyString(), any(), any(),
                anyString(), any(), any(), any());
    }

    @Test
    void exchangeGatewayFailureDoesNotStoreValidToken() throws Exception {
        KeyPair platform = rsa();
        KeyPair alipay = rsa();
        String gateway = startGateway("{\"code\":\"20001\",\"msg\":\"Insufficient permissions\","
                + "\"sub_code\":\"AUTH_CODE_NOT_VALID\"}", alipay);
        service = exchangeService(gateway, platform, alipay);
        ChannelAuthRequestPO request = pendingRequest();

        assertThatThrownBy(() -> service.exchange("M1", "AR1", "auth-code-1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("20001");

        // 网关失败不落 VALID、不伪造成功
        verify(mappingRepository, never()).updateToken(any(), anyString(), any(), any(),
                anyString(), any(), any(), any());
        assertThat(request.status).isEqualTo("PENDING");
    }

    @Test
    void exchangeFailsHonestlyWhenGatewayCredentialsNotConfigured() {
        ChannelAuthRequestPO request = pendingRequest();

        assertThatThrownBy(() -> service.exchange("M1", "AR1", "auth-code-1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("凭证未配置")
                .extracting(e -> ((BizException) e).errorCode())
                .isEqualTo(CommonErrorCode.ADAPTER_NOT_READY);
        verify(mappingRepository, never()).updateToken(any(), anyString(), any(), any(),
                anyString(), any(), any(), any());
        assertThat(request.status).isEqualTo("PENDING");
    }
}
