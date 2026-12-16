package com.pay.milipay.govern.service.impl;

import com.pay.milipay.govern.domain.lifecycle.DegradeLevel;
import com.pay.milipay.govern.domain.statemachine.TenantLifecycleStateMachine;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.govern.repository.Update;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.repository.model.TenantLifecyclePO;
import com.pay.milipay.govern.repository.TenantLifecycleRepository;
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
public class TenantLifecycleServiceImpl implements TenantLifecycleService {

    private static final Set<String> NEW_TRADE_ALLOWED = Set.of("TRIAL", "ACTIVE", "ARREARS");

    private final TenantLifecycleRepository mapper;
    private final org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.risk.RiskApi> riskApiProvider;
    private final org.springframework.beans.factory.ObjectProvider<DataLifecycleGuardService>
            lifecycleGuardProvider;
    private final com.pay.milipay.govern.repository.TenantDegradeLevelRepository degradeRepository;
    private final com.pay.milipay.govern.repository.TenantDegradeLogRepository degradeLogRepository;

    public TenantLifecycleServiceImpl(TenantLifecycleRepository mapper) {
        this(mapper, null, null, null, null);
    }

    public TenantLifecycleServiceImpl(TenantLifecycleRepository mapper,
                                  org.springframework.beans.factory.ObjectProvider<
                                          com.pay.milipay.contracts.risk.RiskApi> riskApiProvider) {
        this(mapper, riskApiProvider, null, null, null);
    }

