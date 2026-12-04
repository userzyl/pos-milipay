package com.pay.milipay.adapters.wxpay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * 微信支付 APIv3 回调验签与解密（官方规范）。
 *
 * <p>验签串：`timestamp\nnonce\nbody\n`，用微信支付公钥 RSA-SHA256 验签；
 * resource 用 APIv3 密钥 AES-256-GCM 解密（nonce + associated_data + ciphertext）。
 * 密钥错误/签名不符/密文被篡改一律失败，不回退明文。</p>
 */
public final class WxCallbackVerifier {

    private final byte[] apiV3Key;
    private final String platformPublicKeyPem;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public WxCallbackVerifier(String apiV3Key, String platformPublicKeyPem) {
        if (apiV3Key == null || apiV3Key.isBlank() || platformPublicKeyPem == null
                || platformPublicKeyPem.isBlank()) {
            throw new IllegalStateException("wechat apiV3 key and platform public key are required");
        }
        this.apiV3Key = apiV3Key.trim().getBytes(StandardCharsets.UTF_8);
        if (this.apiV3Key.length != 32) {
            throw new IllegalStateException("wechat apiV3 key must be 32 bytes");
        }
        this.platformPublicKeyPem = platformPublicKeyPem;
    }

    /**
     * 验签并解密。
     *
     * @param headers 需含 Wechatpay-Timestamp/Nonce/Signature
     * @param body    原始请求体
     * @return 解密后的 resource 字段（out_trade_no/transaction_id/trade_state/appid/amount_total）
     */
    public Map<String, String> verifyAndDecrypt(Map<String, String> headers, String body) {
        String timestamp = header(headers, "Wechatpay-Timestamp");
        String nonce = header(headers, "Wechatpay-Nonce");
        String signature = header(headers, "Wechatpay-Signature");
        if (!verify(timestamp, nonce, body, signature)) {
            throw new IllegalArgumentException("wechat callback signature invalid");
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            JsonNode resource = root.path("resource");
            String ciphertext = resource.path("ciphertext").asText();
            String nonceStr = resource.path("nonce").asText();
            String associated = resource.path("associated_data").asText("");
            String plain = decrypt(ciphertext, nonceStr, associated);
            JsonNode data = objectMapper.readTree(plain);
            Map<String, String> result = new LinkedHashMap<>();
            result.put("out_trade_no", data.path("out_trade_no").asText());
            result.put("transaction_id", data.path("transaction_id").asText());
            result.put("trade_state", data.path("trade_state").asText());
            result.put("appid", data.path("appid").asText());
            result.put("amount_total", Integer.toString(data.path("amount").path("total").asInt(0)));
            return result;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("wechat callback decrypt failed", e);
        }
    }

    boolean verify(String timestamp, String nonce, String body, String signature) {
        if (timestamp == null || nonce == null || signature == null) {
            return false;
        }
        try {
            String message = timestamp + "\n" + nonce + "\n" + body + "\n";
            Signature verifier = Signature.getInstance("SHA256withRSA");
            String pem = platformPublicKeyPem.replace("-----BEGIN PUBLIC KEY-----", "")
                    .replace("-----END PUBLIC KEY-----", "").replaceAll("\\s", "");
            verifier.initVerify(KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(pem))));
            verifier.update(message.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(Base64.getDecoder().decode(signature));
        } catch (Exception e) {
            return false;
        }
    }

    String decrypt(String ciphertext, String nonce, String associatedData) throws Exception {
        byte[] key = apiV3Key;
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                new GCMParameterSpec(128, nonce.getBytes(StandardCharsets.UTF_8)));
        if (associatedData != null && !associatedData.isEmpty()) {
            cipher.updateAAD(associatedData.getBytes(StandardCharsets.UTF_8));
        }
        return new String(cipher.doFinal(Base64.getDecoder().decode(ciphertext)), StandardCharsets.UTF_8);
    }

    private static String header(Map<String, String> headers, String name) {
        for (Map.Entry<String, String> e : headers.entrySet()) {
            if (e.getKey().equalsIgnoreCase(name)) {
                return e.getValue();
            }
        }
        return null;
    }
}
