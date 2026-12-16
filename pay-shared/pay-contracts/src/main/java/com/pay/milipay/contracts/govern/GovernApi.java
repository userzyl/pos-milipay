package com.pay.milipay.contracts.govern;

/**
 * 治理契约。审批通过只发事件，由业务模块执行并回写。
 */
public interface GovernApi {
    String CONTRACT_VERSION = "v1";

    /**
     * 平台单笔上限（分），来自 config_item（ENV 层 key=`trade.platform.single_limit_fen`）。
     * 未配置返回 empty；交易层必须拒绝下单，不得用默认值放行（00 §3）。
     */
    java.util.OptionalLong platformSingleLimitFen();

    /**
     * 退款自动批准上限（分），来自 config_item（ENV 层 key=`trade.refund.auto_approve_limit`，
     * MONEY_CENT，default_value=0、safe_value=0）。超过该值必须双人审批；未配置返回 empty。
     */
    java.util.OptionalLong refundAutoApproveLimitFen();
}
