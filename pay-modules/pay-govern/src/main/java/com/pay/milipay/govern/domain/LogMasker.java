package com.pay.milipay.govern.domain;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 日志脱敏（§4.11.1 / §3.12.4 / §15.6.2）：渠道请求/响应快照、回调摘要与导出前统一过本类。
 *
 * <p>三条硬约束：</p>
 * <ol>
 *   <li><b>密钥与凭证明文永不落库</b>：命中 key/secret/token/certificate/private_key 等键名，
 *       值整体替换为 {@code ***}；</li>
 *   <li><b>个人敏感信息掩码</b>：手机号、身份证号、银行卡号、openid 只保留可核对的后四位；</li>
 *   <li><b>幂等</b>：已脱敏文本再次处理不改变结果，避免详情查看时二次污染。</li>
 * </ol>
 */
public final class LogMasker {

    /** 敏感键名：整体替换值，不保留长度与前后缀。 */
    private static final Pattern SENSITIVE_KEY = Pattern.compile(
            "(?i)(\"(?:[^\"]*(?:secret|password|passwd|private[_-]?key|api[_-]?key|apiv3|"
                    + "token|signature|sign|certificate|cert|openid|unionid|id[_-]?card|"
                    + "card[_-]?no|bank[_-]?card|mobile|phone)[^\"]*)\"\\s*:\\s*)"
                    + "(\"(?:[^\"\\\\]|\\\\.)*\"|[-+]?\\d+(?:\\.\\d+)?|true|false|null)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PHONE = Pattern.compile("(?<!\\d)(1[3-9]\\d)\\d{4}(\\d{4})(?!\\d)");
    private static final Pattern ID_CARD = Pattern.compile(
            "(?<!\\d)(\\d{6})\\d{8}(\\d{3}[0-9Xx])(?!\\d)");
    private static final Pattern BANK_CARD = Pattern.compile(
            "(?<!\\d)(\\d{4})\\d{8,11}(\\d{4})(?!\\d)");
    private static final Pattern OPENID = Pattern.compile("(?i)(o[A-Za-z0-9_-]{6})[A-Za-z0-9_-]{8,}");
    private static final Pattern AMOUNT_FEN = Pattern.compile("\"amountFen\"\\s*:\\s*(\\d{1,18})");
    /** 自由文本中的密钥形态（Stripe 风格 sk_live_/sk_test_、Bearer token）也整体掩码。 */
    private static final Pattern SECRET_VALUE = Pattern.compile(
            "(?i)(sk_(?:live|test)_[A-Za-z0-9_\\-]+|Bearer\\s+[A-Za-z0-9._\\-]+)");

    private LogMasker() {
    }

    /**
     * 对 JSON 字符串做结构保留的脱敏。
     *
     * @param json 原始/已脱敏快照，可为空
     * @return 脱敏后的文本；null 原样返回
     */
    public static String maskJson(String json) {
        if (json == null || json.isBlank()) {
            return json;
        }
        String masked = SENSITIVE_KEY.matcher(json).replaceAll("$1\"***\"");
        masked = PHONE.matcher(masked).replaceAll("$1****$2");
        masked = ID_CARD.matcher(masked).replaceAll("$1********$2");
        masked = BANK_CARD.matcher(masked).replaceAll("$1********$2");
        masked = OPENID.matcher(masked).replaceAll("$1***");
        masked = SECRET_VALUE.matcher(masked).replaceAll("***");
        return masked;
    }

    /** 从适配器脱敏快照中读取金额（分）；没有则返回 null，绝不猜金额。 */
    public static Long amountFenOf(String snapshotJson) {
        if (snapshotJson == null || snapshotJson.isBlank()) {
            return null;
        }
        Matcher matcher = AMOUNT_FEN.matcher(snapshotJson);
        if (!matcher.find()) {
            return null;
        }
        try {
            return Long.parseLong(matcher.group(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 是否资金类接口：下单/退款/分账/回退/撤销/结算相关出站动作。 */
    public static boolean isFundApi(String api) {
        if (api == null) {
            return false;
        }
        String upper = api.toUpperCase(java.util.Locale.ROOT);
        return upper.startsWith("PAY") || upper.startsWith("REFUND")
                || upper.startsWith("SPLIT") || upper.startsWith("REVERSE")
                || upper.startsWith("SETTLE") || upper.startsWith("PAYOUT");
    }
}
