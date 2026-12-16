package com.pay.milipay.trade.domain.statemachine;

import com.pay.milipay.kernel.channel.ChannelState;
import com.pay.milipay.kernel.state.TransitionDecision;

/**
 * 支付单状态机。写入口唯一属于 pay-trade；kernel 只给判定，不持久化。
 */
public final class PaymentStateMachine {

    public static final String ILLEGAL_TRANSITION = "10500002";

    private PaymentStateMachine() {
    }

    /** 渠道六态 → 支付单状态；状态决策只在状态机内。 */
    public static String channelStatus(ChannelState state) {
        if (state == null) {
            return "PAYING";
        }
        return switch (state) {
            case SUCCESS -> "SUCCESS";
            case FAILED -> "FAILED";
            default -> "PAYING";
        };
    }

    /** 渠道回调状态串 → 支付单状态；状态决策只在状态机内。 */
    public static String channelStatus(String status) {
        if (status == null) {
            return "PAYING";
        }
        return switch (status) {
            case "SUCCESS" -> "SUCCESS";
            case "FAILED" -> "FAILED";
            default -> "PAYING";
        };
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

    /**
     * 按目标状态做合法流转。渠道同步/异步结果都先经过这里，禁止调用方直接赋值。
     *
     * <p>INIT 视为已隐式完成 SUBMIT：允许 INIT→PAYING→SUCCESS/FAILED/CLOSED；
     * 终态不可逆；退款只允许从 SUCCESS/PARTIAL_REFUNDED 进入。</p>
     */
    public static TransitionDecision transitionTo(PaymentState current, String target) {
        if (current == null || target == null || target.isBlank()) {
            return TransitionDecision.deny(ILLEGAL_TRANSITION);
        }
        if (target.equals(current.name())) {
            return TransitionDecision.allow(target);
        }
        if ("PAYING".equals(target)) {
            if (current == PaymentState.INIT || current == PaymentState.PAYING) {
                return TransitionDecision.allow("PAYING");
            }
            return TransitionDecision.deny(ILLEGAL_TRANSITION);
        }
        PaymentState from = current == PaymentState.INIT ? PaymentState.PAYING : current;
        PaymentEvent event = switch (target) {
            case "SUCCESS" -> PaymentEvent.CHANNEL_SUCCESS;
            case "FAILED" -> PaymentEvent.CHANNEL_FAIL;
            case "CLOSED" -> PaymentEvent.CLOSE;
            case "PARTIAL_REFUNDED" -> PaymentEvent.REFUND_PARTIAL;
            case "REFUNDED" -> PaymentEvent.REFUND_FULL;
            default -> null;
        };
        if (event == null) {
            return TransitionDecision.deny(ILLEGAL_TRANSITION);
        }
        return apply(from, event);
    }
}
