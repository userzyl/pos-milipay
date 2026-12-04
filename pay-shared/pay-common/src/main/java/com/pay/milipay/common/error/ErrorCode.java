package com.pay.milipay.common.error;

/**
 * 错误码契约。编码结构见 02/13 §1：[域 2 位][类型 1 位][可重试 1 位][序号 4 位]。
 */
public interface ErrorCode {

    /** 8 位数值码，例如 10100001。 */
    String code();

    /** 对外消息，不得包含渠道原文、堆栈、密钥。 */
    String message();

    /** 0 不可重试；1 可重试；2 需人工。 */
    int retryFlag();

    ErrorAction action();

    default boolean retryable() {
        return retryFlag() == 1;
    }

    default String docUrl() {
        return "https://docs.milipay.example/errors/" + code();
    }

    /**
     * 由码位推导 HTTP 状态，避免各接口自行映射。
     */
    default int httpStatus() {
        String value = code();
        char type = value.length() >= 3 ? value.charAt(2) : '5';
        return switch (type) {
            case '1' -> 400;
            case '2' -> 400;
            case '3' -> 403;
            case '4' -> 502;
            default -> 500;
        };
    }
}
