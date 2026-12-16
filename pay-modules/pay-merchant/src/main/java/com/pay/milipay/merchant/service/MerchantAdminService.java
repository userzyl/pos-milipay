package com.pay.milipay.merchant.service;

import com.pay.milipay.common.api.PageResult;
import java.time.LocalDateTime;
import java.util.List;

public interface MerchantAdminService {

    /** 商户视图；apply* 为最近一张进件单的进度（无进件为空）。 */
    public record MchView(Long id, String mchNo, String tenantId, String mchName, String spNo,
                          String entryMode, String categoryCode, String status, String riskLevel,
                          String applyNo, String applyStep, String applyStatus) {
    }
    /** M-04：商户档案创建；资质与接入审查由后续进件流程完成，这里只落主体。 */
    public record CreateMchCommand(String tenantId, String mchNo, String mchName, String spNo,
                                   String entryMode, String categoryCode, String channelCode,
                                   String sourceNo) {
    }
    public record ApplyView(String applyNo, String tenantId, String mchNo, String spNo,
                            String entryMode, String step, String status, String platformExplain,
                            String statusDisplay, String statusDisplayGroup) {

        /** 兼容旧构造：展示字段由调用方补充。 */
        public ApplyView(String applyNo, String tenantId, String mchNo, String spNo,
                         String entryMode, String step, String status, String platformExplain) {
            this(applyNo, tenantId, mchNo, spNo, entryMode, step, status, platformExplain,
                    null, null);
        }
    }
    /**
     * 进件命令。S04 / §6.5：creditCode/legalIdNo 为防重四要素采集值（可空；
     * 提供时按 SHA-256 落哈希列并做跨商户查重，明文不落库）。
     */
    public record ApplyCommand(String mchNo, String spNo, String channelCode, String sceneCode,
                               String sourceNo, String categoryCode, String mchName,
                               String contractType, String creditCode, String legalIdNo) {

        /** 兼容旧构造：防重四要素未采集（老调用方/单测）。 */
        public ApplyCommand(String mchNo, String spNo, String channelCode, String sceneCode,
                            String sourceNo, String categoryCode, String mchName,
                            String contractType) {
            this(mchNo, spNo, channelCode, sceneCode, sourceNo, categoryCode, mchName,
                    contractType, null, null);
        }
    }
    /** 服务商列表/详情视图：不返回许可证明文与联系人明文，联系人只回显脱敏值。 */
    public record SpView(Long id, String spNo, String tenantId, String spName, String status,
                         Integer agentLevel, String parentSpNo, Long guaranteeAmount,
                         String contactMobileMask) {
    }
    /** 直连商户视图：以 mch_profile 为主，direct_profile 补充签约/合单信息。 */
    public record DirectMchView(Long id, String tenantId, String mchNo, String mchName,
                                String status, String settleMode, String channelCode,
                                Integer combinePayEnabled) {
    }
    /** 开放平台应用视图：不回显密钥，只给状态与 Webhook 状态。 */
    public record AppView(Long id, String appId, String tenantId, String mchNo, String appName,
                          String status, String signType, String webhookStatus) {
    }
    public PageResult<MchView> merchantPage(String status, String keyword, int page, int pageSize);
    MchView createMerchant(CreateMchCommand command);
    public PageResult<SpView> serviceProviders(String status, String keyword, int page, int pageSize);
    public SpView serviceProvider(String tenantId, String spNo);
    public PageResult<DirectMchView> directMerchants(String status, String keyword, int page, int pageSize);
    public DirectMchView directMerchant(String tenantId, String mchNo);
    public PageResult<AppView> appPage(String tenantId, String status, String keyword, int page, int pageSize);
    public AppView appDetail(String tenantId, String appId);
    public AppView changeAppStatus(String tenantId, String appId, String status);
    AppView createApp(String tenantId, String mchNo, String appId, String appName,
                      String notifyUrl, String ipWhitelist, String sceneCodes);
    public List<AppView> appOptions(String tenantId);
    // ---- 服务商端（P-SP-02/05/10） ----
    /**
     * 代理视图。inviteCode/boundMchCount 为 P-SP-05 合并展示预留字段：
     * 仅当 childNo 命中本服务商推广员号时回填，代理行保持空值。
     */
    public record AgentView(Long id, String relationNo, String spNo, String parentNo,
                            String childNo, Integer level, String status,
                            String inviteCode, Long boundMchCount) {
    }
    public record AgentCreateCommand(String parentNo, String childNo, Integer level, String path) {
    }
    public record SpProfileUpdate(String spName, String legalPerson, String contactMobileMask) {
    }
    /** 推广员视图：邀请码租户内唯一，boundMchCount 为当前有效归属商户数（业绩基数）。 */
    public record PromoterView(Long id, String promoterNo, String spNo, String name,
                               String inviteCode, String status, LocalDateTime joinedAt,
                               Long boundMchCount) {
    }
    /** 推广员-商户归属关系视图。 */
    public record PromoterRelationView(Long id, String relationNo, String promoterNo, String mchNo,
                                       LocalDateTime boundAt, String status) {
    }
    /** 商户变更单视图。 */
    public record MchChangeView(Long id, String changeNo, String tenantId, String mchNo,
                                String changeType, String materialDocRef, String rateVersionNo,
                                String status, String operator) {
    }
    /** 服务商档案提交审核回执。 */
    public record ProfileSubmitView(String spNo, String tenantId, String submitStatus,
                                    LocalDateTime submittedAt) {
    }

