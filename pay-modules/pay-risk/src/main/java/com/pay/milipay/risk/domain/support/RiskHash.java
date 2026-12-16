package com.pay.milipay.risk.domain.support;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 名单对象值摘要工具。
 *
 * <p>名单表只存 SHA-256，不存明文卡号/IP 全串（02/26 T-85）。因此名单匹配是精确匹配，
 * 模糊匹配需要额外索引结构，当前不实现，避免用“看起来模糊”的 LIKE 扫描全表。</p>
 */
public final class RiskHash {

    private RiskHash() {
    }

    /**
     * 计算 SHA-256 十六进制摘要（小写）。
     *
     * @param value 原始对象值；null 返回 null，调用方应视为不可匹配
     * @return 64 位十六进制串
     */
    public static String sha256Hex(String value) {
        if (value == null) {
            return null;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            // JDK 必须内置 SHA-256；走到这里说明运行环境被裁剪，不能静默降级
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
