package com.pay.milipay.govern.service.impl;

import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.repository.model.ApprovalOrderPO;
import com.pay.milipay.govern.repository.model.ConfigItemPO;
import com.pay.milipay.govern.repository.model.SaasBillPO;
import com.pay.milipay.govern.repository.model.SaasEntitlementPO;
import com.pay.milipay.govern.repository.model.SaasPlanPO;
import com.pay.milipay.govern.repository.model.SaasSubscriptionPO;
import com.pay.milipay.govern.repository.model.TenantLifecyclePO;
import com.pay.milipay.govern.repository.ApprovalOrderRepository;
import com.pay.milipay.govern.repository.ConfigItemRepository;
import com.pay.milipay.govern.repository.SaasEntitlementRepository;
import com.pay.milipay.govern.repository.SaasPlanRepository;
import com.pay.milipay.govern.repository.SaasBillRepository;
import com.pay.milipay.govern.repository.SaasSubscriptionRepository;
import com.pay.milipay.govern.repository.TenantLifecycleRepository;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 治理域只读查询（P2-12 管理接口）。 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class GovernQueryServiceImpl implements GovernQueryService {

    /** 租户注销审批类型：26 T-103 biz_type 中唯一覆盖“租户销毁/注销”的 DESTROY（19 §9.1）。 */
    private static final String TENANT_CLOSE_BIZ_TYPE = "DESTROY";

    private final ApprovalOrderRepository approvalMapper;
    private final ApprovalService approvalService;
    private final ConfigItemRepository configMapper;
    private final SaasPlanRepository planMapper;
    private final SaasEntitlementRepository entitlementMapper;
    private final TenantLifecycleRepository lifecycleMapper;
    private final SaasBillRepository billMapper;
    private final SaasSubscriptionRepository subscriptionMapper;

    public GovernQueryServiceImpl(ApprovalOrderRepository approvalMapper, ApprovalService approvalService,
                              ConfigItemRepository configMapper,
                              SaasPlanRepository planMapper, SaasEntitlementRepository entitlementMapper,
                              TenantLifecycleRepository lifecycleMapper, SaasBillRepository billMapper,
                              SaasSubscriptionRepository subscriptionMapper) {
        this.approvalMapper = approvalMapper;
        this.approvalService = approvalService;
        this.configMapper = configMapper;
        this.planMapper = planMapper;
        this.entitlementMapper = entitlementMapper;
        this.lifecycleMapper = lifecycleMapper;
        this.billMapper = billMapper;
        this.subscriptionMapper = subscriptionMapper;
    }

    public List<ApprovalOrderPO> approvals(String status) {
        Query<ApprovalOrderPO> q = new Query<ApprovalOrderPO>().orderByDesc("id");
        if (status != null && !status.isBlank()) q.eq("status", status);
        return approvalMapper.selectList(q);
    }

    public List<ConfigItemPO> configs(String scopeType) {
        Query<ConfigItemPO> q = new Query<ConfigItemPO>().orderByDesc("id");
        if (scopeType != null && !scopeType.isBlank()) q.eq("scope_type", scopeType);
        return configMapper.selectList(q);
    }

    public List<SaasPlanPO> plans() {
        return planMapper.selectList(new Query<SaasPlanPO>().orderByDesc("id"));
    }

    public List<SaasEntitlementPO> entitlements(String tenantId) {
        Query<SaasEntitlementPO> q = new Query<SaasEntitlementPO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) q.eq("tenant_id", tenantId);
        return entitlementMapper.selectList(q);
    }

    // ---- P-OP-10 套餐 ----

    public SaasPlanPO plan(String planNo) {
        SaasPlanPO po = planMapper.selectOne(new Query<SaasPlanPO>()
                .eq("plan_no", planNo).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return po;
    }

    /** 套餐新建/更新：plan_no 唯一；更新不改历史授予。 */
    public SaasPlanPO savePlan(PlanCommand command) {
        if (command == null || command.planNo() == null || command.planNo().isBlank()
                || command.planName() == null || command.planName().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        SaasPlanPO plan = new SaasPlanPO();
        plan.id = command.id();
        plan.planNo = command.planNo();
        plan.planName = command.planName();
        plan.tier = command.tier();
        plan.quotaTxn = command.quotaTxn();
        plan.quotaMch = command.quotaMch();
        plan.quotaSource = command.quotaSource();
        plan.featureJson = command.featureJson();
        plan.menuCodes = command.menuCodes();
        plan.slaLevel = command.slaLevel();
        plan.supportLevel = command.supportLevel();
        plan.price = command.price();
        plan.status = command.status();
        SaasPlanPO existing = planMapper.selectOne(new Query<SaasPlanPO>()
                .eq("plan_no", plan.planNo).last("LIMIT 1"));
        if (existing == null) {
            planMapper.insert(plan);
            return plan;
        }
        existing.planName = plan.planName;
        existing.tier = plan.tier;
        existing.quotaTxn = plan.quotaTxn;
        existing.quotaMch = plan.quotaMch;
        existing.quotaSource = plan.quotaSource;
        existing.featureJson = plan.featureJson;
        existing.menuCodes = plan.menuCodes;
        existing.slaLevel = plan.slaLevel;
        existing.supportLevel = plan.supportLevel;
        existing.price = plan.price;
        existing.status = plan.status == null ? existing.status : plan.status;
        planMapper.updateById(existing);
        return existing;
    }

    // ---- P-OP-14 租户 ----

    public PageResult<TenantLifecyclePO> tenantPage(String tenantId, String status, String keyword,
                                                    int page, int pageSize) {
        return tenantPage(tenantId, status, keyword, null, page, pageSize);
    }

    @Override
    public PageResult<TenantLifecyclePO> tenantPage(String tenantId, String status, String keyword,
                                                    String planNo, int page, int pageSize) {
        int current = Math.max(1, page);
        int size = pageSize < 1 ? PageResult.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, PageResult.MAX_PAGE_SIZE);
        Query<TenantLifecyclePO> query = new Query<>();
        if (tenantId != null && !tenantId.isBlank()) query.eq("tenant_id", tenantId);
        if (status != null && !status.isBlank()) query.eq("status", status);
        if (planNo != null && !planNo.isBlank()) query.eq("plan_no", planNo);
        if (keyword != null && !keyword.isBlank()) {
            query.and(q -> q.like("tenant_id", keyword)
                    .or().like("tenant_name", keyword)
                    .or().like("contact_name", keyword)
                    .or().like("contact_mobile", keyword));
        }
        long total = lifecycleMapper.selectCount(query);
        query.orderByDesc("id").last("LIMIT " + size + " OFFSET " + (long) (current - 1) * size);
        List<TenantLifecyclePO> list = lifecycleMapper.selectList(query);
        return PageResult.of(list, total, (long) current * size < total);
    }

    public TenantLifecyclePO tenant(String tenantId) {
        TenantLifecyclePO po = lifecycleMapper.selectOne(new Query<TenantLifecyclePO>()
                .eq("tenant_id", tenantId).orderByDesc("id").last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return po;
    }

    /** M-04：租户创建；只落生命周期主档，库/租约由后续开通流程处理。 */
    public TenantLifecyclePO createTenant(String tenantId, String tenantType,
                                          java.time.LocalDateTime trialEnd,
                                          String onboardChannel, String ownerStaff) {
        return createTenant(new GovernQueryService.TenantSaveCommand(tenantId, null, tenantType, null,
                null, null, null, null, trialEnd, onboardChannel, ownerStaff, null, null));
    }

    @Override
    public TenantLifecyclePO createTenant(GovernQueryService.TenantSaveCommand command) {
        if (command == null || command.tenantId() == null || command.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String tenantId = command.tenantId().trim();
        TenantLifecyclePO existing = lifecycleMapper.selectOne(new Query<TenantLifecyclePO>()
                .eq("tenant_id", tenantId).last("LIMIT 1"));
        if (existing != null) {
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT, "租户已存在");
        }
        TenantLifecyclePO po = new TenantLifecyclePO();
        po.lifecycleNo = "TL" + System.currentTimeMillis()
                + java.util.UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        applyTenantProfile(po, command);
        po.status = "TRIAL";
        po.trialStartAt = LocalDateTime.now();
        po.trialEndAt = command.trialEnd();
        po.version = 0;
        lifecycleMapper.insert(po);
        return po;
    }

    @Override
    public TenantLifecyclePO updateTenant(GovernQueryService.TenantSaveCommand command) {
        if (command == null || command.tenantId() == null || command.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        TenantLifecyclePO po = tenant(command.tenantId().trim());
        applyTenantProfile(po, command);
        if (command.trialEnd() != null) po.trialEndAt = command.trialEnd();
        if (command.expireAt() != null) po.expireAt = command.expireAt();
        if (command.operator() != null && !command.operator().isBlank()) {
            po.updatedBy = command.operator();
        }
        lifecycleMapper.updateById(po);
        return po;
    }

    private void applyTenantProfile(TenantLifecyclePO po, GovernQueryService.TenantSaveCommand command) {
        po.tenantName = command.tenantName();
        po.tenantType = command.tenantType() == null || command.tenantType().isBlank()
                ? (po.tenantType == null ? "MCH" : po.tenantType) : command.tenantType();
        po.contactName = command.contactName();
        po.contactMobile = command.contactMobile();
        po.accountCount = command.accountCount();
        po.expireAt = command.expireAt();
        String planNo = command.planNo();
        if (planNo != null && !planNo.isBlank()) {
            SaasPlanPO plan = planMapper.selectOne(new Query<SaasPlanPO>()
                    .eq("plan_no", planNo).last("LIMIT 1"));
            if (plan == null) {
                throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "所选套餐不存在");
            }
            po.planNo = planNo;
        } else {
            po.planNo = planNo;
        }
        if (command.onboardChannel() != null && !command.onboardChannel().isBlank()) {
            po.onboardChannel = command.onboardChannel();
        } else if (po.onboardChannel == null) {
            po.onboardChannel = "SELF";
        }
        if (command.ownerStaff() != null) po.ownerStaff = command.ownerStaff();
        if (command.remark() != null) po.remark = command.remark();
    }

    @Override
    public boolean deleteTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        TenantLifecyclePO po = tenant(tenantId);
        if ("PLATFORM".equals(po.tenantType)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "平台租户不可删除");
        }
        lifecycleMapper.deleteById(po.id);
        return true;
    }

    /**
     * 租户状态迁移：只实现文档允许的人工动作；注销需审批，直接拒绝。
     */
    public TenantLifecyclePO changeTenantStatus(String tenantId, String target, String operator) {
        TenantLifecyclePO po = tenant(tenantId);
        Map<String, List<String>> allowed = new HashMap<>();
        allowed.put("TRIAL", List.of("ACTIVE", "ARREARS"));
        allowed.put("ACTIVE", List.of("ARREARS"));
        allowed.put("ARREARS", List.of("ACTIVE", "FROZEN"));
        allowed.put("FROZEN", List.of("ACTIVE"));
        allowed.put("REJECTED", List.of("TRIAL"));
        if ("CLOSED".equals(target)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "注销需审批，不走状态直改");
        }
        if (!allowed.getOrDefault(po.status, List.of()).contains(target)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "租户状态不允许从 " + po.status + " 变为 " + target);
        }
        po.status = target;
        po.updatedBy = operator;
        if ("ACTIVE".equals(target)) po.activatedAt = LocalDateTime.now();
        if ("FROZEN".equals(target)) po.frozenAt = LocalDateTime.now();
        if ("ARREARS".equals(target)) po.arrearsSince = LocalDateTime.now();
        lifecycleMapper.updateById(po);
        return po;
    }

    @Override
    public TenantLifecyclePO closeTenant(String tenantId, String approvalNo, String operator) {
        TenantLifecyclePO po = tenant(tenantId);
        if ("CLOSED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "租户已注销");
        }
        ApprovalOrderPO approval = approvalMapper.selectOne(
                new Query<ApprovalOrderPO>()
                        .eq("approval_no", approvalNo).eq("ref_no", tenantId)
                        .eq("status", "APPROVED").last("LIMIT 1"));
        if (approval == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "注销需已通过的审批单");
        }
        if (!TENANT_CLOSE_BIZ_TYPE.equals(approval.bizType)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "注销审批单类型不符: " + approval.bizType);
        }
        po.status = "CLOSED";
        po.closedAt = LocalDateTime.now();
        po.closeReason = "APPROVED:" + approvalNo;
        po.updatedBy = operator;
        lifecycleMapper.updateById(po);
        // 审批单消费：执行成功后置 EXECUTED，避免同一张 APPROVED 单被重复使用（B6B-P3-3）。
        approvalService.markExecuted(approvalNo);
        return po;
    }

    // ---- P-OP-15 账单 ----

    public PageResult<SaasBillPO> billPage(String tenantId, String status, String period,
                                           int page, int pageSize) {
        int current = Math.max(1, page);
        int size = pageSize < 1 ? PageResult.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, PageResult.MAX_PAGE_SIZE);
        Query<SaasBillPO> query = new Query<>();
        if (tenantId != null && !tenantId.isBlank()) query.eq("tenant_id", tenantId);
        if (status != null && !status.isBlank()) query.eq("status", status);
        if (period != null && !period.isBlank()) query.eq("period", period);
        long total = billMapper.selectCount(query);
        query.orderByDesc("id").last("LIMIT " + size + " OFFSET " + (long) (current - 1) * size);
        return PageResult.of(billMapper.selectList(query), total, (long) current * size < total);
    }

    public SaasBillPO bill(String tenantId, String billNo) {
        SaasBillPO po = billMapper.selectOne(new Query<SaasBillPO>()
                .eq("tenant_id", tenantId).eq("bill_no", billNo).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return po;
    }

    // ---- P-OP-16 续约 ----

    /** 续约清单：未来 90 天内到期的 ACTIVE 订阅；阶段按剩余天数计算。 */
    public PageResult<Map<String, Object>> renewalPage(String tenantId, int page, int pageSize) {
        int current = Math.max(1, page);
        int size = pageSize < 1 ? PageResult.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, PageResult.MAX_PAGE_SIZE);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime until = now.plusDays(90);
        Query<SaasSubscriptionPO> query = new Query<SaasSubscriptionPO>()
                .eq("status", "ACTIVE").isNotNull("end_at").ge("end_at", now).le("end_at", until);
        if (tenantId != null && !tenantId.isBlank()) query.eq("tenant_id", tenantId);
        long total = subscriptionMapper.selectCount(query);
        query.orderByAsc("end_at").last("LIMIT " + size + " OFFSET " + (long) (current - 1) * size);
        List<Map<String, Object>> list = subscriptionMapper.selectList(query).stream()
                .map(this::renewalView).toList();
        return PageResult.of(list, total, (long) current * size < total);
    }

    public Map<String, Object> renewal(String tenantId, String subNo) {
        SaasSubscriptionPO po = subscriptionMapper.selectOne(new Query<SaasSubscriptionPO>()
                .eq("tenant_id", tenantId).eq("sub_no", subNo).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return renewalView(po);
    }

    private Map<String, Object> renewalView(SaasSubscriptionPO po) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("tenant_id", po.tenantId);
        view.put("sub_no", po.subNo);
        view.put("plan_no", po.planNo);
        view.put("start_at", po.startAt);
        view.put("end_at", po.endAt);
        long days = po.endAt == null ? 0 : ChronoUnit.DAYS.between(LocalDateTime.now(), po.endAt);
        view.put("days_left", days);
        view.put("renewal_stage", days <= 7 ? "D7" : days <= 30 ? "D30" : "D90");
        view.put("risk_flag", null);
        view.put("result", null);
        return view;
    }

    // ---- 导出数据（平台 OP） ----

    public List<Map<String, Object>> exportTenants(String status) {
        Query<TenantLifecyclePO> query = new Query<>();
        if (status != null && !status.isBlank()) query.eq("status", status);
        query.orderByDesc("id").last("LIMIT 10000");
        return lifecycleMapper.selectList(query).stream().map(t -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("tenant_id", t.tenantId);
            row.put("tenant_type", t.tenantType);
            row.put("status", t.status);
            row.put("plan_no", t.planNo);
            row.put("activated_at", t.activatedAt);
            row.put("closed_at", t.closedAt);
            return row;
        }).toList();
    }

    public List<Map<String, Object>> exportBills(String tenantId, String period) {
        Query<SaasBillPO> query = new Query<>();
        if (tenantId != null && !tenantId.isBlank()) query.eq("tenant_id", tenantId);
        if (period != null && !period.isBlank()) query.eq("period", period);
        query.orderByDesc("id").last("LIMIT 10000");
        return billMapper.selectList(query).stream().map(b -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("bill_no", b.billNo);
            row.put("tenant_id", b.tenantId);
            row.put("period", b.period);
            row.put("amount", b.amount);
            row.put("payable", b.payable);
            row.put("status", b.status);
            return row;
        }).toList();
    }

    public List<Map<String, Object>> exportRenewals() {
        LocalDateTime now = LocalDateTime.now();
        return subscriptionMapper.selectList(new Query<SaasSubscriptionPO>()
                        .eq("status", "ACTIVE").isNotNull("end_at")
                        .ge("end_at", now).le("end_at", now.plusDays(90))
                        .orderByAsc("end_at").last("LIMIT 10000")).stream()
                .map(this::renewalView).toList();
    }
}
