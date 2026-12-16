package com.pay.milipay.merchant.domain.policy;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 防重校验四要素（§6.5）：统一社会信用代码 / 法定代表人证件号 的确定性哈希。
 *
 * <p>明文不入库：查重走 {@code credit_code_hash} / {@code legal_id_hash} SHA-256 列
 * （租户库 v18，带索引）；同 KYC 的 {@code *_cipher} 存储口径一致，只存密文/哈希。</p>
 */
public final class DedupFourElements {

    private DedupFourElements() {
    }

    /** 归一化：去空白、统一大写（社会信用代码与身份证号均为大写字母数字）。 */
    public static String normalize(String value) {
        return value == null ? null : value.replaceAll("\\s+", "").toUpperCase();
    }

    /** SHA-256 十六进制小写（64 位）；空值返回 null，不参与查重。 */
    public static String sha256(String normalized) {
        if (normalized == null || normalized.isBlank()) {
            return null;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(normalized.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : bytes) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /** 归一化 + 哈希一步到位；空值返回 null。 */
    public static String hash(String raw) {
        return sha256(normalize(raw));
    }
}
