package com.pay.milipay.merchant.domain.policy;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.merchant.repository.model.MchProfilePO;

/**
 * F06：服务商只能操作"名下商户"（sp_no = 当前服务商租户号）。
 *
 * <p>不存在与不归属返回同一错误码，避免跨服务商探测商户是否存在。</p>
 */
public final class MerchantOwnershipPolicy {

    private MerchantOwnershipPolicy() {
    }

    public static void requireOwned(MchProfilePO mch, String tenantId, String mchNo,
                                    String spTenantId) {
        if (isBlank(tenantId) || isBlank(mchNo) || isBlank(spTenantId)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        if (mch == null || !spTenantId.equals(mch.spNo)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "无权操作该商户");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
