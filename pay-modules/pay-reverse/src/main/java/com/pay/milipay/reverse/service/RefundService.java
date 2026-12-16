package com.pay.milipay.reverse.service;

import java.time.LocalDateTime;

public interface RefundService {

    public record ApplyCommand(String tenantId, String payNo, String outRefundNo, long amount,
                               String reasonCode, String appliedBy, String channelCode,
                               Long couponAmountFen) {

        /** 兼容既有 7 参调用：无券分摊金额。 */
        public ApplyCommand(String tenantId, String payNo, String outRefundNo, long amount,
                            String reasonCode, String appliedBy, String channelCode) {
            this(tenantId, payNo, outRefundNo, amount, reasonCode, appliedBy, channelCode, null);
        }
    }
    public record RefundView(String refundNo, String outRefundNo, String payNo, long amount,
                             long refundableBefore, Long refundableAfter, String status,
                             String channelRefundNo,
                             @com.fasterxml.jackson.annotation.JsonProperty("status_display")
                             String statusDisplay,
                             @com.fasterxml.jackson.annotation.JsonProperty("status_display_group")
                             String statusDisplayGroup) {

        /** 兼容旧构造：展示字段由调用方补；JSON 反序列化旧快照也为空。 */
        public RefundView(String refundNo, String outRefundNo, String payNo, long amount,
                          long refundableBefore, Long refundableAfter, String status,
                          String channelRefundNo) {
            this(refundNo, outRefundNo, payNo, amount, refundableBefore, refundableAfter, status,
                    channelRefundNo, null, null);
        }
    }
    public RefundView apply(ApplyCommand command);
    /**
     * §9.4 失败重试：渠道决定新单号还是原单号（微信/支付宝均沿用原退款单号，
     * 见 {@code ChannelRefundRetryPolicy}）；只允许 FAILED 单重试，冻结与状态在同一事务内重建。
     */
    public RefundView retry(String tenantId, String refundNo, String operator);
    /** 商户端退款列表（筛选 + 分页）。 */
    public com.pay.milipay.common.api.PageResult<RefundView> page(String tenantId, String status,
                                                                  String payNo, int page, int pageSize);
    /** §9.9.8：平台侧退款记录列表（平台域权限）。 */
    public com.pay.milipay.common.api.PageResult<RefundView> pagePlatform(
            String tenantId, String status, String payNo, String refundNo,
            java.time.LocalDateTime from, java.time.LocalDateTime to, int page, int pageSize);
    /** 商户申请：只落 APPLIED，不冻结、不调渠道（审核流）。 */
    public RefundView applyPending(ApplyCommand command);
    /** 审核：APPLIED → APPROVING。 */
    public RefundView approve(String tenantId, String refundNo, String approver);
    /** 执行：冻结 + 提交渠道；审核人与执行人必须分离。 */
    public RefundView execute(String tenantId, String refundNo, String executor);
    public int queryPending(LocalDateTime cutoff);
    public java.util.List<RefundView> list(String tenantId);
    public RefundView query(String tenantId, String refundNo, String outRefundNo);

    /** F04：异常单系统退款命令（只接受异常池来源，金额为渠道实收）。 */
    public record SystemRefundCommand(String tenantId, String mchNo, String payNo,
                                      long channelAmountFen, String handler) {
    }

    /**
     * F04 / 裁决 9：系统退款。跳过"原单必须成功"校验，可退基数取渠道实收；
     * 退款单号固定 {@code "ABN" + payNo}（不含冒号，符合 W09 字符集）。
     */
    public RefundView applySystemRefund(SystemRefundCommand command);
}
