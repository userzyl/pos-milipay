package com.pay.milipay.adapters.spi;

/**
 * 回调验签失败（§4.11.2 / §4.11.3 红线：回调必须可验）。
 *
 * <p>继承 RuntimeException 而非受检异常，避免每个调用点写 try-catch 后
 * 静默返回 200 让渠道停止重投。回调入口必须捕获本异常并返回渠道约定的失败响应。</p>
 */
public class NotifyVerificationException extends RuntimeException {

    public NotifyVerificationException(String message) {
        super(message);
    }

    public NotifyVerificationException(String message, Throwable cause) {
        super(message, cause);
    }
}
