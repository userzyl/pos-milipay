package com.pay.milipay.govern.service;

import com.pay.milipay.govern.domain.lifecycle.DegradeLevel;
import com.pay.milipay.govern.repository.model.TenantLifecyclePO;
import java.time.LocalDateTime;

public interface TenantLifecycleService {

    public TenantLifecyclePO create(String tenantId, String tenantType, LocalDateTime trialEnd, String onboardChannel, String ownerStaff);
    public TenantLifecyclePO transition(String tenantId, String target, String remark);
    public boolean newTradeAllowed(String tenantId);
    public boolean refundAllowed(String tenantId);
    public TenantLifecyclePO require(String tenantId);

    /**
     * §14.2 / B-20：按逾期天数定档并落一条不可修改记录。
     *
     * @param overdueDays     逾期天数（唯一输入）
     * @param manualConfirmed 升 L4 是否已人工确认；未确认时升 L4 被拒绝
     * @return 定档后的档位视图
     */
    public DegradeView applyDegrade(String tenantId, long overdueDays, boolean manualConfirmed, String operator);

    /** 缴费入账即降档（不等账期）；L4 恢复额外需人工复核。 */
    public DegradeView restoreOnPayment(String tenantId, String operator);

    /** 当前档位；无记录视为 L0。 */
    public DegradeView currentDegrade(String tenantId);

    /** 停机档位视图。 */
    public record DegradeView(String tenantId, DegradeLevel level, int overdueDays, String basis,
                              LocalDateTime effectiveAt, boolean manualConfirmed) {
    }
}