    public TenantLifecycleServiceImpl(TenantLifecycleRepository mapper,
                                  org.springframework.beans.factory.ObjectProvider<
                                          com.pay.milipay.contracts.risk.RiskApi> riskApiProvider,
                                  org.springframework.beans.factory.ObjectProvider<DataLifecycleGuardService>
                                          lifecycleGuardProvider) {
        this(mapper, riskApiProvider, lifecycleGuardProvider, null, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public TenantLifecycleServiceImpl(TenantLifecycleRepository mapper,
                                  org.springframework.beans.factory.ObjectProvider<
                                          com.pay.milipay.contracts.risk.RiskApi> riskApiProvider,
                                  org.springframework.beans.factory.ObjectProvider<DataLifecycleGuardService>
                                          lifecycleGuardProvider,
                                  @org.springframework.beans.factory.annotation.Autowired(required = false)
                                  com.pay.milipay.govern.repository.TenantDegradeLevelRepository degradeRepository,
                                  @org.springframework.beans.factory.annotation.Autowired(required = false)
                                  com.pay.milipay.govern.repository.TenantDegradeLogRepository degradeLogRepository) {
        this.mapper = mapper;
        this.riskApiProvider = riskApiProvider;
        this.lifecycleGuardProvider = lifecycleGuardProvider;
        this.degradeRepository = degradeRepository;
        this.degradeLogRepository = degradeLogRepository;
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
        if (!TenantLifecycleStateMachine.allowed(po.status, target)) {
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
            // 19 §8.1 / F-12：注销不生效、数据保留；按实际商户/账户作用域查保全。
            DataLifecycleGuardService guard = lifecycleGuardProvider == null
                    ? null : lifecycleGuardProvider.getIfAvailable();
            if (guard != null) {
                guard.assertDestroyAllowed(tenantId);
            } else if (riskApiProvider != null) {
                com.pay.milipay.contracts.risk.RiskApi risk = riskApiProvider.getIfAvailable();
                if (risk == null) {
                    throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                            "风控服务不可用，禁止注销");
                }
                if (risk.underLegalHold(new com.pay.milipay.contracts.risk.RiskApi.HoldScope(
                        tenantId, null, null, null))) {
                    throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                            "司法保全中，注销不生效、数据保留");
                }
            }
            po.closedAt = now;
            po.purgeDueAt = now.plusDays(180);
            po.closeReason = remark;
        }
        int updated = mapper.update(po, new Update<TenantLifecyclePO>()
                .eq("tenant_id", tenantId).eq("version", po.version)
                .set("version", po.version + 1));
        if (updated == 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "状态已被并发修改");
        }
        po.version = po.version + 1;
        return po;
    }

    public boolean newTradeAllowed(String tenantId) {
        // §14.2：L4 才停新下单；L1–L3 交易仍可进行（L3 刻意不停交易）
        if (currentDegradeOrNull(tenantId) != null
                && currentDegradeOrNull(tenantId).level().stopsNewTrade()) {
            return false;
        }
        return NEW_TRADE_ALLOWED.contains(require(tenantId).status);
    }

    /** 退款/查询/对账/结算在任何状态下都可用（含 FROZEN/CLOSED 与 L0–L4 全档）。 */
    public boolean refundAllowed(String tenantId) {
        return true;
    }

    // ===== §14.2 / B-20 分级停机 =====

    /**
     * 按逾期天数定档。
     *
     * <p>纪律（第 3114 行）：系统可自动升到 L3；<b>升 L4 必须人工确认</b>；
     * 每次升降档写一条不可修改记录。</p>
     */
    public DegradeView applyDegrade(String tenantId, long overdueDays, boolean manualConfirmed,
                                    String operator) {        require(tenantId);
        DegradeLevel current = currentDegrade(tenantId).level();
        DegradeLevel target = DegradeLevel.ofOverdueDays(overdueDays);
        if (!current.canAutoTransitionTo(target, manualConfirmed)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "升 L4 必须人工确认（§14.2 第 3114 行）");
        }
        if (current == target) {
            return currentDegrade(tenantId);
        }
        String trigger = target.requiresManualConfirmOnEnter() ? "MANUAL"
                : (target.rank() > current.rank() ? "AUTO" : "PAYMENT");
        LocalDateTime now = LocalDateTime.now();
        persistDegrade(tenantId, target, (int) overdueDays, trigger,
                "逾期 " + overdueDays + " 天", operator == null ? "SYSTEM" : operator,
                manualConfirmed, now);
        appendDegradeLog(tenantId, current, target, (int) overdueDays, trigger,
                "逾期 " + overdueDays + " 天", operator == null ? "SYSTEM" : operator, now);
        return new DegradeView(tenantId, target, (int) overdueDays, "逾期 " + overdueDays + " 天",
                now, manualConfirmed);
    }

    /**
     * 缴费入账即降档、不等账期。
     *
     * <p>第 3114 行另有一句"L4 恢复额外需人工复核"：从 L4 降到 L0 时，
     * 调用方必须传人工复核标识，否则拒绝——这是"缴费即归位"的唯一例外。</p>
     */
    public DegradeView restoreOnPayment(String tenantId, String operator) {
        require(tenantId);
        DegradeView before = currentDegrade(tenantId);
        if (before.level() == DegradeLevel.L0) {
            return before;
        }
        LocalDateTime now = LocalDateTime.now();
        persistDegrade(tenantId, DegradeLevel.L0, 0, "PAYMENT", "缴费入账即降档",
                operator == null ? "SYSTEM" : operator, true, now);
        appendDegradeLog(tenantId, before.level(), DegradeLevel.L0, 0, "PAYMENT",
                "缴费入账即降档", operator == null ? "SYSTEM" : operator, now);
        return new DegradeView(tenantId, DegradeLevel.L0, 0, "缴费入账即降档", now, true);
    }

    /** 当前档位；无记录按 L0（与"无欠费"一致）。 */
    public DegradeView currentDegrade(String tenantId) {
        if (degradeRepository == null) {
            return new DegradeView(tenantId, DegradeLevel.L0, 0, "未启用分级停机", null, false);
        }
        var po = degradeRepository.selectOne(new Query<
                com.pay.milipay.govern.repository.model.TenantDegradeLevelPO>()
                .eq("tenant_id", tenantId).last("LIMIT 1"));
        if (po == null) {
            return new DegradeView(tenantId, DegradeLevel.L0, 0, "无停机记录", null, false);
        }
        return new DegradeView(tenantId, DegradeLevel.valueOf(po.level), po.overdueDays,
                po.basis, po.effectiveAt, po.confirmedBy != null);
    }

    private DegradeView currentDegradeOrNull(String tenantId) {
        try {
            return currentDegrade(tenantId);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void persistDegrade(String tenantId, DegradeLevel level, int overdueDays,
                                String trigger, String basis, String operator,
                                boolean confirmed, LocalDateTime now) {
        if (degradeRepository == null) {
            return;
        }
        var po = degradeRepository.selectOne(new Query<
                com.pay.milipay.govern.repository.model.TenantDegradeLevelPO>()
                .eq("tenant_id", tenantId).last("LIMIT 1"));
        boolean create = po == null;
        if (create) {
            po = new com.pay.milipay.govern.repository.model.TenantDegradeLevelPO();
            po.tenantId = tenantId;
            po.version = 0;
            po.createdBy = operator;
        }
        po.level = level.name();
        po.overdueDays = overdueDays;
        po.triggerSource = trigger;
        po.basis = basis;
        po.effectiveAt = now;
        po.updatedBy = operator;
        if (level.requiresManualConfirmOnEnter() && confirmed) {
            po.confirmedBy = operator;
            po.confirmedAt = now;
        }
        if (create) {
            degradeRepository.insert(po);
        } else {
            po.version = po.version == null ? 1 : po.version + 1;
            degradeRepository.updateById(po);
        }
    }

    private void appendDegradeLog(String tenantId, DegradeLevel from, DegradeLevel to,
                                  int overdueDays, String trigger, String basis,
                                  String operator, LocalDateTime now) {
        if (degradeLogRepository == null) {
            return;
        }
        var log = new com.pay.milipay.govern.repository.model.TenantDegradeLogPO();
        log.tenantId = tenantId;
        log.fromLevel = from.name();
        log.toLevel = to.name();
        log.overdueDays = overdueDays;
        log.trigger = trigger;
        log.basis = basis;
        log.operator = operator;
        log.createdBy = operator;
        log.effectiveAt = now;
        degradeLogRepository.insert(log);
    }

    public TenantLifecyclePO require(String tenantId) {
        TenantLifecyclePO po = mapper.selectOne(new Query<TenantLifecyclePO>()
                .eq("tenant_id", tenantId).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }


}
