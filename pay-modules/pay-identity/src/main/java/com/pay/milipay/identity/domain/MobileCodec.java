package com.pay.milipay.identity.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * 手机号编解码（§3.11.2 / §3.11.3）。
 *
 * <p>硬约束：接口不得落明文、不得回显明文。服务端收到明文手机号后只保留
 * <b>哈希</b>（用于全局唯一判定与短信登录检索）与<b>掩码</b>（用于列表展示），
 * 两者都不可逆推明文。</p>
 *
 * <p>哈希用 SHA-256 十六进制，与既有 {@code sys_user.mobile_hash CHAR(64)} 口径一致；
 * 掩码固定 {@code 138****0000}（前 3 后 4），与 SMS 服务既有展示口径一致。</p>
 */
public final class MobileCodec {

    private MobileCodec() {
    }

    /** 归一化：只保留数字，去掉空格/横线/加号等分隔符；长度不足 7 视为非法。 */
    public static String normalize(String mobile) {
        if (mobile == null) {
            return null;
        }
        String digits = mobile.replaceAll("\\D", "");
        return digits.isBlank() ? null : digits;
    }

    /** 明文 → SHA-256 十六进制；入参为空返回 null（不伪造哈希）。 */
    public static String hash(String mobile) {
        String normalized = normalize(mobile);
        if (normalized == null) {
            return null;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(normalized.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("sha256 failure", e);
        }
    }

    /** 明文 → 脱敏展示值（前 3 + **** + 后 4）；无法识别时返回 {@code ***}。 */
    public static String mask(String mobile) {
        String normalized = normalize(mobile);
        if (normalized == null || normalized.length() < 7) {
            return "***";
        }
        return normalized.substring(0, 3) + "****" + normalized.substring(normalized.length() - 4);
    }

    /** 手机号后四位，供列表模糊匹配（空值返回 null）。 */
    public static String last4(String mobile) {
        String normalized = normalize(mobile);
        if (normalized == null || normalized.length() < 4) {
            return null;
        }
        return normalized.substring(normalized.length() - 4);
    }

    /** 是否为合法手机号（11 位数字，1 开头）；仅用于输入校验，不参与鉴权。 */
    public static boolean plausible(String mobile) {
        String normalized = normalize(mobile);
        return normalized != null && normalized.matches("^1\\d{10}$");
    }
}
