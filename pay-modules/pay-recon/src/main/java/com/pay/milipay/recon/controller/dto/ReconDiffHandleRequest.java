package com.pay.milipay.recon.controller.dto;

/**
 * FIN-03 / F01：对账差异处置请求。
 *
 * <p>不再接受 reviewer/amountFen：金额只认差异单差额，复核由
 * {@code confirmation_id}（另一登录会话确认）表达。</p>
 */
public record ReconDiffHandleRequest(String diffNo, String action, String reasonCode,
                                     String evidenceRef, Long confirmationId,
                                     java.time.LocalDateTime holdExpectAt, String writeoffOwner,
                                     String ignoreReason, String manualTicketNo, String manualOwner) {
    /** 兼容旧请求体（新增强制项按动作校验，缺失即拒绝）。 */
    public ReconDiffHandleRequest(String diffNo, String action, String reasonCode,
                                  String evidenceRef, Long confirmationId) {
        this(diffNo, action, reasonCode, evidenceRef, confirmationId,
                null, null, null, null, null);
    }
}
