package com.pay.milipay.govern.service.impl;

import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.repository.model.SaasBillAdjustPO;
import com.pay.milipay.govern.repository.model.SaasBillPO;
import com.pay.milipay.govern.repository.model.SaasPlanPO;
import com.pay.milipay.govern.repository.model.SaasSubscriptionPO;
import com.pay.milipay.govern.repository.model.SaasUsagePO;
import com.pay.milipay.govern.repository.SaasBillRepository;
import com.pay.milipay.govern.repository.SaasSubscriptionRepository;
import com.pay.milipay.govern.repository.SaasUsageRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * SaaS 订阅/计量/账单（P2-12）：一个租户同时只有一个 ACTIVE 订阅；用量保留计费规则版本；
 * 账单按租户+账期唯一，争议不改原单（后续以调账/红冲处理）。
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class SaasServiceImpl implements SaasService {

    private final SaasSubscriptionRepository subscriptionMapper;
    private final SaasUsageRepository usageMapper;
    private final SaasBillRepository billMapper;
    private final com.pay.milipay.govern.repository.SaasBillAdjustRepository adjustMapper;
    private final com.pay.milipay.govern.repository.SaasPlanRepository planMapper;

    /** F11：试用期（TRIAL）不出账判定；未装配（旧单测/降级部署）时跳过该闸。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<TenantLifecycleService>
            tenantLifecycleProvider;

    public SaasServiceImpl(SaasSubscriptionRepository subscriptionMapper, SaasUsageRepository usageMapper,
                       SaasBillRepository billMapper,
                       com.pay.milipay.govern.repository.SaasBillAdjustRepository adjustMapper,
                       com.pay.milipay.govern.repository.SaasPlanRepository planMapper) {
        this.subscriptionMapper = subscriptionMapper;
        this.usageMapper = usageMapper;
        this.billMapper = billMapper;
        this.adjustMapper = adjustMapper;
        this.planMapper = planMapper;
    }

    /**
     * 账单争议出调整单（07-7 §4.4 / BZ-20）：只追加调整记录，原账单状态与金额不变。
     * 金额可正可负；原账单为 VOID 时拒绝（已作废单不再接受争议）。
     */
    public SaasBillAdjustPO createDisputeAdjust(String tenantId, String billNo, long amount,
                                                String reason, String operator) {
        if (amount == 0) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID, "调整金额不能为 0");
        }
        if (reason == null || reason.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "争议原因必填");
        }
        SaasBillPO bill = billMapper.selectOne(new Query<SaasBillPO>()
                .eq("tenant_id", tenantId).eq("bill_no", billNo).last("LIMIT 1"));
        if (bill == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if ("VOID".equals(bill.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "已作废账单不接受争议");
        }
        SaasBillAdjustPO po = new SaasBillAdjustPO();
        po.adjustNo = "AJ" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.billNo = billNo;
        po.amount = amount;
        po.reason = reason;
        po.status = "CONFIRMED";
        po.createdBy = operator == null ? "SYSTEM" : operator;
        adjustMapper.insert(po);
        return po;
    }

    public SaasSubscriptionPO subscribe(String tenantId, String planNo, LocalDateTime startAt,
                                        LocalDateTime endAt) {
        Long active = subscriptionMapper.selectCount(new Query<SaasSubscriptionPO>()
                .eq("tenant_id", tenantId).eq("status", "ACTIVE"));
        if (active != null && active > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "已有生效订阅");
        }
        SaasSubscriptionPO po = new SaasSubscriptionPO();
        po.subNo = "SB" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.planNo = planNo;
        po.startAt = startAt == null ? LocalDateTime.now() : startAt;
        po.endAt = endAt;
        po.status = "ACTIVE";
        subscriptionMapper.insert(po);
        return po;
    }

    public SaasUsagePO recordUsage(String tenantId, String period, String metric, long qty,
                                   long billableQty, String ruleVersion) {
        SaasUsagePO po = new SaasUsagePO();
        po.usageNo = "SU" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.period = period;
        po.metric = metric;
        po.qty = qty;
        po.billableQty = billableQty;
        po.ruleVersion = ruleVersion;
        usageMapper.insert(po);
        return po;
    }

    public SaasBillPO generateBill(String tenantId, String period, String planNo, long discount,
                                   String adjustNo, LocalDateTime dueAt) {
        // F11 / 裁决 16：金额由服务端按套餐月价计算，请求体不得指定 amount。
        if (tenantId == null || tenantId.isBlank() || period == null || period.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        java.time.YearMonth month;
        try {
            month = java.time.YearMonth.parse(period,
                    java.time.format.DateTimeFormatter.ofPattern("yyyyMM"));
        } catch (RuntimeException e) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "账期格式必须为 yyyyMM: " + period);
        }
        LocalDateTime start = month.atDay(1).atStartOfDay();
        LocalDateTime end = month.plusMonths(1).atDay(1).atStartOfDay();
        // F11（37 号报告 §5 F11 / 试用期口径）：试用（TRIAL）租户与试用套餐不出账。
        // saas_plan 无"试用"标记字段，现有最接近信号 = tenant_lifecycle.status='TRIAL'
        // （试用期为空套餐，转正后才有正式订阅）与 plan.tier='TRIAL'（试用套餐位阶）。
        // 生命周期服务未装配（旧单测/降级部署）时跳过该闸，不影响既有调用方。
        assertNotTrialTenant(tenantId);
        java.util.List<SaasSubscriptionPO> active = subscriptionMapper.selectList(
                new Query<SaasSubscriptionPO>()
                        .eq("tenant_id", tenantId).eq("status", "ACTIVE")
                        .lt("start_at", end).gt("end_at", start));
        if (active.size() != 1) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "账期内需且只能有一个生效套餐，当前 " + active.size() + " 个，请人工拆账期");
        }
        String effectivePlan = active.get(0).planNo;
        if (planNo != null && !planNo.isBlank() && !planNo.equals(effectivePlan)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "套餐与账期生效订阅不一致: " + planNo);
        }
        SaasPlanPO plan = planMapper.selectOne(new Query<SaasPlanPO>()
                .eq("plan_no", effectivePlan).last("LIMIT 1"));
        if (plan == null || plan.price == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "套餐月价缺失: " + effectivePlan);
        }
        // F11：试用套餐（tier=TRIAL 位阶）不出账——试用套餐只能靠人工授予能力位，不产生账单。
        if ("TRIAL".equalsIgnoreCase(plan.tier)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "试用套餐不出账: " + effectivePlan + "，请先转正为正式套餐");
        }
        long price = plan.price;
        long discountAmount = Math.max(discount, 0L);
        if (discountAmount > 0) {
            if (adjustNo == null || adjustNo.isBlank()) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "减免必须挂调整单");
            }
            SaasBillAdjustPO adjust = adjustMapper.selectOne(new Query<SaasBillAdjustPO>()
                    .eq("tenant_id", tenantId).eq("adjust_no", adjustNo).last("LIMIT 1"));
            if (adjust == null || adjust.amount == null || adjust.amount != -discountAmount) {
                // 调整单金额约定：减免为负数（如 -1000）；不匹配拒绝，避免"减免随意填"
                throw new BizException(CommonErrorCode.AMOUNT_INVALID,
                        "调整单不存在或金额不匹配: " + adjustNo);
            }
        }
        long payable = price - discountAmount;
        if (payable < 0) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID);
        }
        SaasBillPO existing = billMapper.selectOne(new Query<SaasBillPO>()
                .eq("tenant_id", tenantId).eq("period", period).last("LIMIT 1"));
        if (existing != null) {
            return existing;
        }
        SaasBillPO po = new SaasBillPO();
        po.billNo = "BL" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.period = period;
        po.planNo = effectivePlan;
        po.amount = price;
        po.discount = discountAmount;
        po.payable = payable;
        po.status = "UNPAID";
        po.dueAt = dueAt;
        billMapper.insert(po);
        return po;
    }

    /**
     * F11：租户处于试用期（TRIAL）时拒绝出账；租户无生命周期记录时跳过该闸
     * （生命周期服务未装配返回 null，与旧单测构造路径兼容）。
     */
    private com.pay.milipay.govern.repository.model.TenantLifecyclePO assertNotTrialTenant(
            String tenantId) {
        org.springframework.beans.factory.ObjectProvider<TenantLifecycleService> provider =
                tenantLifecycleProvider;
        TenantLifecycleService lifecycle = provider == null ? null : provider.getIfAvailable();
        if (lifecycle == null) {
            return null;
        }
        com.pay.milipay.govern.repository.model.TenantLifecyclePO po = lifecycle.require(tenantId);
        if ("TRIAL".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "试用期（TRIAL）租户不出账，请先完成试用转正");
        }
        return po;
    }

    /** 开错且未出账的账单作废；账单争议走 {@link #createDisputeAdjust}，不得置 VOID。 */
    public SaasBillPO voidBill(String tenantId, String billNo, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "账单作废必须填写原因");
        }
        SaasBillPO po = billMapper.selectOne(new Query<SaasBillPO>()
                .eq("tenant_id", tenantId).eq("bill_no", billNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if ("PAID".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "已支付账单不可作废");
        }
        po.status = "VOID";
        billMapper.updateById(po);
        return po;
    }

    public SaasBillPO markPaid(String tenantId, String billNo) {
        SaasBillPO po = billMapper.selectOne(new Query<SaasBillPO>()
                .eq("tenant_id", tenantId).eq("bill_no", billNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (!"UNPAID".equals(po.status) && !"OVERDUE".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        po.status = "PAID";
        po.paidAt = LocalDateTime.now();
        billMapper.updateById(po);
        return po;
    }
}
