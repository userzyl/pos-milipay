package com.pay.milipay.adapters.unionpay;

import java.util.Set;

/**
 * 银联交易要素静态校验（U01/U02 官方核实，09 §9.11 裁决 4 预留校验）。
 *
 * <p>纯函数，<b>不发请求、不接真实银联接口</b>（裁决 4：银联本期预留，能力位空集）。
 * 覆盖：txnType 枚举、txnAmt（单位分）、merId（AN15）、撤销 ≠ 退货的业务边界。</p>
 */
public final class UnionPayTxnRules {

    /**
     * U01：交易类型 txnType 枚举（本期预留登记，不接接口）：
     * 00 查询交易 / 01 消费 / 02 预授权 / 03 预授权完成 / 04 退货 /
     * 31 消费撤销 / 76 文件传输 / 95 查询更新加密公钥证书（U02）。
     */
    private static final Set<String> TXN_TYPES = Set.of("00", "01", "02", "03", "04", "31", "76", "95");

    private UnionPayTxnRules() {
    }

    /** U01：txnType 必须是官方枚举值（两位数字串，非枚举值网关拒单）。 */
    public static boolean validTxnType(String txnType) {
        return txnType != null && TXN_TYPES.contains(txnType);
    }

    /** U01：交易金额 txnAmt，单位为分，正整数。 */
    public static boolean validTxnAmt(Long txnAmtFen) {
        return txnAmtFen != null && txnAmtFen > 0;
    }

    /** U01：商户代码 merId，AN15（15 位字母数字）。 */
    public static boolean validMerId(String merId) {
        return merId != null && merId.matches("[0-9A-Za-z]{15}");
    }

    /** 消费撤销（txnType=31）。 */
    public static boolean isCancel(String txnType) {
        return "31".equals(txnType);
    }

    /** 退货（txnType=04）。 */
    public static boolean isRefund(String txnType) {
        return "04".equals(txnType);
    }

    /** U02：查询更新加密公钥证书（txnType=95）。 */
    public static boolean isCertUpdateQuery(String txnType) {
        return "95".equals(txnType);
    }

    /**
     * 撤销 ≠ 退货（09 §9.11 预留项 b）：消费撤销只能<b>当日当批全额</b>撤销，
     * 退货可部分退货。金额不相等即不满足撤销条件，应改走退货（txnType=04）。
     */
    public static boolean cancelMustBeFullAmount(long originalTxnAmtFen, long cancelAmtFen) {
        return cancelAmtFen == originalTxnAmtFen;
    }
}
