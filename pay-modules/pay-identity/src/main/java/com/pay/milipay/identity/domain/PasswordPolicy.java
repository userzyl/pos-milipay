package com.pay.milipay.identity.domain;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * §3.11.5（第 629 行）密码策略。
 *
 * <p>原文：长度 ≥ 10，含大小写、数字、符号<b>至少三类</b>；不得与最近 3 次相同；
 * 90 天强制更换（<b>平台岗</b>）。</p>
 *
 * <p>"三类"是硬下限：{@code 8} 位 + 三类字符也不算合格；{@code 10} 位全小写同样不合格。
 * 两条都要满足，不能用一条替代另一条。</p>
 */
public final class PasswordPolicy {

    /** 最小长度（第 629 行）。 */
    public static final int MIN_LENGTH = 10;
    /** 至少三类字符。 */
    public static final int MIN_CLASSES = 3;
    /** 不得与最近 N 次相同。 */
    public static final int HISTORY_DEPTH = 3;
    /** 平台岗强制更换周期（天）。 */
    public static final int PLATFORM_EXPIRE_DAYS = 90;

    private PasswordPolicy() {
    }

    /** 字符类别数：小写、大写、数字、符号。 */
    public static int classCount(String raw) {
        if (raw == null || raw.isEmpty()) {
            return 0;
        }
        boolean lower = false;
        boolean upper = false;
        boolean digit = false;
        boolean symbol = false;
        for (char c : raw.toCharArray()) {
            if (Character.isLowerCase(c)) {
                lower = true;
            } else if (Character.isUpperCase(c)) {
                upper = true;
            } else if (Character.isDigit(c)) {
                digit = true;
            } else {
                symbol = true;
            }
        }
        return (lower ? 1 : 0) + (upper ? 1 : 0) + (digit ? 1 : 0) + (symbol ? 1 : 0);
    }

    /**
     * 校验新密码本身的强度（不含历史比对，历史比对需要库里的哈希）。
     *
     * @throws BizException 长度不足或类别不足
     */
    public static void assertStrength(String raw) {
        if (raw == null || raw.isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "新密码不能为空");
        }
        if (raw.length() < MIN_LENGTH) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "密码长度不得少于 " + MIN_LENGTH + " 位（§3.11.5）");
        }
        int classes = classCount(raw);
        if (classes < MIN_CLASSES) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "密码需包含大小写、数字、符号中至少三类，当前 " + classes + " 类（§3.11.5）");
        }
    }

    /**
     * 历史比对：新密码不得与最近 3 次相同。
     *
     * @param matchesHistory 由调用方用 {@link org.springframework.security.crypto.password.PasswordEncoder}
     *                       对最近 N 条历史哈希逐条比对后传入的"是否命中"结果
     * @throws BizException 命中历史
     */
    public static void assertNotInHistory(boolean matchesHistory) {
        if (matchesHistory) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "新密码不得与最近 " + HISTORY_DEPTH + " 次使用过的密码相同（§3.11.5）");
        }
    }

    /** 历史保留条数（落库时只留最近 N 条即可，但比对必须覆盖 N 条）。 */
    public static List<String> trimHistory(List<String> history) {
        if (history == null || history.isEmpty()) {
            return List.of();
        }
        return history.size() <= HISTORY_DEPTH ? history : history.subList(0, HISTORY_DEPTH);
    }

    /**
     * 是否已过期需要强制更换。<b>只对平台岗生效</b>（第 629 行"90 天强制更换（平台岗）"）。
     *
     * @param passwordChangedAt 上次改密时刻；null 视为需要更换
     * @param platformRole     是否平台岗
     */
    public static boolean expired(LocalDateTime passwordChangedAt, boolean platformRole) {
        if (!platformRole) {
            return false;
        }
        if (passwordChangedAt == null) {
            return true;
        }
        return passwordChangedAt.plusDays(PLATFORM_EXPIRE_DAYS).isBefore(LocalDateTime.now());
    }

    /** 距强制更换还有多少天；非平台岗返回 {@code null}（不适用）。 */
    public static Long daysUntilExpiry(LocalDateTime passwordChangedAt, boolean platformRole) {
        if (!platformRole || passwordChangedAt == null) {
            return null;
        }
        return java.time.Duration.between(LocalDateTime.now(),
                passwordChangedAt.plusDays(PLATFORM_EXPIRE_DAYS)).toDays();
    }
}
