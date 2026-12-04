package com.pay.milipay.kernel.state;

/**
 * 支付单状态机。写入口唯一属于 pay-trade；kernel 只给判定，不持久化。
 */
public final class PaymentStateMachine {

    public static final String ILLEGAL_TRANSITION = "10500002";

    private PaymentStateMachine() {
    }

    /**
     * 支付单合法流转：INIT→PAYING→SUCCESS/FAILED/CLOSED；退款是成功态叠加。
     * 终态（FAILED/CLOSED/REFUNDED）不可逆，任何非法 event 返回 10500002 而不是抛异常。
     */
    public static TransitionDecision apply(PaymentState current, PaymentEvent event) {
        if (current == null || event == null) {
            return TransitionDecision.deny(ILLEGAL_TRANSITION);
        }
        PaymentState next = switch (event) {
            case SUBMIT -> current == PaymentState.INIT ? PaymentState.PAYING : null;
            case CHANNEL_SUCCESS -> current == PaymentState.PAYING ? PaymentState.SUCCESS : null;
            case CHANNEL_FAIL -> current == PaymentState.PAYING ? PaymentState.FAILED : null;
            case CLOSE -> current == PaymentState.PAYING ? PaymentState.CLOSED : null;
            case REFUND_PARTIAL -> switch (current) {
                case SUCCESS, PARTIAL_REFUNDED -> PaymentState.PARTIAL_REFUNDED;
                default -> null;
            };
            case REFUND_FULL -> switch (current) {
                case SUCCESS, PARTIAL_REFUNDED -> PaymentState.REFUNDED;
                default -> null;
            };
        };
        return next == null ? TransitionDecision.deny(ILLEGAL_TRANSITION) : TransitionDecision.allow(next.name());
    }
}
