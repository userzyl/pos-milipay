package com.pay.milipay.kernel.state;

/**
 * 退款单状态机。可退基数与预冻结由 pay-reverse 负责，kernel 只给状态判定。
 */
public final class RefundStateMachine {

    public static final String ILLEGAL_TRANSITION = "10500002";

    private RefundStateMachine() {
    }

    /**
     * 退款单合法流转：APPLIED→APPROVING→PROCESSING→SUCCESS/FAILED/CLOSED。
     * 渠道未知时保持 PROCESSING（由查单收敛），不能直接落 FAILED；终态不可逆。
     */
    public static TransitionDecision apply(RefundState current, RefundEvent event) {
        if (current == null || event == null) {
            return TransitionDecision.deny(ILLEGAL_TRANSITION);
        }
        RefundState next = switch (event) {
            case APPROVE -> current == RefundState.APPLIED ? RefundState.APPROVING : null;
            case REJECT -> current == RefundState.APPROVING ? RefundState.FAILED : null;
            case ACCEPT -> current == RefundState.APPROVING ? RefundState.PROCESSING : null;
            case CHANNEL_SUCCESS -> current == RefundState.PROCESSING ? RefundState.SUCCESS : null;
            case CHANNEL_FAIL -> current == RefundState.PROCESSING ? RefundState.FAILED : null;
            case CLOSE -> current == RefundState.PROCESSING ? RefundState.CLOSED : null;
            case CANCEL -> current == RefundState.APPLIED ? RefundState.CLOSED : null;
        };
        return next == null ? TransitionDecision.deny(ILLEGAL_TRANSITION) : TransitionDecision.allow(next.name());
    }
}
