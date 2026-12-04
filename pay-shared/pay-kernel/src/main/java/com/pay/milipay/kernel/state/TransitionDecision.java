package com.pay.milipay.kernel.state;

/**
 * 状态机判定结果。kernel 不抛业务异常，失败以错误码返回（02/10 §5.5）。
 */
public record TransitionDecision(boolean allowed, String nextState, String errorCode) {

    public static TransitionDecision allow(String nextState) {
        return new TransitionDecision(true, nextState, null);
    }

    public static TransitionDecision deny(String errorCode) {
        return new TransitionDecision(false, null, errorCode);
    }
}
