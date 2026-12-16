package com.pay.milipay.adapters.unionpay;

/**
 * 银联订单号规则（U01 官方核实，09 §9.11 裁决 4 预留校验）。
 *
 * <p>U01 原文要点："商户订单号 orderId AN8..40…不能含&quot;-&quot;或&quot;_&quot;…
 * 商户代码 merId、商户订单号 orderId、订单发送时间 txnTime 三要素唯一确定一笔交易"。</p>
 *
 * <p>纯函数校验，<b>不发请求、不接真实银联接口</b>（裁决 4：银联本期预留，
 * 能力位空集）；供将来银联适配器实现时调用。</p>
 */
public final class UnionPayOrderIdRules {

    private static final int MIN_LENGTH = 8;
    private static final int MAX_LENGTH = 40;

    private UnionPayOrderIdRules() {
    }

    /**
     * U01：orderId 长度 8–40 位、不能含 {@code -} 或 {@code _}。
     *
     * <p>长度不足/超长、含连字符或下划线均视为非法——这三类是银联网关直接拒单的字段级硬约束。</p>
     */
    public static boolean valid(String orderId) {
        if (orderId == null || orderId.length() < MIN_LENGTH || orderId.length() > MAX_LENGTH) {
            return false;
        }
        return orderId.indexOf('-') < 0 && orderId.indexOf('_') < 0;
    }
}
