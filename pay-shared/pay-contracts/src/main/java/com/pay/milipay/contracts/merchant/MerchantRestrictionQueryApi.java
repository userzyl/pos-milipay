package com.pay.milipay.contracts.merchant;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 商户「限制新增」只读契约（§6.9 生效侧）。
 *
 * <p>风险处置记录由风控/商户域写入；交易域在下单前置读取。限制新增只冻结新交易入口，
 * 主体仍为正常态，存量交易、退款、对账照常（与停用是两件事）。</p>
 */
public interface MerchantRestrictionQueryApi {

    /** 处置记录视图（只读，不含处置人联系方式等敏感字段）。 */
    record Restriction(String dispositionNo, String tenantId, String mchNo, String scope,
                       String scopeValue, String reason, LocalDateTime deadline) {
    }

    /**
     * 是否被限制新增。
     *
     * @param tenantId   租户
     * @param mchNo      商户号
     * @param scope      MERCHANT / SOURCE / APP
     * @param scopeValue 范围值；MERCHANT 档可空
     * @return true = 存在未到期处置，禁止新增
     */
    boolean restricted(String tenantId, String mchNo, String scope, String scopeValue);

    /** 该商户当前未到期处置清单（含三档）。 */
    List<Restriction> activeRestrictions(String tenantId, String mchNo);
}
