package com.pay.milipay.merchant.domain.policy;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * S03：结算账户变更冷静期（配合 F09 的 T+1 生效）。
 *
 * <p>同一主体两次申请之间至少间隔 {@code cooldownHours} 小时，防止"反复换卡"绕过风控；
 * 冷却期内只允许查看，不允许再次提交。</p>
 */
public final class SettlementChangePolicy {

    private SettlementChangePolicy() {
    }

    public static void assertCoolingOff(LocalDateTime lastAppliedAt, LocalDateTime now,
                                        long cooldownHours) {
        if (lastAppliedAt == null || cooldownHours <= 0) {
            return;
        }
        LocalDateTime allowedAt = lastAppliedAt.plusHours(cooldownHours);
        if (now.isBefore(allowedAt)) {
            long remainMinutes = Math.max(1, Duration.between(now, allowedAt).toMinutes());
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "结算账户变更冷却中，还需等待约 " + remainMinutes + " 分钟");
        }
    }
}
