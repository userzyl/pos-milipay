package com.pay.milipay.reverse.domain.statemachine;

import com.pay.milipay.kernel.channel.ChannelState;
import com.pay.milipay.kernel.state.TransitionDecision;

/**
 * 退款单状态机。可退基数与预冻结由 pay-reverse 负责，kernel 只给状态判定。
 */
public final class RefundStateMachine {

    public static final String ILLEGAL_TRANSITION = "10500002";

    private RefundStateMachine() {
    }

    /** 渠道状态 → 退款单状态；SYSTEM_ERROR/UNKNOWN 保持 PROCESSING，由查单收敛。 */
    public static String channelStatus(ChannelState state) {
        return state == ChannelState.SUCCESS ? "SUCCESS"
                : state == ChannelState.FAILED ? "FAILED" : "PROCESSING";
    }

    /**
     * 渠道是否已给出终态（SUCCESS/FAILED）。
     * 收单查询只在终态时推进退款单；UNKNOWN/SYSTEM_ERROR/PROCESSING 继续等待查单或转人工。
     */
    public static boolean isTerminal(ChannelState state) {
        return !"PROCESSING".equals(channelStatus(state));
    }

    /** 退款单是否已成功（冻结应转已退）。 */
    public static boolean succeeded(String status) {
        return RefundState.SUCCESS.name().equals(status);
    }

    /** 退款单是否已失败（冻结应释放）。 */
    public static boolean failed(String status) {
        return RefundState.FAILED.name().equals(status);
    }

    /** 渠道状态对应的轨迹原因码；仅 SYSTEM_ERROR/UNKNOWN 有值，其余为 null。 */
    public static String reasonCode(ChannelState state) {
        return state == ChannelState.SYSTEM_ERROR ? "CHANNEL_SYSTEM_ERROR"
                : state == ChannelState.UNKNOWN ? "CHANNEL_UNKNOWN" : null;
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
