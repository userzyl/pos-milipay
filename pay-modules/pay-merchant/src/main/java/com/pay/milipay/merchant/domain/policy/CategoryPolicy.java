package com.pay.milipay.merchant.domain.policy;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;

/**
 * 类目准入策略（F10 / R-6.2-04）：禁入类目或未启用类目不得进件/建户。
 *
 * <p>纯函数，便于单测；数据由调用方查库后传入。</p>
 */
public final class CategoryPolicy {

    private CategoryPolicy() {
    }

    /**
     * 类目快照。
     *
     * @param code      类目编码
     * @param forbidden 是否禁入
     * @param status    ACTIVE / DISABLED
     */
    public record Category(String code, boolean forbidden, String status) {
    }

    /**
     * 校验类目可用于进件/建户。
     *
     * @throws BizException 类目不存在、禁入或未启用
     */
    public static void assertUsable(Category category, String categoryCode) {
        if (category == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "类目不存在或未登记: " + categoryCode);
        }
        if (category.forbidden()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "禁入类目，禁止进件: " + categoryCode);
        }
        if (!"ACTIVE".equals(category.status())) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "类目未启用: " + categoryCode);
        }
    }
}
