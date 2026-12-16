package com.pay.milipay.adapters;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.adapters.wxpay.WxCallbackVerifier;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class WxCallbackVerifierTest {

    private static final String API_V3_KEY = "01234567890123456789012345678901";

    @Test
    void verifies_signature_and_decrypts_resource() throws Exception {
        KeyPair pair = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        String pem = "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(pair.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----";
        String plain = "{\"out_trade_no\":\"OUT1\",\"transaction_id\":\"TX1\",\"trade_state\":\"SUCCESS\","
                + "\"appid\":\"APP1\",\"amount\":{\"total\":1000}}";
        String nonce = "abcdef123456";
        String associated = "transaction";
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(API_V3_KEY.getBytes(StandardCharsets.UTF_8), "AES"),
                new GCMParameterSpec(128, nonce.getBytes(StandardCharsets.UTF_8)));
        cipher.updateAAD(associated.getBytes(StandardCharsets.UTF_8));
        String ciphertext = Base64.getEncoder().encodeToString(cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8)));
        Map<String, Object> resource = new LinkedHashMap<>();
        resource.put("ciphertext", ciphertext);
        resource.put("nonce", nonce);
        resource.put("associated_data", associated);
        String body = new ObjectMapper().writeValueAsString(Map.of("resource", resource));
        String ts = "1700000000", reqNonce = "nonce123";
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(pair.getPrivate());
        signer.update((ts + "\n" + reqNonce + "\n" + body + "\n").getBytes(StandardCharsets.UTF_8));
        String signature = Base64.getEncoder().encodeToString(signer.sign());
        Map<String, String> headers = Map.of("Wechatpay-Timestamp", ts,
                "Wechatpay-Nonce", reqNonce, "Wechatpay-Signature", signature);

        Map<String, String> data = new WxCallbackVerifier(API_V3_KEY, pem).verifyAndDecrypt(headers, body);

        assertThat(data.get("out_trade_no")).isEqualTo("OUT1");
        assertThat(data.get("trade_state")).isEqualTo("SUCCESS");
        assertThat(data.get("amount_total")).isEqualTo("1000");
    }

    @Test
    void platform_cert_channel_selected_by_serial() throws Exception {
        KeyPair pair = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        String pem = "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(pair.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----";
        String plain = "{\"out_trade_no\":\"OUT1\",\"trade_state\":\"SUCCESS\","
                + "\"sp_mchid\":\"SP_MCH\",\"sub_mchid\":\"SUB_MCH\","
                + "\"sp_appid\":\"SP_APP\",\"sub_appid\":\"SUB_APP\","
                + "\"amount\":{\"total\":1000,\"payer_total\":900}}";
        String nonce = "abcdef123456";
        String associated = "transaction";
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(API_V3_KEY.getBytes(StandardCharsets.UTF_8), "AES"),
                new GCMParameterSpec(128, nonce.getBytes(StandardCharsets.UTF_8)));
        cipher.updateAAD(associated.getBytes(StandardCharsets.UTF_8));
        String ciphertext = Base64.getEncoder().encodeToString(cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8)));
        Map<String, Object> resource = new LinkedHashMap<>();
        resource.put("ciphertext", ciphertext);
        resource.put("nonce", nonce);
        resource.put("associated_data", associated);
        String body = new ObjectMapper().writeValueAsString(Map.of("resource", resource));
        String ts = "1700000000", reqNonce = "nonce123";
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(pair.getPrivate());
        signer.update((ts + "\n" + reqNonce + "\n" + body + "\n").getBytes(StandardCharsets.UTF_8));
        String signature = Base64.getEncoder().encodeToString(signer.sign());
        Map<String, String> headers = Map.of("Wechatpay-Timestamp", ts,
                "Wechatpay-Nonce", reqNonce, "Wechatpay-Signature", signature,
                "Wechatpay-Serial", "SERIAL1");

        Map<String, String> data = new WxCallbackVerifier(API_V3_KEY, null,
                Map.of("SERIAL1", pem)).verifyAndDecrypt(headers, body);

        assertThat(data.get("sp_mchid")).isEqualTo("SP_MCH");
        assertThat(data.get("sub_mchid")).isEqualTo("SUB_MCH");
        assertThat(data.get("sp_appid")).isEqualTo("SP_APP");
        assertThat(data.get("sub_appid")).isEqualTo("SUB_APP");
        assertThat(data.get("amount_payer_total")).isEqualTo("900");
    }

    @Test
    void unknown_serial_without_certificate_fails() throws Exception {
        KeyPair pair = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        String pem = "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(pair.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----";
        String ts = "1", nonce = "n", body = "{\"resource\":{}}";
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(pair.getPrivate());
        signer.update((ts + "\n" + nonce + "\n" + body + "\n").getBytes(StandardCharsets.UTF_8));
        String signature = Base64.getEncoder().encodeToString(signer.sign());
        Map<String, String> headers = Map.of("Wechatpay-Timestamp", ts,
                "Wechatpay-Nonce", nonce, "Wechatpay-Signature", signature,
                "Wechatpay-Serial", "UNKNOWN_SERIAL");

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        new WxCallbackVerifier(API_V3_KEY, pem).verifyAndDecrypt(headers, body))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
