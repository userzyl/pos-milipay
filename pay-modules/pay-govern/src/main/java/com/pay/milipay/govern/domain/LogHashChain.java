package com.pay.milipay.govern.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 日志哈希链（§15.6.4「防篡改」）。
 *
 * <p>链式规则：{@code currHash = SHA256(prevHash + 本条规范化内容)}。
 * 只要有一条被改，后续所有条都对不上，不需要额外校验服务即可发现。
 * 配合"无 update/delete 权限"（本仓储只暴露 insert/select），构成"改不了 + 改得掉也能看出来"。</p>
 *
 * <p><b>刻意不纳入 before_json</b>：变更前内容可能含已脱敏字段，
 * 脱敏规则调整会让历史链全断，而脱敏规则调整本身不是篡改。</p>
 */
public final class LogHashChain {

    /** 链起点：第一条的 prevHash 用全零，避免 null 参与字符串拼接的歧义。 */
    public static final String GENESIS = "0".repeat(64);

    private LogHashChain() {
    }

    /**
     * 计算本条哈希。
     *
     * @param prevHash 前一条哈希；null 或空视为链起点 {@link #GENESIS}
     * @param parts    参与计算的字段，顺序固定（调用方按同一顺序传）
     * @return 64 字符十六进制 SHA-256
     */
    public static String compute(String prevHash, Object... parts) {
        StringBuilder builder = new StringBuilder();
        builder.append(prevHash == null || prevHash.isBlank() ? GENESIS : prevHash);
        if (parts != null) {
            for (Object part : parts) {
                builder.append('|').append(part == null ? "" : part.toString());
            }
        }
        return sha256Hex(builder.toString());
    }

    /** 判断给定前一条哈希与本条内容是否匹配（校验用）。 */
    public static boolean verify(String prevHash, String expectedCurrHash, Object... parts) {
        if (expectedCurrHash == null || expectedCurrHash.isBlank()) {
            return false;
        }
        return expectedCurrHash.equalsIgnoreCase(compute(prevHash, parts));
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 是 JDK 强制支持的算法，走到这里说明运行环境被裁剪
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
