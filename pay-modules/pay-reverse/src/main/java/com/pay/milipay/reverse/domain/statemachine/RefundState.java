package com.pay.milipay.reverse.domain.statemachine;

/**
 * 退款单状态（02/13 §5 #9）。未知结果保持 PROCESSING，由查单收敛。
 */
public enum RefundState {
    APPLIED,
    APPROVING,
    PROCESSING,
    SUCCESS,
    FAILED,
    CLOSED;

    public boolean terminal() {
        return this == SUCCESS || this == FAILED || this == CLOSED;
    }
}
