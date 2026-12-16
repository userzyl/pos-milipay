package com.pay.milipay.merchant.service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 直连商户全生命周期（§7.1 / B-09 / AUD-17）。
 *
 * <p>开通是"建档 + 渠道签约 + 独立结算配置 + 能力开通"四件事，少一件都不能正常收款。
 * 与间连进件七步<b>不通用</b>：直连没有服务商、没有号源、没有子商户号。</p>
 *
 * <p>五条不可破的规则：
 * <ol>
 *   <li><b>归属标识固定 0</b>（哨兵值，禁空），传非 0 值直接拒绝；</li>
 *   <li><b>不允许先开通后补签约</b>：未签约时下单返回"未签约"，不是"系统异常"；</li>
 *   <li><b>主体信息只能平台改</b>：直连商户自己不能改主体；</li>
 *   <li><b>换商户号 = 重新签约</b>：不允许原地改，历史交易按原商户号追溯；</li>
 *   <li><b>停用必须先关合单</b>：并逐笔处理在途合单与部分退款。</li>
 * </ol></p>
 */
public interface DirectMerchantService {

    /** 能力位。 */
    String CAP_COMBINE = "COMBINE";
    String CAP_SPLIT = "SPLIT";
    String CAP_REFUND = "REFUND";
    String CAP_RECON = "RECON";

    /** 直连商户视图（含签约与能力）。 */
    record DirectView(String tenantId, String mchNo, String mchName, String categoryCode,
                      String status, String channelCode, String channelMchNo,
                      String agreementVersion, LocalDateTime expireAt, boolean combinePayEnabled,
                      List<String> capabilities, String settleMode, String accountRefMasked,
                      String riskLevel, String kycStatus, long todoCount) {

        /** 兼容旧构造（§7.1.2 补列前）：风险/KYC/待办缺省。 */
        public DirectView(String tenantId, String mchNo, String mchName, String categoryCode,
                          String status, String channelCode, String channelMchNo,
                          String agreementVersion, LocalDateTime expireAt,
                          boolean combinePayEnabled, List<String> capabilities, String settleMode,
                          String accountRefMasked) {
            this(tenantId, mchNo, mchName, categoryCode, status, channelCode, channelMchNo,
                    agreementVersion, expireAt, combinePayEnabled, capabilities, settleMode,
                    accountRefMasked, null, null, 0L);
        }
    }

    /** 建档 + 签约 + 结算 + 能力（四合一事务）。 */
    record CreateCommand(String tenantId, String mchNo, String mchName, String categoryCode,
                         String channelCode, String channelMchNo, String agreementVersion,
                         LocalDateTime effectiveFrom, LocalDateTime expireAt,
                         String settleMode, String accountRefMasked,
                         Boolean combinePayEnabled, List<String> capabilities,
                         String operator) {
    }

    record UpdateCommand(String tenantId, String mchNo, String mchName, String categoryCode,
                         String settleMode, String accountRefMasked,
                         Boolean combinePayEnabled, List<String> capabilities, String operator) {
    }

    /** 换商户号 = 重新签约（不允许原地改）。 */
    record ReSignCommand(String tenantId, String mchNo, String channelMchNo,
                         String agreementVersion, LocalDateTime effectiveFrom,
                         LocalDateTime expireAt, String operator) {
    }

    List<DirectView> list(String status, String keyword, int page, int pageSize);

    DirectView detail(String tenantId, String mchNo);

    DirectView create(CreateCommand command);

    DirectView update(UpdateCommand command);

    DirectView reSign(ReSignCommand command);

    /** 关合单：停用前置；返回是否已无在途合单。 */
    DirectView disableCombine(String tenantId, String mchNo, String operator);

    /**
     * 开通状态判定：未签约时下单前置调用，返回 false 让 trade 抛"未签约"而不是"系统异常"。
     *
     * @return true = 已签约且未过期，可下单
     */
    boolean signedAndActive(String tenantId, String mchNo);
}
