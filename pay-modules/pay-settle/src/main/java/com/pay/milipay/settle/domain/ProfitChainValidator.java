package com.pay.milipay.settle.domain;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.util.List;

/**
 * FIN-07：分润层级校验。≤3 级、逐级递减、合计不超过服务商应得；允许负数做冲减。
 *
 * <p>§5.7.4 明确"下级比例 ≤ 上级比例；<b>相等允许</b>，倒挂拒绝"。
 * 原实现用 {@code >= previousRate} 判断，把"相等"也判成非法，
 * 导致合法的平级分润配置保存失败（DEV-12）。这里改为严格大于才拒绝。</p>
 */
public final class ProfitChainValidator {

    public record LevelShare(int level, int rateBp, long amountFen) {
    }

    private ProfitChainValidator() {
    }

    public static void validate(List<LevelShare> chain, long serviceProviderEntitlementFen) {
        if (chain == null || chain.isEmpty() || chain.size() > 3) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "分润层级必须是 1–3 级");
        }
        if (serviceProviderEntitlementFen < 0) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID, "服务商应得不能为负");
        }
        long sum = 0;
        int previousRate = Integer.MAX_VALUE;
        for (int i = 0; i < chain.size(); i++) {
            LevelShare share = chain.get(i);
            if (share.level() != i + 1) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "分润层级必须从 1 连续递增");
            }
            if (share.rateBp() < 0 || share.rateBp() > 10000) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "分润比例超出 0–10000bp");
            }
            // §5.7.4：相等允许，只有倒挂（下级 > 上级）才拒绝。
            if (share.rateBp() > previousRate) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "分润比例必须逐级递减（下级不得高于上级）");
            }
            previousRate = share.rateBp();
            sum = Math.addExact(sum, share.amountFen());
        }
        if (sum > serviceProviderEntitlementFen) {
            throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED,
                    "分润合计超过服务商应得: " + sum + " > " + serviceProviderEntitlementFen);
        }
    }
}
