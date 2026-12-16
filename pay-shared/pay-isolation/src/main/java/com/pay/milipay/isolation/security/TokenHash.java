package com.pay.milipay.isolation.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * 令牌哈希单一实现（F15 G1）。服务端会话只存 SHA-256 十六进制哈希，不存明文令牌；
 * 登录/刷新写入与请求期比对必须使用同一算法，避免两处实现漂移导致会话误判。
 */
public final class TokenHash {

    private TokenHash() {
    }

    /**
     * 计算令牌 SHA-256 小写十六进制。
     *
     * @param token 明文令牌；null 视为空串（仅用于随后必然失败的校验）
     * @return 64 位小写十六进制哈希
     */
    public static String sha256(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(
                    (token == null ? "" : token).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("sha256 failure", e);
        }
    }
}
