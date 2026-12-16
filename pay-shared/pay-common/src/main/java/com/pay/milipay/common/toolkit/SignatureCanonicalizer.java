package com.pay.milipay.common.toolkit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 开放 API 签名规范化与 HMAC 计算（02/12 §3，02/20 §4.4）。
 *
 * <p>待签串按文档固定顺序直接拼接、不额外加分隔符：
 * 请求 = appId + timestamp + nonce + method + path（含查询串）+ sha256Hex(原始 body)；
 * 响应 = appId + timestamp + nonce + status + sha256Hex(原始 body)。
 * 商户 SDK 必须使用同一套规范化，任何字段顺序或编码差异都会导致验签失败。</p>
 *
 * <p>本期唯一开放算法为 HMAC-SHA256；RSA2 是扩展位，不接受客户端临时降级。</p>
 */
public final class SignatureCanonicalizer {

    /** 时间窗：请求时间与服务器偏差 ≤ 5 分钟（02/12 §3.1）。 */
    public static final Duration DEFAULT_WINDOW = Duration.ofMinutes(5);

    private SignatureCanonicalizer() {
    }

    /**
     * 请求待签串。
     *
     * @param appId         应用标识
     * @param timestamp     X-Timestamp 原样字符串（ISO-8601）
     * @param nonce         X-Nonce
     * @param method        HTTP 方法，大写
     * @param pathWithQuery 路径含查询串，原样
     * @param body          原始请求体；null 视为空串
     * @return 待签串
     */
    public static String requestCanonical(String appId, String timestamp, String nonce,
                                          String method, String pathWithQuery, byte[] body) {
        return nz(appId) + nz(timestamp) + nz(nonce) + nz(method).toUpperCase()
                + nz(pathWithQuery) + sha256Hex(body);
    }

    /**
     * 响应待签串。
     *
     * @param appId     应用标识
     * @param timestamp X-Response-Timestamp 原样字符串
     * @param nonce     回显请求 X-Nonce
     * @param status    HTTP 状态码
     * @param body      原始响应体；null 视为空串
     * @return 待签串
     */
    public static String responseCanonical(String appId, String timestamp, String nonce,
                                           int status, byte[] body) {
        return nz(appId) + nz(timestamp) + nz(nonce) + status + sha256Hex(body);
    }

    /**
     * HMAC-SHA256 后 Base64 编码。
     *
     * @param secret    app_secret 明文，只在验签/签名瞬间使用，禁止落日志
     * @param canonical 待签串
     * @return Base64 签名
     */
    public static String hmacSha256Base64(String secret, String canonical) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("secret must not be blank");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", e);
        }
    }

    /**
     * 常量时间比较签名，避免按字节短路泄露信息。
     *
     * @param expected 平台计算值
     * @param actual   请求/响应携带值
     * @return 是否一致
     */
    public static boolean signatureEquals(String expected, String actual) {
        if (expected == null || actual == null) {
            return false;
        }
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 便捷：直接计算请求签名。
     */
    public static String signRequest(String secret, String appId, String timestamp, String nonce,
                                     String method, String pathWithQuery, byte[] body) {
        return hmacSha256Base64(secret,
                requestCanonical(appId, timestamp, nonce, method, pathWithQuery, body));
    }

    /**
     * 原始 body 的 SHA-256 小写十六进制。
     *
     * @param body 原始字节；null 按空串处理（空 body 的 SHA-256）
     */
    public static String sha256Hex(byte[] body) {
        byte[] input = body == null ? new byte[0] : body;
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /**
     * 解析签名时间并校验时间窗。时间不可解析或偏移超窗均返回 false。
     *
     * @param timestamp ISO-8601（带偏移）或 epoch 秒
     * @param now       服务器当前时刻
     * @param window    允许偏差
     */
    public static boolean withinWindow(String timestamp, Instant now, Duration window) {
        if (timestamp == null || timestamp.isBlank() || now == null) {
            return false;
        }
        Instant ts;
        try {
            ts = OffsetDateTime.parse(timestamp).toInstant();
        } catch (DateTimeParseException e) {
            try {
                ts = Instant.ofEpochSecond(Long.parseLong(timestamp));
            } catch (NumberFormatException nfe) {
                return false;
            }
        }
        Duration windowOrDefault = window == null ? DEFAULT_WINDOW : window;
        Duration diff = Duration.between(ts, now).abs();
        return diff.compareTo(windowOrDefault) <= 0;
    }

    private static String nz(String value) {
        return value == null ? "" : value;
    }
}
