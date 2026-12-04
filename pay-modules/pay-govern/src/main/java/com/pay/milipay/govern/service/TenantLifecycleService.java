package com.pay.milipay.govern.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.entity.TenantLifecyclePO;
import com.pay.milipay.govern.tenantmapper.TenantLifecycleMapper;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 租户生命周期六态（P2-12）：TRIAL→ACTIVE→ARREARS→FROZEN→CLOSED，迁移 CAS；
 * 冻结/注销停新增但退款、查询、对账、结算永远可用；注销只进入 CLOSED，不立即删数据。
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class TenantLifecycleService {

    private static final Set<String> NEW_TRADE_ALLOWED = Set.of("TRIAL", "ACTIVE", "ARREARS");

    private final TenantLifecycleMapper mapper;

    public TenantLifecycleService(TenantLifecycleMapper mapper) {
        this.mapper = mapper;
    }

    public TenantLifecyclePO create(String tenantId, String tenantType, LocalDateTime trialEnd,
                                    String onboardChannel, String ownerStaff) {
        TenantLifecyclePO po = new TenantLifecyclePO();
        po.lifecycleNo = "TL" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.tenantType = tenantType;
        po.status = "TRIAL";
        po.trialStartAt = LocalDateTime.now();
        po.trialEndAt = trialEnd;
        po.onboardChannel = onboardChannel == null ? "SELF" : onboardChannel;
        po.ownerStaff = ownerStaff;
        po.version = 0;
        mapper.insert(po);
        return po;
    }

    public TenantLifecyclePO transition(String tenantId, String target, String remark) {
        TenantLifecyclePO po = require(tenantId);
        if (!allowed(po.status, target)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    po.status + " -> " + target + " 非法");
        }
        LocalDateTime now = LocalDateTime.now();
        po.status = target;
        po.remark = remark;
        if ("ACTIVE".equals(target)) {
            po.activatedAt = po.activatedAt == null ? now : po.activatedAt;
            po.arrearsSince = null;
            po.frozenAt = null;
        } else if ("ARREARS".equals(target)) {
            po.arrearsSince = po.arrearsSince == null ? now : po.arrearsSince;
        } else if ("FROZEN".equals(target)) {
            po.frozenAt = now;
        } else if ("CLOSED".equals(target)) {
            if (remark == null || remark.isBlank()) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "注销原因必填");
            }
            po.closedAt = now;
            po.purgeDueAt = now.plusDays(180);
            po.closeReason = remark;
        }
        int updated = mapper.update(po, new UpdateWrapper<TenantLifecyclePO>()
                .eq("tenant_id", tenantId).eq("version", po.version)
                .set("version", po.version + 1));
        if (updated == 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "状态已被并发修改");
        }
        po.version = po.version + 1;
        return po;
    }

    public boolean newTradeAllowed(String tenantId) {
        return NEW_TRADE_ALLOWED.contains(require(tenantId).status);
    }

    /** 退款/查询/对账/结算在任何状态下都可用（含 FROZEN/CLOSED）。 */
    public boolean refundAllowed(String tenantId) {
        return true;
    }

    public TenantLifecyclePO require(String tenantId) {
        TenantLifecyclePO po = mapper.selectOne(new QueryWrapper<TenantLifecyclePO>()
                .eq("tenant_id", tenantId).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }

    private static boolean allowed(String from, String to) {
        return switch (from) {
            case "TRIAL" -> Set.of("ACTIVE", "ARREARS", "CLOSED").contains(to);
            case "ACTIVE" -> Set.of("ARREARS", "FROZEN", "CLOSED").contains(to);
            case "ARREARS" -> Set.of("ACTIVE", "FROZEN", "CLOSED").contains(to);
            case "FROZEN" -> Set.of("ACTIVE", "CLOSED").contains(to);
            default -> false;
        };
    }
}