    PageResult<MchView> partnerMerchants(String tenantId, String spNo, String status,
                                         String keyword, int page, int pageSize);
    MchView partnerMerchant(String tenantId, String spNo, String mchNo);
    ApplyView partnerApply(String tenantId, String spNo, ApplyCommand command);
    ApplyView partnerReviewApplyment(String tenantId, String spNo, String operator,
                                     String applyNo, String decision, String reason);
    MchChangeView partnerChangeMerchant(String tenantId, String spNo, String operator,
                                        String mchNo, String changeType, String materialDocRef,
                                        String rateVersionNo);
    SpView partnerProfile(String tenantId, String spNo);
    SpView partnerUpdateProfile(String tenantId, String spNo, SpProfileUpdate update);
    ProfileSubmitView partnerSubmitProfile(String tenantId, String spNo);
    MchChangeView submitMerchantProfile(String tenantId, String mchNo, String operator);
    PageResult<AgentView> partnerAgents(String tenantId, String spNo, int page, int pageSize);
    AgentView partnerCreateAgent(String tenantId, String spNo, AgentCreateCommand command);
    AgentView partnerAgentStatus(String tenantId, String spNo, String relationNo, String status);
    PageResult<PromoterView> partnerPromoters(String tenantId, String spNo, int page, int pageSize);
    PromoterView partnerCreatePromoter(String tenantId, String spNo, String name);
    PromoterView partnerPromoterStatus(String tenantId, String spNo, String promoterNo, String status);
    PageResult<PromoterRelationView> partnerPromoterRelations(String tenantId, String spNo,
                                                              String promoterNo, int page, int pageSize);

    public record MchProfileUpdate(String mchName, String categoryCode) {}
    MchView merchantProfileByTenant(String tenantId, String mchNo);
    MchView updateMerchantProfile(String tenantId, String mchNo, MchProfileUpdate update);

    public List<MchView> merchants(String status);
    public MchView merchant(String tenantId, String mchNo);
    /** S04：tenant_id <> mch_no 的存量脏数据只读清单。 */
    List<MchView> tenantMismatchReport();
    SpView reviewServiceProvider(String tenantId, String spNo, String targetStatus);
    MchView reviewMerchant(String tenantId, String mchNo, String targetStatus);
    public ApplyView createApplyment(String tenantId, ApplyCommand command);
    public List<ApplyView> applyments(String tenantId, String mchNo);
    public ApplyView advance(String applyNo, String targetStep);

    /**
     * S04 / W18：进件资料补录（证件/联系人/门店/银行组，租户库 v18 数据源列）。
     * 敏感字段经 SecretCipher 加密落密文列；填好后由驳回重提或运营触发重新提交渠道。
     */
    public record ApplymentProfileInput(String organizationType, String idDocType,
                                        String idDocNumber, java.time.LocalDateTime idDocValidFrom,
                                        java.time.LocalDateTime idDocValidTo, String idDocMedia,
                                        String contactName, String contactPhone,
                                        String contactEmail, String storeName,
                                        String storeAddress, String storeMedia,
                                        String servicePhone, String bankAddressCode,
                                        String bankBranchId, String bankAccountType) {
    }
    ApplyView fillApplymentProfile(String applyNo, ApplymentProfileInput input, String operator);
}
