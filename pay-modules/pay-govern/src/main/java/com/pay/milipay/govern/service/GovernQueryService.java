package com.pay.milipay.govern.service;

import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.govern.repository.model.ApprovalOrderPO;
import com.pay.milipay.govern.repository.model.ConfigItemPO;
import com.pay.milipay.govern.repository.model.SaasBillPO;
import com.pay.milipay.govern.repository.model.SaasEntitlementPO;
import com.pay.milipay.govern.repository.model.SaasPlanPO;
import com.pay.milipay.govern.repository.model.TenantLifecyclePO;
import java.util.List;
import java.util.Map;

public interface GovernQueryService {

    record PlanCommand(Long id, String planNo, String planName, String tier, Integer quotaTxn,
                       Integer quotaMch, Integer quotaSource, String featureJson, String slaLevel,
                       String supportLevel, Long price, String status, String menuCodes) {
    }

    public List<ApprovalOrderPO> approvals(String status);
    public List<ConfigItemPO> configs(String scopeType);
    public List<SaasPlanPO> plans();
    public List<SaasEntitlementPO> entitlements(String tenantId);
    public SaasPlanPO plan(String planNo);
    public SaasPlanPO savePlan(PlanCommand plan);
    record TenantSaveCommand(String tenantId, String tenantName, String tenantType, String planNo,
                             String contactName, String contactMobile, Integer accountCount,
                             java.time.LocalDateTime expireAt, java.time.LocalDateTime trialEnd,
                             String onboardChannel, String ownerStaff, String remark, String operator) {
    }
    public PageResult<TenantLifecyclePO> tenantPage(String tenantId, String status, String keyword, int page, int pageSize);
    default PageResult<TenantLifecyclePO> tenantPage(String tenantId, String status, String keyword,
                                                     String planNo, int page, int pageSize) {
        return tenantPage(tenantId, status, keyword, page, pageSize);
    }
    public TenantLifecyclePO tenant(String tenantId);
    /** M-04：租户创建入口；生命周期初始为 TRIAL。 */
    public TenantLifecyclePO createTenant(String tenantId, String tenantType,
                                          java.time.LocalDateTime trialEnd,
                                          String onboardChannel, String ownerStaff);
    /** 租户管理：新增（含套餐/联系人/账号额度/到期时间等档案字段）。 */
    public TenantLifecyclePO createTenant(TenantSaveCommand command);
    /** 租户管理：修改档案字段（不改生命周期状态）。 */
    public TenantLifecyclePO updateTenant(TenantSaveCommand command);
    /** 租户管理：删除租户档案。 */
    public boolean deleteTenant(String tenantId);
    public TenantLifecyclePO changeTenantStatus(String tenantId, String target, String operator);
    TenantLifecyclePO closeTenant(String tenantId, String approvalNo, String operator);
    public PageResult<SaasBillPO> billPage(String tenantId, String status, String period, int page, int pageSize);
    public SaasBillPO bill(String tenantId, String billNo);
    public PageResult<Map<String, Object>> renewalPage(String tenantId, int page, int pageSize);
    public Map<String, Object> renewal(String tenantId, String subNo);
    public List<Map<String, Object>> exportTenants(String status);
    public List<Map<String, Object>> exportBills(String tenantId, String period);
    public List<Map<String, Object>> exportRenewals();
}
