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
 * <p>验签串：`timestamp\nnonce\nbody\n`，平台私钥 RSA-SHA256 签名；
 * resource 用 APIv3 密钥 AES-256-GCM 解密（nonce + associated_data + ciphertext）。
 * 密钥错误/签名错误/明文格式一律失败，不返回部分数据。</p>
 *
 * <p>M04：按 {@code Wechatpay-Serial} 选择验签通道——{@code PUB_KEY_ID_} 前缀用微信支付公钥，
 * 其余按序列号查平台证书（`Map<serial, PEM>`）；两者都没有则失败（红线 13）。</p>
 */
public final class WxCallbackVerifier {

    private static final String SIGN_TEST_PREFIX = "WECHATPAY/SIGNTEST/";

    private final byte[] apiV3Key;
    private final String platformPublicKeyPem;
    private final Map<String, String> platformCerts;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 兼容公钥单通道构造（M04 前）。 */
    public WxCallbackVerifier(String apiV3Key, String platformPublicKeyPem) {
        this(apiV3Key, platformPublicKeyPem, null);
    }

    /**
     * @param platformCerts 平台证书序列号 → PEM；可空（为空时只能验 `PUB_KEY_ID_` 通道）
     */
    public WxCallbackVerifier(String apiV3Key, String platformPublicKeyPem,
                              Map<String, String> platformCerts) {
        if (apiV3Key == null || apiV3Key.isBlank()) {
            throw new IllegalStateException("wechat apiV3 key is required");
        }
        if ((platformPublicKeyPem == null || platformPublicKeyPem.isBlank())
                && (platformCerts == null || platformCerts.isEmpty())) {
            throw new IllegalStateException("wechat platform public key or certificates are required");
        }
        this.apiV3Key = apiV3Key.trim().getBytes(StandardCharsets.UTF_8);
        if (this.apiV3Key.length != 32) {
            throw new IllegalStateException("wechat apiV3 key must be 32 bytes");
        }
        this.platformPublicKeyPem = platformPublicKeyPem;
        this.platformCerts = platformCerts == null ? Map.of() : Map.copyOf(platformCerts);
    }

    /**
     * 验签并解密。
     *
     * @param headers 请求头，含 Wechatpay-Timestamp/Nonce/Signature/Serial
     * @param body    原始报文
     * @return 解密后的业务字段（含 sp_mchid/sub_mchid/sp_appid/sub_appid、金额与状态）
     */
    public Map<String, String> verifyAndDecrypt(Map<String, String> headers, String body) {
        String timestamp = header(headers, "Wechatpay-Timestamp");
        String nonce = header(headers, "Wechatpay-Nonce");
        String signature = header(headers, "Wechatpay-Signature");
        String serial = header(headers, "Wechatpay-Serial");
        if (!verify(timestamp, nonce, body, signature, serial)) {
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
            JsonNode amount = data.path("amount");
            Map<String, String> result = new LinkedHashMap<>();
            result.put("out_trade_no", data.path("out_trade_no").asText(""));
            result.put("transaction_id", data.path("transaction_id").asText(""));
            result.put("trade_state", data.path("trade_state").asText(""));
            // W26 直连：appid/mchid；W08 服务商：sp_appid/sub_appid + sp_mchid/sub_mchid
            result.put("appid", data.path("appid").asText(""));
            result.put("mchid", data.path("mchid").asText(""));
            result.put("sp_appid", data.path("sp_appid").asText(""));
            result.put("sub_appid", data.path("sub_appid").asText(""));
            result.put("sp_mchid", data.path("sp_mchid").asText(""));
            result.put("sub_mchid", data.path("sub_mchid").asText(""));
            result.put("amount_total", Integer.toString(amount.path("total").asInt(0)));
            result.put("amount_payer_total", Integer.toString(amount.path("payer_total").asInt(0)));
            result.put("success_time", data.path("success_time").asText(""));
            result.put("trade_type", data.path("trade_type").asText(""));
            return result;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("wechat callback decrypt failed", e);
        }
    }

    /** 兼容 4 参验签（无 Serial，按支付公钥通道）。 */
    boolean verify(String timestamp, String nonce, String body, String signature) {
        return verify(timestamp, nonce, body, signature, null);
    }

    boolean verify(String timestamp, String nonce, String body, String signature, String serial) {
        if (timestamp == null || nonce == null || signature == null) {
            return false;
        }
        String pem = publicKeyFor(serial);
        if (pem == null || pem.isBlank()) {
            return false;
        }
        String signBase64 = signature.startsWith(SIGN_TEST_PREFIX)
                ? signature.substring(SIGN_TEST_PREFIX.length()) : signature;
        try {
            String message = timestamp + "\n" + nonce + "\n" + body + "\n";
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(loadVerifyKey(pem));
            verifier.update(message.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(Base64.getDecoder().decode(signBase64));
        } catch (Exception e) {
            return false;
        }
    }

    /** 平台证书是 X.509 证书 PEM；微信支付公钥是 SPKI PEM，两种都要支持。 */
    private static java.security.PublicKey loadVerifyKey(String pem) throws Exception {
        if (pem.contains("BEGIN CERTIFICATE")) {
            return java.security.cert.CertificateFactory.getInstance("X.509")
                    .generateCertificate(new java.io.ByteArrayInputStream(
                            pem.getBytes(StandardCharsets.UTF_8)))
                    .getPublicKey();
        }
        return KeyFactory.getInstance("RSA").generatePublic(
                new X509EncodedKeySpec(Base64.getDecoder().decode(stripPem(pem))));
    }

    /** 按 Wechatpay-Serial 选验签公钥：PUB_KEY_ID_ 走支付公钥，其余查平台证书。 */
    private String publicKeyFor(String serial) {
        if (serial == null || serial.isBlank()) {
            // 兼容旧行为：未带 Serial 时按支付公钥验签
            return platformPublicKeyPem;
        }
        if (serial.startsWith("PUB_KEY_ID_")) {
            return platformPublicKeyPem;
        }
        return platformCerts.get(serial);
    }

    private static String stripPem(String pem) {
        return pem.replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replace("-----BEGIN CERTIFICATE-----", "")
                .replace("-----END CERTIFICATE-----", "")
                .replaceAll("\\s", "");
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
